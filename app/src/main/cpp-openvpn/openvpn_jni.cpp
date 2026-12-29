// Glue JNI engine OpenVPN Luwaklieuk (0.1.20) — tulisan
// sendiri di atas OpenVPN3 release/3.11.8 (lisensi dipilih
// MPL-2.0). Kode ics-openvpn (GPL) TIDAK dipakai/disalin.
//
// Kontrak dengan Kotlin (core/openvpn/OpenVpnNative.kt +
// OpenVpnHost.kt):
// - Semua string menyeberang JNI sebagai ByteArray UTF-8,
//   BUKAN jstring (jstring = modified UTF-8; profil .ovpn,
//   username/password, dan log core adalah UTF-8 biasa).
// - nativeConnect menjalankan ClientAPI::OpenVPNClient::
//   connect() yang BLOKING di thread native sendiri dan
//   langsung return; selesai/gagal dilaporkan lewat callback
//   host.onConnectFinished dari thread itu. Callback event/
//   log/tun_builder/socket_protect datang dari thread connect
//   core (sesuai dokumentasi ovpncli.hpp).
// - Callback ke Kotlin: AttachCurrentThread bila thread belum
//   terpasang, exception Kotlin dibersihkan (tidak boleh
//   menyeberang balik ke core C++), nilai default jujur
//   (false/-1/null) dikembalikan ke core.
// - socket_protect WAJIB diteruskan ke VpnService.protect(fd)
//   di Kotlin: default upstream return true TANPA protect,
//   yang akan membuat trafik core masuk TUN sendiri (loop).
// - tun_builder_establish mengembalikan fd TUN dari
//   VpnService.Builder.establish().detachFd() di Kotlin;
//   kepemilikan fd pindah ke core (core yang menutupnya).
// - External PKI (cert/key di Android Keystore) belum
//   didukung: callback diteruskan ke host yang gagal jujur
//   (return null -> error=true + errorText di sini), bukan
//   pura-pura punya sertifikat.
#include <jni.h>
#include <android/log.h>

#include <atomic>
#include <cstdarg>
#include <cstring>
#include <memory>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

#include <openvpn/io/io.hpp>
#include "ovpncli.hpp"

namespace {

using namespace openvpn::ClientAPI;

constexpr const char *kLogTag = "LuwakOpenVpn";

// ------------------------------------------------------------------
// Bantu JNI: ByteArray UTF-8 <-> std::string
// ------------------------------------------------------------------

std::string bytesToString(JNIEnv *env, jbyteArray arr)
{
    if (!arr)
        return std::string();
    const jsize len = env->GetArrayLength(arr);
    if (len <= 0)
        return std::string();
    std::string out(static_cast<size_t>(len), '\0');
    env->GetByteArrayRegion(arr, 0, len,
                            reinterpret_cast<jbyte *>(out.data()));
    if (env->ExceptionCheck())
        env->ExceptionClear();
    return out;
}

jbyteArray stringToBytes(JNIEnv *env, const std::string &s)
{
    jbyteArray arr = env->NewByteArray(static_cast<jsize>(s.size()));
    if (!arr)
    {
        if (env->ExceptionCheck())
            env->ExceptionClear();
        return nullptr;
    }
    if (!s.empty())
    {
        env->SetByteArrayRegion(
            arr, 0, static_cast<jsize>(s.size()),
            reinterpret_cast<const jbyte *>(s.data()));
    }
    return arr;
}

// Array<ByteArray> Kotlin dari daftar string (hasil eval dll).
jobjectArray stringsToByteArrays(JNIEnv *env,
                                 const std::vector<std::string> &items)
{
    jclass byteArrayClass = env->FindClass("[B");
    if (!byteArrayClass)
    {
        if (env->ExceptionCheck())
            env->ExceptionClear();
        return nullptr;
    }
    jobjectArray out = env->NewObjectArray(
        static_cast<jsize>(items.size()), byteArrayClass, nullptr);
    env->DeleteLocalRef(byteArrayClass);
    if (!out)
    {
        if (env->ExceptionCheck())
            env->ExceptionClear();
        return nullptr;
    }
    for (size_t i = 0; i < items.size(); ++i)
    {
        jbyteArray item = stringToBytes(env, items[i]);
        env->SetObjectArrayElement(out, static_cast<jsize>(i), item);
        if (item)
            env->DeleteLocalRef(item);
    }
    return out;
}

std::vector<std::string> byteArraysToStrings(JNIEnv *env, jobjectArray arr)
{
    std::vector<std::string> out;
    if (!arr)
        return out;
    const jsize len = env->GetArrayLength(arr);
    for (jsize i = 0; i < len; ++i)
    {
        auto item = static_cast<jbyteArray>(
            env->GetObjectArrayElement(arr, i));
        out.push_back(bytesToString(env, item));
        if (item)
            env->DeleteLocalRef(item);
    }
    if (env->ExceptionCheck())
        env->ExceptionClear();
    return out;
}

// RAII: pasang thread native ke JVM hanya bila belum terpasang,
// lepas lagi hanya bila kita yang memasang.
struct JniAttach
{
    JavaVM *vm = nullptr;
    JNIEnv *env = nullptr;
    bool attachedHere = false;

    explicit JniAttach(JavaVM *vm_) : vm(vm_)
    {
        if (!vm)
            return;
        void *raw = nullptr;
        const jint rc = vm->GetEnv(&raw, JNI_VERSION_1_6);
        if (rc == JNI_OK)
        {
            env = static_cast<JNIEnv *>(raw);
        }
        else if (rc == JNI_EDETACHED)
        {
            if (vm->AttachCurrentThread(&env, nullptr) == JNI_OK)
                attachedHere = true;
            else
                env = nullptr;
        }
    }

    ~JniAttach()
    {
        if (attachedHere && vm)
            vm->DetachCurrentThread();
    }

    JniAttach(const JniAttach &) = delete;
    JniAttach &operator=(const JniAttach &) = delete;
};

// Method ID callback host Kotlin (OpenVpnHost). Di-cache sekali
// saat nativeCreate dari class objek host yang diberikan.
struct HostMethods
{
    jmethodID onEvent = nullptr;              // (ZZ[B[B)V
    jmethodID onLog = nullptr;                // ([B)V
    jmethodID onAccEvent = nullptr;           // ([B[B)V
    jmethodID onExternalPkiCert = nullptr;    // ([B)[B
    jmethodID onExternalPkiSign = nullptr;    // ([B[B[B[B)[B
    jmethodID onConnectFinished = nullptr;    // (Z[B[B)V
    jmethodID socketProtect = nullptr;        // (I[BZ)Z
    jmethodID tunNew = nullptr;               // ()Z
    jmethodID tunSetLayer = nullptr;          // (I)Z
    jmethodID tunSetRemoteAddress = nullptr;  // ([BZ)Z
    jmethodID tunAddAddress = nullptr;        // ([BI[BZZ)Z
    jmethodID tunSetRouteMetricDefault = nullptr; // (I)Z
    jmethodID tunRerouteGw = nullptr;         // (ZZI)Z
    jmethodID tunAddRoute = nullptr;          // ([BIIZ)Z
    jmethodID tunExcludeRoute = nullptr;      // ([BIIZ)Z
    jmethodID tunSetDnsOptions = nullptr;     // ([[B[I[[B)Z
    jmethodID tunSetMtu = nullptr;            // (I)Z
    jmethodID tunSetSessionName = nullptr;    // ([B)Z
    jmethodID tunAddProxyBypass = nullptr;    // ([B)Z
    jmethodID tunSetProxyAutoConfigUrl = nullptr; // ([B)Z
    jmethodID tunSetProxyHttp = nullptr;      // ([BI)Z
    jmethodID tunSetProxyHttps = nullptr;     // ([BI)Z
    jmethodID tunAddWinsServer = nullptr;     // ([B)Z
    jmethodID tunSetAllowFamily = nullptr;    // (IZ)Z
    jmethodID tunSetAllowLocalDns = nullptr;  // (Z)Z
    jmethodID tunPersist = nullptr;           // ()Z
    jmethodID tunGetLocalNetworks = nullptr;  // (Z)[[B
    jmethodID tunEstablishLite = nullptr;     // ()V
    jmethodID tunEstablish = nullptr;         // ()I
    jmethodID tunTeardown = nullptr;          // (Z)V

    bool complete() const
    {
        return onEvent && onLog && onAccEvent && onExternalPkiCert &&
               onExternalPkiSign && onConnectFinished && socketProtect &&
               tunNew && tunSetLayer && tunSetRemoteAddress &&
               tunAddAddress && tunSetRouteMetricDefault && tunRerouteGw &&
               tunAddRoute && tunExcludeRoute && tunSetDnsOptions &&
               tunSetMtu && tunSetSessionName && tunAddProxyBypass &&
               tunSetProxyAutoConfigUrl && tunSetProxyHttp &&
               tunSetProxyHttps && tunAddWinsServer && tunSetAllowFamily &&
               tunSetAllowLocalDns && tunPersist && tunGetLocalNetworks &&
               tunEstablishLite && tunEstablish && tunTeardown;
    }
};

struct Session;

class LuwakOpenVpnClient : public OpenVPNClient
{
  public:
    explicit LuwakOpenVpnClient(Session *session) : session_(session) {}

    // Timeout koneksi awal: jangan pause (pause = tunnel
    // menggantung menunggu resume yang tidak ada UI-nya);
    // biarkan core gagal/reconnect menurut aturannya, engine
    // Kotlin yang membatasi waktu connect pertama.
    bool pause_on_connection_timeout() override { return false; }

    void event(const Event &ev) override;
    void acc_event(const AppCustomControlMessageEvent &ev) override;
    void log(const LogInfo &info) override;
    void external_pki_cert_request(ExternalPKICertRequest &req) override;
    void external_pki_sign_request(ExternalPKISignRequest &req) override;
    bool socket_protect(openvpn_io::detail::socket_type socket,
                        std::string remote, bool ipv6) override;

    // TunBuilderBase: default upstream hampir semua return
    // false/-1, jadi semua diteruskan ke host Kotlin yang
    // mengumpulkan state lalu membangun VpnService.Builder
    // saat tun_builder_establish.
    bool tun_builder_new() override;
    bool tun_builder_set_layer(int layer) override;
    bool tun_builder_set_remote_address(const std::string &address,
                                        bool ipv6) override;
    bool tun_builder_add_address(const std::string &address,
                                 int prefix_length,
                                 const std::string &gateway,
                                 bool ipv6, bool net30) override;
    bool tun_builder_set_route_metric_default(int metric) override;
    bool tun_builder_reroute_gw(bool ipv4, bool ipv6,
                                unsigned int flags) override;
    bool tun_builder_add_route(const std::string &address,
                               int prefix_length, int metric,
                               bool ipv6) override;
    bool tun_builder_exclude_route(const std::string &address,
                                   int prefix_length, int metric,
                                   bool ipv6) override;
    bool tun_builder_set_dns_options(const openvpn::DnsOptions &dns) override;
    bool tun_builder_set_mtu(int mtu) override;
    bool tun_builder_set_session_name(const std::string &name) override;
    bool tun_builder_add_proxy_bypass(const std::string &bypass_host) override;
    bool tun_builder_set_proxy_auto_config_url(const std::string &url) override;
    bool tun_builder_set_proxy_http(const std::string &host, int port) override;
    bool tun_builder_set_proxy_https(const std::string &host, int port) override;
    bool tun_builder_add_wins_server(const std::string &address) override;
    bool tun_builder_set_allow_family(int af, bool allow) override;
    bool tun_builder_set_allow_local_dns(bool allow) override;
    int tun_builder_establish() override;
    bool tun_builder_persist() override;
    std::vector<std::string> tun_builder_get_local_networks(bool ipv6) override;
    void tun_builder_establish_lite() override;
    void tun_builder_teardown(bool disconnect) override;

  private:
    Session *session_;
};

struct Session
{
    JavaVM *vm = nullptr;
    jobject host = nullptr; // global ref
    HostMethods methods;
    std::unique_ptr<LuwakOpenVpnClient> client;

    std::mutex mutex;
    std::thread connectThread;
    std::atomic<bool> connectStarted{false};
    std::atomic<bool> connectRunning{false};
    std::atomic<bool> stopRequested{false};

    // Panggil method host; kembalikan env siap pakai atau
    // nullptr bila JVM/host tidak tersedia. Pemanggil wajib
    // memeriksa + membersihkan exception sesudah call.
    bool ready(JniAttach &attach) const
    {
        return attach.env != nullptr && host != nullptr;
    }
};

bool clearException(JNIEnv *env)
{
    if (env->ExceptionCheck())
    {
        env->ExceptionClear();
        return true;
    }
    return false;
}

// Helper callback umum. Semua mengembalikan default jujur
// bila host tidak tersedia / Kotlin melempar exception.
bool callHostBool(Session *s, jmethodID method, ...)
{
    JniAttach attach(s->vm);
    if (!s->ready(attach) || !method)
        return false;
    va_list args;
    va_start(args, method);
    const jboolean result =
        attach.env->CallBooleanMethodV(s->host, method, args);
    va_end(args);
    if (clearException(attach.env))
        return false;
    return result == JNI_TRUE;
}

void callHostVoid(Session *s, jmethodID method, ...)
{
    JniAttach attach(s->vm);
    if (!s->ready(attach) || !method)
        return;
    va_list args;
    va_start(args, method);
    attach.env->CallVoidMethodV(s->host, method, args);
    va_end(args);
    clearException(attach.env);
}

// Callback bool dengan satu argumen string ByteArray.
bool callHostBoolString(Session *s, jmethodID method,
                        const std::string &value)
{
    JniAttach attach(s->vm);
    if (!s->ready(attach) || !method)
        return false;
    jbyteArray bytes = stringToBytes(attach.env, value);
    const jboolean result =
        attach.env->CallBooleanMethod(s->host, method, bytes);
    if (bytes)
        attach.env->DeleteLocalRef(bytes);
    if (clearException(attach.env))
        return false;
    return result == JNI_TRUE;
}

// Callback bool string + int (proxy http/https).
bool callHostBoolStringInt(Session *s, jmethodID method,
                           const std::string &value, int number)
{
    JniAttach attach(s->vm);
    if (!s->ready(attach) || !method)
        return false;
    jbyteArray bytes = stringToBytes(attach.env, value);
    const jboolean result = attach.env->CallBooleanMethod(
        s->host, method, bytes, static_cast<jint>(number));
    if (bytes)
        attach.env->DeleteLocalRef(bytes);
    if (clearException(attach.env))
        return false;
    return result == JNI_TRUE;
}

// ------------------------------------------------------------------
// Implementasi callback client -> host Kotlin
// ------------------------------------------------------------------

void LuwakOpenVpnClient::event(const Event &ev)
{
    JniAttach attach(session_->vm);
    if (!session_->ready(attach))
        return;
    jbyteArray name = stringToBytes(attach.env, ev.name);
    jbyteArray info = stringToBytes(attach.env, ev.info);
    attach.env->CallVoidMethod(session_->host, session_->methods.onEvent,
                               ev.error ? JNI_TRUE : JNI_FALSE,
                               ev.fatal ? JNI_TRUE : JNI_FALSE,
                               name, info);
    if (name)
        attach.env->DeleteLocalRef(name);
    if (info)
        attach.env->DeleteLocalRef(info);
    clearException(attach.env);
}

void LuwakOpenVpnClient::acc_event(const AppCustomControlMessageEvent &ev)
{
    JniAttach attach(session_->vm);
    if (!session_->ready(attach))
        return;
    jbyteArray protocol = stringToBytes(attach.env, ev.protocol);
    jbyteArray payload = stringToBytes(attach.env, ev.payload);
    attach.env->CallVoidMethod(session_->host, session_->methods.onAccEvent,
                               protocol, payload);
    if (protocol)
        attach.env->DeleteLocalRef(protocol);
    if (payload)
        attach.env->DeleteLocalRef(payload);
    clearException(attach.env);
}

void LuwakOpenVpnClient::log(const LogInfo &info)
{
    JniAttach attach(session_->vm);
    if (!session_->ready(attach))
        return;
    jbyteArray text = stringToBytes(attach.env, info.text);
    attach.env->CallVoidMethod(session_->host, session_->methods.onLog, text);
    if (text)
        attach.env->DeleteLocalRef(text);
    clearException(attach.env);
}

void LuwakOpenVpnClient::external_pki_cert_request(ExternalPKICertRequest &req)
{
    // Host mengembalikan sertifikat PEM sebagai ByteArray, atau
    // null untuk gagal jujur (jalur Luwaklieuk saat ini: cert/
    // key Keystore belum didukung).
    JniAttach attach(session_->vm);
    std::string cert;
    bool ok = false;
    if (session_->ready(attach))
    {
        jbyteArray alias = stringToBytes(attach.env, req.alias);
        auto result = static_cast<jbyteArray>(attach.env->CallObjectMethod(
            session_->host, session_->methods.onExternalPkiCert, alias));
        if (alias)
            attach.env->DeleteLocalRef(alias);
        if (!clearException(attach.env) && result)
        {
            cert = bytesToString(attach.env, result);
            ok = !cert.empty();
        }
        if (result)
            attach.env->DeleteLocalRef(result);
    }
    if (ok)
    {
        req.cert = cert;
        req.error = false;
    }
    else
    {
        req.error = true;
        req.errorText =
            "External PKI belum didukung Luwaklieuk (cert/key di "
            "Android Keystore) — pakai profil dengan cert/key inline";
    }
}

void LuwakOpenVpnClient::external_pki_sign_request(ExternalPKISignRequest &req)
{
    JniAttach attach(session_->vm);
    std::string sig;
    bool ok = false;
    if (session_->ready(attach))
    {
        jbyteArray alias = stringToBytes(attach.env, req.alias);
        jbyteArray algorithm = stringToBytes(attach.env, req.algorithm);
        jbyteArray hashalg = stringToBytes(attach.env, req.hashalg);
        jbyteArray saltlen = stringToBytes(attach.env, req.saltlen);
        auto result = static_cast<jbyteArray>(attach.env->CallObjectMethod(
            session_->host, session_->methods.onExternalPkiSign,
            alias, algorithm, hashalg, saltlen));
        if (alias)
            attach.env->DeleteLocalRef(alias);
        if (algorithm)
            attach.env->DeleteLocalRef(algorithm);
        if (hashalg)
            attach.env->DeleteLocalRef(hashalg);
        if (saltlen)
            attach.env->DeleteLocalRef(saltlen);
        if (!clearException(attach.env) && result)
        {
            sig = bytesToString(attach.env, result);
            ok = !sig.empty();
        }
        if (result)
            attach.env->DeleteLocalRef(result);
    }
    if (ok)
    {
        req.sig = sig;
        req.error = false;
    }
    else
    {
        req.error = true;
        req.errorText =
            "External PKI belum didukung Luwaklieuk (tanda tangan "
            "Keystore) — pakai profil dengan cert/key inline";
    }
}

bool LuwakOpenVpnClient::socket_protect(
    openvpn_io::detail::socket_type socket, std::string remote, bool ipv6)
{
    // socket_type di POSIX/Android adalah fd int. Return false
    // (protect gagal) membuat core berhenti jujur, bukan jalan
    // tanpa protect lalu loop masuk TUN sendiri.
    JniAttach attach(session_->vm);
    if (!session_->ready(attach))
        return false;
    jbyteArray remoteBytes = stringToBytes(attach.env, remote);
    const jboolean result = attach.env->CallBooleanMethod(
        session_->host, session_->methods.socketProtect,
        static_cast<jint>(socket), remoteBytes,
        ipv6 ? JNI_TRUE : JNI_FALSE);
    if (remoteBytes)
        attach.env->DeleteLocalRef(remoteBytes);
    if (clearException(attach.env))
        return false;
    return result == JNI_TRUE;
}

bool LuwakOpenVpnClient::tun_builder_new()
{
    return callHostBool(session_, session_->methods.tunNew);
}

bool LuwakOpenVpnClient::tun_builder_set_layer(int layer)
{
    return callHostBool(session_, session_->methods.tunSetLayer,
                        static_cast<jint>(layer));
}

bool LuwakOpenVpnClient::tun_builder_set_remote_address(
    const std::string &address, bool ipv6)
{
    JniAttach attach(session_->vm);
    if (!session_->ready(attach))
        return false;
    jbyteArray bytes = stringToBytes(attach.env, address);
    const jboolean result = attach.env->CallBooleanMethod(
        session_->host, session_->methods.tunSetRemoteAddress, bytes,
        ipv6 ? JNI_TRUE : JNI_FALSE);
    if (bytes)
        attach.env->DeleteLocalRef(bytes);
    if (clearException(attach.env))
        return false;
    return result == JNI_TRUE;
}

bool LuwakOpenVpnClient::tun_builder_add_address(
    const std::string &address, int prefix_length,
    const std::string &gateway, bool ipv6, bool net30)
{
    JniAttach attach(session_->vm);
    if (!session_->ready(attach))
        return false;
    jbyteArray addrBytes = stringToBytes(attach.env, address);
    jbyteArray gwBytes = stringToBytes(attach.env, gateway);
    const jboolean result = attach.env->CallBooleanMethod(
        session_->host, session_->methods.tunAddAddress, addrBytes,
        static_cast<jint>(prefix_length), gwBytes,
        ipv6 ? JNI_TRUE : JNI_FALSE, net30 ? JNI_TRUE : JNI_FALSE);
    if (addrBytes)
        attach.env->DeleteLocalRef(addrBytes);
    if (gwBytes)
        attach.env->DeleteLocalRef(gwBytes);
    if (clearException(attach.env))
        return false;
    return result == JNI_TRUE;
}

bool LuwakOpenVpnClient::tun_builder_set_route_metric_default(int metric)
{
    return callHostBool(session_, session_->methods.tunSetRouteMetricDefault,
                        static_cast<jint>(metric));
}

bool LuwakOpenVpnClient::tun_builder_reroute_gw(bool ipv4, bool ipv6,
                                                unsigned int flags)
{
    return callHostBool(session_, session_->methods.tunRerouteGw,
                        ipv4 ? JNI_TRUE : JNI_FALSE,
                        ipv6 ? JNI_TRUE : JNI_FALSE,
                        static_cast<jint>(flags));
}

namespace {
bool callRoute(Session *s, jmethodID method, const std::string &address,
               int prefix_length, int metric, bool ipv6)
{
    JniAttach attach(s->vm);
    if (!s->ready(attach) || !method)
        return false;
    jbyteArray bytes = stringToBytes(attach.env, address);
    const jboolean result = attach.env->CallBooleanMethod(
        s->host, method, bytes, static_cast<jint>(prefix_length),
        static_cast<jint>(metric), ipv6 ? JNI_TRUE : JNI_FALSE);
    if (bytes)
        attach.env->DeleteLocalRef(bytes);
    if (clearException(attach.env))
        return false;
    return result == JNI_TRUE;
}
} // namespace

bool LuwakOpenVpnClient::tun_builder_add_route(const std::string &address,
                                               int prefix_length, int metric,
                                               bool ipv6)
{
    return callRoute(session_, session_->methods.tunAddRoute, address,
                     prefix_length, metric, ipv6);
}

bool LuwakOpenVpnClient::tun_builder_exclude_route(const std::string &address,
                                                   int prefix_length,
                                                   int metric, bool ipv6)
{
    return callRoute(session_, session_->methods.tunExcludeRoute, address,
                     prefix_length, metric, ipv6);
}

bool LuwakOpenVpnClient::tun_builder_set_dns_options(
    const openvpn::DnsOptions &dns)
{
    // Ratakan DnsOptions: alamat server (+port) menurut urutan
    // prioritas map, dan search domain. Transport DoT/DoH,
    // DNSSEC, SNI dari opsi --dns tidak punya padanan
    // VpnService.Builder; host Kotlin mencatatnya di log bila
    // port bukan 53 (Builder hanya menerima alamat).
    std::vector<std::string> servers;
    std::vector<jint> ports;
    for (const auto &entry : dns.servers)
    {
        for (const auto &addr : entry.second.addresses)
        {
            servers.push_back(addr.address);
            ports.push_back(static_cast<jint>(addr.port));
        }
    }
    std::vector<std::string> domains;
    for (const auto &domain : dns.search_domains)
        domains.push_back(domain.domain);

    JniAttach attach(session_->vm);
    if (!session_->ready(attach))
        return false;
    jobjectArray serverArr = stringsToByteArrays(attach.env, servers);
    jintArray portArr =
        attach.env->NewIntArray(static_cast<jsize>(ports.size()));
    if (portArr && !ports.empty())
    {
        attach.env->SetIntArrayRegion(
            portArr, 0, static_cast<jsize>(ports.size()), ports.data());
    }
    jobjectArray domainArr = stringsToByteArrays(attach.env, domains);
    const jboolean result = attach.env->CallBooleanMethod(
        session_->host, session_->methods.tunSetDnsOptions,
        serverArr, portArr, domainArr);
    if (serverArr)
        attach.env->DeleteLocalRef(serverArr);
    if (portArr)
        attach.env->DeleteLocalRef(portArr);
    if (domainArr)
        attach.env->DeleteLocalRef(domainArr);
    if (clearException(attach.env))
        return false;
    return result == JNI_TRUE;
}

bool LuwakOpenVpnClient::tun_builder_set_mtu(int mtu)
{
    return callHostBool(session_, session_->methods.tunSetMtu,
                        static_cast<jint>(mtu));
}

bool LuwakOpenVpnClient::tun_builder_set_session_name(const std::string &name)
{
    return callHostBoolString(session_, session_->methods.tunSetSessionName,
                              name);
}

bool LuwakOpenVpnClient::tun_builder_add_proxy_bypass(
    const std::string &bypass_host)
{
    return callHostBoolString(session_, session_->methods.tunAddProxyBypass,
                              bypass_host);
}

bool LuwakOpenVpnClient::tun_builder_set_proxy_auto_config_url(
    const std::string &url)
{
    return callHostBoolString(
        session_, session_->methods.tunSetProxyAutoConfigUrl, url);
}

bool LuwakOpenVpnClient::tun_builder_set_proxy_http(const std::string &host,
                                                    int port)
{
    return callHostBoolStringInt(session_, session_->methods.tunSetProxyHttp,
                                 host, port);
}

bool LuwakOpenVpnClient::tun_builder_set_proxy_https(const std::string &host,
                                                     int port)
{
    return callHostBoolStringInt(session_, session_->methods.tunSetProxyHttps,
                                 host, port);
}

bool LuwakOpenVpnClient::tun_builder_add_wins_server(
    const std::string &address)
{
    return callHostBoolString(session_, session_->methods.tunAddWinsServer,
                              address);
}

bool LuwakOpenVpnClient::tun_builder_set_allow_family(int af, bool allow)
{
    return callHostBool(session_, session_->methods.tunSetAllowFamily,
                        static_cast<jint>(af),
                        allow ? JNI_TRUE : JNI_FALSE);
}

bool LuwakOpenVpnClient::tun_builder_set_allow_local_dns(bool allow)
{
    return callHostBool(session_, session_->methods.tunSetAllowLocalDns,
                        allow ? JNI_TRUE : JNI_FALSE);
}

int LuwakOpenVpnClient::tun_builder_establish()
{
    JniAttach attach(session_->vm);
    if (!session_->ready(attach))
        return -1;
    const jint fd = attach.env->CallIntMethod(
        session_->host, session_->methods.tunEstablish);
    if (clearException(attach.env))
        return -1;
    return static_cast<int>(fd);
}

bool LuwakOpenVpnClient::tun_builder_persist()
{
    // Host Kotlin mengembalikan false: TUN tidak di-persist
    // antar reconnect, tiap reconnect membangun Builder baru
    // (route/DNS bisa berubah dari push server).
    return callHostBool(session_, session_->methods.tunPersist);
}

std::vector<std::string> LuwakOpenVpnClient::tun_builder_get_local_networks(
    bool ipv6)
{
    JniAttach attach(session_->vm);
    if (!session_->ready(attach))
        return {};
    auto result = static_cast<jobjectArray>(attach.env->CallObjectMethod(
        session_->host, session_->methods.tunGetLocalNetworks,
        ipv6 ? JNI_TRUE : JNI_FALSE));
    std::vector<std::string> out;
    if (!clearException(attach.env) && result)
        out = byteArraysToStrings(attach.env, result);
    if (result)
        attach.env->DeleteLocalRef(result);
    return out;
}

void LuwakOpenVpnClient::tun_builder_establish_lite()
{
    callHostVoid(session_, session_->methods.tunEstablishLite);
}

void LuwakOpenVpnClient::tun_builder_teardown(bool disconnect)
{
    callHostVoid(session_, session_->methods.tunTeardown,
                 disconnect ? JNI_TRUE : JNI_FALSE);
}

Session *fromHandle(jlong handle)
{
    return reinterpret_cast<Session *>(static_cast<intptr_t>(handle));
}

std::string boolText(bool value) { return value ? "true" : "false"; }

} // namespace

// ------------------------------------------------------------------
// JNI entry points (OpenVpnNative.kt)
// ------------------------------------------------------------------

extern "C" JNIEXPORT jlong JNICALL
Java_com_luwaklieuk_tunnel_core_openvpn_OpenVpnNative_nativeCreate(
    JNIEnv *env, jobject /*thiz*/, jobject host)
{
    if (!host)
        return 0;
    auto session = std::make_unique<Session>();
    if (env->GetJavaVM(&session->vm) != JNI_OK)
        return 0;
    session->host = env->NewGlobalRef(host);
    if (!session->host)
    {
        clearException(env);
        return 0;
    }
    jclass hostClass = env->GetObjectClass(host);
    if (!hostClass)
    {
        clearException(env);
        env->DeleteGlobalRef(session->host);
        return 0;
    }
    HostMethods &m = session->methods;
    auto lookup = [&](const char *name, const char *sig) {
        jmethodID id = env->GetMethodID(hostClass, name, sig);
        if (!id)
            clearException(env);
        return id;
    };
    m.onEvent = lookup("onEvent", "(ZZ[B[B)V");
    m.onLog = lookup("onLog", "([B)V");
    m.onAccEvent = lookup("onAccEvent", "([B[B)V");
    m.onExternalPkiCert = lookup("onExternalPkiCertRequest", "([B)[B");
    m.onExternalPkiSign =
        lookup("onExternalPkiSignRequest", "([B[B[B[B)[B");
    m.onConnectFinished = lookup("onConnectFinished", "(Z[B[B)V");
    m.socketProtect = lookup("socketProtect", "(I[BZ)Z");
    m.tunNew = lookup("tunNew", "()Z");
    m.tunSetLayer = lookup("tunSetLayer", "(I)Z");
    m.tunSetRemoteAddress = lookup("tunSetRemoteAddress", "([BZ)Z");
    m.tunAddAddress = lookup("tunAddAddress", "([BI[BZZ)Z");
    m.tunSetRouteMetricDefault = lookup("tunSetRouteMetricDefault", "(I)Z");
    m.tunRerouteGw = lookup("tunRerouteGw", "(ZZI)Z");
    m.tunAddRoute = lookup("tunAddRoute", "([BIIZ)Z");
    m.tunExcludeRoute = lookup("tunExcludeRoute", "([BIIZ)Z");
    m.tunSetDnsOptions = lookup("tunSetDnsOptions", "([[B[I[[B)Z");
    m.tunSetMtu = lookup("tunSetMtu", "(I)Z");
    m.tunSetSessionName = lookup("tunSetSessionName", "([B)Z");
    m.tunAddProxyBypass = lookup("tunAddProxyBypass", "([B)Z");
    m.tunSetProxyAutoConfigUrl =
        lookup("tunSetProxyAutoConfigUrl", "([B)Z");
    m.tunSetProxyHttp = lookup("tunSetProxyHttp", "([BI)Z");
    m.tunSetProxyHttps = lookup("tunSetProxyHttps", "([BI)Z");
    m.tunAddWinsServer = lookup("tunAddWinsServer", "([B)Z");
    m.tunSetAllowFamily = lookup("tunSetAllowFamily", "(IZ)Z");
    m.tunSetAllowLocalDns = lookup("tunSetAllowLocalDns", "(Z)Z");
    m.tunPersist = lookup("tunPersist", "()Z");
    m.tunGetLocalNetworks = lookup("tunGetLocalNetworks", "(Z)[[B");
    m.tunEstablishLite = lookup("tunEstablishLite", "()V");
    m.tunEstablish = lookup("tunEstablish", "()I");
    m.tunTeardown = lookup("tunTeardown", "(Z)V");
    env->DeleteLocalRef(hostClass);
    if (!m.complete())
    {
        __android_log_print(
            ANDROID_LOG_ERROR, kLogTag,
            "nativeCreate: method host Kotlin tidak lengkap "
            "(signature OpenVpnHost berubah?)");
        env->DeleteGlobalRef(session->host);
        return 0;
    }
    session->client = std::make_unique<LuwakOpenVpnClient>(session.get());
    return static_cast<jlong>(
        reinterpret_cast<intptr_t>(session.release()));
}

extern "C" JNIEXPORT void JNICALL
Java_com_luwaklieuk_tunnel_core_openvpn_OpenVpnNative_nativeDestroy(
    JNIEnv *env, jobject /*thiz*/, jlong handle)
{
    Session *session = fromHandle(handle);
    if (!session)
        return;
    // Hentikan core lalu tunggu thread connect selesai sebelum
    // membebaskan session/host: callback core tidak boleh
    // menyentuh memori yang sudah dibebaskan. Pemanggil Kotlin
    // menjalankan ini di thread latar (bukan main thread).
    session->stopRequested.store(true);
    if (session->connectRunning.load() && session->client)
    {
        try
        {
            session->client->stop();
        }
        catch (...)
        {
        }
    }
    if (session->connectThread.joinable())
        session->connectThread.join();
    if (session->host)
        env->DeleteGlobalRef(session->host);
    delete session;
}

// Indeks hasil eval (kontrak OpenVpnNative.EvalResult):
// 0 error, 1 message, 2 userlockedUsername, 3 profileName,
// 4 friendlyName, 5 autologin, 6 externalPki,
// 7 staticChallenge, 8 staticChallengeEcho,
// 9 privateKeyPasswordRequired, 10 remoteHost, 11 remotePort,
// 12 remoteProto. Boolean sebagai teks "true"/"false".
// vpnCa/serverList sengaja tidak diseberangkan (tidak dipakai
// UI; CA PEM besar dan tidak perlu keluar dari core).
extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_luwaklieuk_tunnel_core_openvpn_OpenVpnNative_nativeEval(
    JNIEnv *env, jobject /*thiz*/, jlong handle, jbyteArray content,
    jbyteArray guiVersion, jint connTimeoutSec,
    jbyteArray compressionMode)
{
    Session *session = fromHandle(handle);
    std::vector<std::string> fields(13);
    fields[0] = "true";
    if (!session || !session->client)
    {
        fields[1] = "sesi OpenVPN native tidak ada";
        return stringsToByteArrays(env, fields);
    }
    try
    {
        Config config;
        config.content = bytesToString(env, content);
        config.guiVersion = bytesToString(env, guiVersion);
        // 0 = core retry tanpa batas; engine Kotlin membatasi
        // connect pertama dengan latch timeout + stop().
        config.connTimeout = connTimeoutSec;
        // Kompresi ditentukan Kotlin dari profil: "asym"
        // hanya bila profil memang meminta kompresi (lz4);
        // profil tanpa kompresi memakai "no" — stub framing
        // asym tidak kompatibel dengan server tanpa kompresi
        // / comp-lzo no (SoftEther: CONNECTED, TUN masuk 0,
        // KEEPALIVE_TIMEOUT; bukti HP 2026-12-29). Nilai tak
        // dikenal jatuh ke "no" yang aman.
        {
            const std::string mode = bytesToString(env, compressionMode);
            config.compressionMode =
                (mode == "asym" || mode == "yes") ? mode : "no";
        }
        // Izinkan cipher non-preferred (mis. AES-256-CBC yang
        // umum di profil penyedia); BF-CBC tetap mustahil tanpa
        // legacy provider OpenSSL dan ditolak preflight. Legacy
        // TIDAK diaktifkan.
        config.enableNonPreferredDCAlgorithms = true;
        config.enableLegacyAlgorithms = false;
        // Samakan level keamanan bawaan referensi resmi
        // (bedah struktur 2026-12-29 + kontrol sesi sama:
        // profil sama stabil di resmi, TUN masuk 0 di kita).
        // Dua opsi ini belum pernah kita set: profil sertifikat
        // legacy (RSA 1024/SHA1 diizinkan) dan TLS minimum 1.2.
        config.tlsCertProfileOverride = "legacy";
        config.tlsVersionMinOverride = "tls_1_2";
        // TUN tidak di-persist antar reconnect (host
        // tunPersist=false); samakan di Config.
        config.tunPersist = false;
        // DNS fallback Google TIDAK dipakai diam-diam: DNS
        // ditentukan push server / toggle Cloudflare / config,
        // semuanya di-log host Kotlin.
        config.googleDnsFallback = false;
        config.retryOnAuthFailed = false;

        const EvalConfig eval = session->client->eval_config(config);
        fields[0] = boolText(eval.error);
        fields[1] = eval.message;
        fields[2] = eval.userlockedUsername;
        fields[3] = eval.profileName;
        fields[4] = eval.friendlyName;
        fields[5] = boolText(eval.autologin);
        fields[6] = boolText(eval.externalPki);
        fields[7] = eval.staticChallenge;
        fields[8] = boolText(eval.staticChallengeEcho);
        fields[9] = boolText(eval.privateKeyPasswordRequired);
        fields[10] = eval.remoteHost;
        fields[11] = eval.remotePort;
        fields[12] = eval.remoteProto;
    }
    catch (const std::exception &e)
    {
        fields[0] = "true";
        fields[1] = std::string("eval_config gagal: ") + e.what();
    }
    catch (...)
    {
        fields[0] = "true";
        fields[1] = "eval_config gagal: exception native tidak dikenal";
    }
    return stringsToByteArrays(env, fields);
}

// Indeks hasil: 0 error, 1 status, 2 message.
extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_luwaklieuk_tunnel_core_openvpn_OpenVpnNative_nativeProvideCreds(
    JNIEnv *env, jobject /*thiz*/, jlong handle, jbyteArray username,
    jbyteArray password, jbyteArray proxyUsername, jbyteArray proxyPassword,
    jbyteArray response)
{
    Session *session = fromHandle(handle);
    std::vector<std::string> fields(3);
    fields[0] = "true";
    if (!session || !session->client)
    {
        fields[2] = "sesi OpenVPN native tidak ada";
        return stringsToByteArrays(env, fields);
    }
    try
    {
        ProvideCreds creds;
        creds.username = bytesToString(env, username);
        creds.password = bytesToString(env, password);
        creds.http_proxy_user = bytesToString(env, proxyUsername);
        creds.http_proxy_pass = bytesToString(env, proxyPassword);
        creds.response = bytesToString(env, response);
        const Status status = session->client->provide_creds(creds);
        fields[0] = boolText(status.error);
        fields[1] = status.status;
        fields[2] = status.message;
    }
    catch (const std::exception &e)
    {
        fields[0] = "true";
        fields[2] = std::string("provide_creds gagal: ") + e.what();
    }
    catch (...)
    {
        fields[0] = "true";
        fields[2] = "provide_creds gagal: exception native tidak dikenal";
    }
    return stringsToByteArrays(env, fields);
}

// Mulai connect() blocking di thread native. Return false
// bila sesi tidak ada / connect sudah pernah dimulai (satu
// sesi = satu connect; reconnect internal core tetap jalan
// di dalam connect() yang sama).
extern "C" JNIEXPORT jboolean JNICALL
Java_com_luwaklieuk_tunnel_core_openvpn_OpenVpnNative_nativeConnect(
    JNIEnv * /*env*/, jobject /*thiz*/, jlong handle)
{
    Session *session = fromHandle(handle);
    if (!session || !session->client)
        return JNI_FALSE;
    bool expected = false;
    if (!session->connectStarted.compare_exchange_strong(expected, true))
        return JNI_FALSE;
    try
    {
        session->connectThread = std::thread([session]() {
            Status status;
            status.error = true;
            if (session->stopRequested.load())
            {
                // stop() datang sebelum thread ini sempat masuk
                // connect(): jangan connect sama sekali.
                status.status = "CANCELLED";
                status.message = "connect dibatalkan sebelum mulai";
            }
            else
            {
                session->connectRunning.store(true);
                try
                {
                    status = session->client->connect();
                }
                catch (const std::exception &e)
                {
                    status.error = true;
                    status.status = "EXCEPTION";
                    status.message =
                        std::string("connect gagal: ") + e.what();
                }
                catch (...)
                {
                    status.error = true;
                    status.status = "EXCEPTION";
                    status.message =
                        "connect gagal: exception native tidak dikenal";
                }
                session->connectRunning.store(false);
            }
            // Laporkan selesai ke Kotlin (engine membedakan
            // gagal connect pertama vs sesi berakhir sesudah
            // CONNECTED).
            JniAttach attach(session->vm);
            if (session->ready(attach))
            {
                jbyteArray statusBytes =
                    stringToBytes(attach.env, status.status);
                jbyteArray messageBytes =
                    stringToBytes(attach.env, status.message);
                attach.env->CallVoidMethod(
                    session->host, session->methods.onConnectFinished,
                    status.error ? JNI_TRUE : JNI_FALSE,
                    statusBytes, messageBytes);
                if (statusBytes)
                    attach.env->DeleteLocalRef(statusBytes);
                if (messageBytes)
                    attach.env->DeleteLocalRef(messageBytes);
                clearException(attach.env);
            }
        });
    }
    catch (...)
    {
        session->connectStarted.store(false);
        return JNI_FALSE;
    }
    return JNI_TRUE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_luwaklieuk_tunnel_core_openvpn_OpenVpnNative_nativeStop(
    JNIEnv * /*env*/, jobject /*thiz*/, jlong handle)
{
    Session *session = fromHandle(handle);
    if (!session || !session->client)
        return;
    session->stopRequested.store(true);
    if (session->connectRunning.load())
    {
        try
        {
            session->client->stop();
        }
        catch (...)
        {
        }
    }
}

// Statistik: [tunBytesIn, tunPacketsIn, tunErrorsIn,
// tunBytesOut, tunPacketsOut, tunErrorsOut,
// transportBytesIn, transportBytesOut, transportPacketsIn,
// transportPacketsOut, lastPacketReceivedMs]
// tunBytesIn = ditulis ke TUN (download ke perangkat),
// tunBytesOut = dibaca dari TUN (upload) — lihat komentar
// inversion di ovpncli.cpp tun_stats().
extern "C" JNIEXPORT jlongArray JNICALL
Java_com_luwaklieuk_tunnel_core_openvpn_OpenVpnNative_nativeStats(
    JNIEnv *env, jobject /*thiz*/, jlong handle)
{
    jlong values[11] = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, -1};
    Session *session = fromHandle(handle);
    if (session && session->client)
    {
        try
        {
            const InterfaceStats tun = session->client->tun_stats();
            const TransportStats transport =
                session->client->transport_stats();
            values[0] = tun.bytesIn;
            values[1] = tun.packetsIn;
            values[2] = tun.errorsIn;
            values[3] = tun.bytesOut;
            values[4] = tun.packetsOut;
            values[5] = tun.errorsOut;
            values[6] = transport.bytesIn;
            values[7] = transport.bytesOut;
            values[8] = transport.packetsIn;
            values[9] = transport.packetsOut;
            values[10] = transport.lastPacketReceived;
        }
        catch (...)
        {
            // Statistik gagal dibaca = nol; pemanggil Kotlin
            // memperlakukan sesi mati sebagai tidak tersedia.
        }
    }
    jlongArray out = env->NewLongArray(11);
    if (out)
        env->SetLongArrayRegion(out, 0, 11, values);
    else
        clearException(env);
    return out;
}

// Indeks: 0 defined, 1 serverHost, 2 serverPort,
// 3 serverProto, 4 serverIp, 5 vpnIp4, 6 vpnIp6, 7 vpnMtu,
// 8 gw4, 9 gw6, 10 clientIp, 11 tunName.
extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_luwaklieuk_tunnel_core_openvpn_OpenVpnNative_nativeConnectionInfo(
    JNIEnv *env, jobject /*thiz*/, jlong handle)
{
    std::vector<std::string> fields(12);
    fields[0] = "false";
    Session *session = fromHandle(handle);
    if (session && session->client)
    {
        try
        {
            const ConnectionInfo info = session->client->connection_info();
            fields[0] = boolText(info.defined);
            fields[1] = info.serverHost;
            fields[2] = info.serverPort;
            fields[3] = info.serverProto;
            fields[4] = info.serverIp;
            fields[5] = info.vpnIp4;
            fields[6] = info.vpnIp6;
            fields[7] = info.vpnMtu;
            fields[8] = info.gw4;
            fields[9] = info.gw6;
            fields[10] = info.clientIp;
            fields[11] = info.tunName;
        }
        catch (...)
        {
        }
    }
    return stringsToByteArrays(env, fields);
}
