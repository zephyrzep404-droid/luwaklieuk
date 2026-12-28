package com.luwaklieuk.tunnel.ui.config

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luwaklieuk.tunnel.core.config.ConfigBackup
import com.luwaklieuk.tunnel.core.config.ConfigDetector
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.LockedExport
import com.luwaklieuk.tunnel.core.config.ServerKeyClient
import com.luwaklieuk.tunnel.core.config.SubscriptionLink
import com.luwaklieuk.tunnel.core.config.QrConfigCodec
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.RelativeExpiry
import com.luwaklieuk.tunnel.core.config.ServerListStore
import com.luwaklieuk.tunnel.core.config.StoredServer
import com.luwaklieuk.tunnel.core.mode.ConnectionState
import com.luwaklieuk.tunnel.core.mode.TunnelLogBus
import com.luwaklieuk.tunnel.core.net.Ping
import com.luwaklieuk.tunnel.core.net.PingResultBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ConfigUiState(
    /** Daftar server, SUDAH terurut: favorit dulu, lalu terbaru dulu. */
    val servers: List<StoredServer> = emptyList(),
    val activeConfigId: String? = null,
    /** Diturunkan dari daftar + activeConfigId. Null kalau daftar kosong.
     * MainActivity membaca field ini dan meneruskannya ke
     * HomeViewModel + ToolsViewModel — HARUS tetap ada. */
    val activeConfig: LuwakConfig? = null,
    val lastMessage: String = "",
    /**
     * Status banner UNTUK AKSI TERAKHIR saja (0.2.32):
     * true = aksi itu berhasil (hijau), false = aksi itu
     * gagal (merah), null = netral/berjalan. Setiap aksi
     * yang menulis [lastMessage] WAJIB menulis field ini
     * juga — jangan mewarisi status aksi sebelumnya
     * (dulu ping gagal bisa hijau warisan impor sukses,
     * simpan manual non-aktif bisa merah).
     */
    val lastImportOk: Boolean? = null,
    /**
     * Tombol "Ke Beranda — CONNECT" di banner hanya untuk
     * aksi yang baru saja menjadikan sebuah konfig aktif
     * (impor/manual/edit/pilih/pulihkan). Aksi lain —
     * termasuk Ping Semua, berhasil maupun gagal —
     * false, supaya tombol CONNECT tidak menyesatkan.
     * Sama seperti [lastImportOk]: ditulis ulang tiap aksi.
     */
    val lastMessageShowConnect: Boolean = false,
    /**
     * True selama parse/unlock impor berjalan di background
     * (antrean 5). Impor kedua ditolak jujur selama ini,
     * bukan menimpa pending yang sedang diproses.
     */
    val importRunning: Boolean = false,
    /** True selama Auto Ping berjalan (tombol dinonaktifkan). */
    val autoPingRunning: Boolean = false,
    /** Progres Ping Semua point 12: selesai dari total. */
    val autoPingDone: Int = 0,
    val autoPingTotal: Int = 0,
    /**
     * Id server tercepat hasil Auto Ping terakhir; null kalau
     * belum ada hasil / tidak ada yang merespons. UI MENAWARKAN
     * menjadikannya aktif — tidak pindah diam-diam.
     */
    val fastestServerId: String? = null,
    /** File .lwk terkunci menunggu kata sandi (0.1.48). */
    val pendingLockedName: String? = null,
    /**
     * Nama konfig impor yang akun/server-nya SAMA dengan
     * entri lama (0.1.95, permintaan conk): dialog tanya
     * perbarui lama atau tambah sebagai konfig baru.
     * Null = tidak ada yang menunggu keputusan.
     */
    val pendingDuplicateName: String? = null,
    /**
     * Nama entri lama yang sama akun/server-nya dengan
     * [pendingDuplicateName] (batch 5, temuan 11):
     * dialog dedup menyebut KEDUA konfig, bukan
     * generik "konfig ini".
     */
    val pendingDuplicateExistingName: String? = null,
    /**
     * Cadangan terkunci menunggu kata sandi (0.2.24):
     * nama file-nya, null = tidak ada yang menunggu.
     */
    val pendingBackupLockedName: String? = null,
    /**
     * Cadangan terbaca menunggu pilihan gabung/timpa
     * (0.2.24): jumlah konfig di cadangan, null = tidak
     * ada yang menunggu keputusan.
     */
    val pendingRestoreCount: Int? = null,
    /**
     * Nama file cadangan yang menunggu pilihan
     * gabung/timpa (batch 5, temuan 11), pasangan
     * [pendingRestoreCount].
     */
    val pendingRestoreName: String? = null
)

/**
 * Halaman Config: daftar server (multi-config).
 * ViewModel memanggil ConfigDetector.import(), lalu menyimpan
 * hasilnya ke daftar via ServerListStore (SharedPreferences).
 * activeConfig selalu diturunkan dari daftar + activeId.
 */
class ConfigViewModel : ViewModel() {

    // 0.1.39: ViewModel ini dibuat di komposisi pertama,
    // sebelum splash tampil — baca daftar tidak boleh
    // melempar apa pun ke startup.
    private val _uiState = MutableStateFlow(
        ConfigUiState(
            servers = runCatching { ServerListStore.load() }
                .getOrDefault(emptyList()),
            activeConfigId = runCatching {
                ServerListStore.loadActiveId()
            }.getOrNull()
        ).let { state ->
            state.copy(
                activeConfig = state.servers.firstOrNull { it.id == state.activeConfigId }?.config,
                // Pesan awal hanya kalau daftar BENAR-BENAR
                // kosong. Dulu teks "Belum ada config diimpor"
                // tampil terus walau Daftar Server sudah ada
                // isinya (tes perangkat 2026-12-12).
                // Kosong: empty state halaman yang menjelaskan,
                // bukan pesan basi di atas daftar.
                lastMessage = ""
            )
        }
    )
    val uiState: StateFlow<ConfigUiState> = _uiState.asStateFlow()

    private var autoPingJob: Job? = null

    /**
     * 0.2.39 point 3: simpan ditolak karena enkripsi
     * gagal — kabari jujur, keadaan UI tidak diubah
     * seolah tersimpan.
     */
    private fun saveRejected() {
        _uiState.update {
            it.copy(
                importRunning = false,
                autoPingRunning = false,
                pendingRestoreCount = null,
                pendingRestoreName = null,
                lastImportOk = false,
                lastMessageShowConnect = false,
                lastMessage =
                    ServerListStore.SAVE_REJECTED_MESSAGE
            )
        }
    }

    /**
     * Kunci konfig aktif selama tunnel menghubungkan/
     * terhubung/memutus (0.2.34): mengganti, mengedit,
     * menghapus, mengimpor, atau memulihkan konfig di
     * tengah sesi membuat Home menampilkan konfig baru
     * padahal tunnel yang jalan masih sesi lama.
     * Mengembalikan true kalau aksi harus ditolak.
     */
    private fun connectionLocked(action: String): Boolean {
        if (TunnelLogBus.connectionState.value ==
            ConnectionState.DISCONNECTED
        ) {
            return false
        }
        _uiState.update {
            it.copy(
                lastImportOk = false,
                lastMessageShowConnect = false,
                lastMessage = "Tunnel sedang aktif — putuskan " +
                    "dulu untuk $action. Konfig sesi yang " +
                    "jalan tidak diubah di tengah jalan."
            )
        }
        return true
    }

    fun importFile(fileName: String, bytes: ByteArray) {
        importBytes(fileName, bytes)
    }

    /**
     * Tempel teks/akun langsung di app (0.1.17): URI tunggal,
     * multi-URI campur (termasuk darktunnel:// + akun UDP
     * polos), subscription Base64, JSON terbuka, JSON Xray
     * mentah, profil .ovpn — routing importer yang SAMA
     * persis dengan impor file (ConfigDetector). Teks tempel
     * tidak pernah di-log / masuk notifikasi; yang dicatat
     * hanya nama sumber + mode + jumlah berhasil/gagal.
     */
    /**
     * Impor hasil pindai QR / QR dari gambar (0.2.23).
     * QR Luwaklieuk dibuka codec-nya lalu masuk jalur
     * impor file yang sama (terkunci tetap minta kata
     * sandi); QR link URI / JSON terbuka masuk jalur
     * tempel yang sama. Isi QR tidak pernah di-log.
     */
    fun importQrText(text: String) {
        if (QrConfigCodec.isQrConfig(text)) {
            val bytes = QrConfigCodec.decode(text)
            if (bytes == null) {
                reportImportFailure(
                    "QR Luwaklieuk rusak / tidak terbaca utuh " +
                        "— pindai ulang gambar yang lebih jelas, " +
                        "atau minta file .lwk-nya."
                )
                return
            }
            importBytes("qr-konfig.lwk", bytes)
            return
        }
        importPastedText(text)
    }

    /** Pesan gagal impor jujur dari jalur QR gambar/kamera. */
    fun reportImportFailure(message: String) {
        _uiState.update {
            it.copy(
                lastImportOk = false,
                lastMessageShowConnect = false,
                lastMessage = message
            )
        }
    }

    fun importPastedText(text: String) {
        if (text.isBlank()) {
            _uiState.update {
                it.copy(
                    lastImportOk = false,
                    lastMessageShowConnect = false,
                    lastMessage = "Tempel teks kosong — tempel link/akun/" +
                        "JSON konfig dulu."
                )
            }
            return
        }
        // Cap tempel (antrean 5): batas yang sama dengan
        // file, 2 MiB. Byte UTF-8 selalu >= jumlah char,
        // jadi teks yang char-nya saja sudah lewat batas
        // ditolak sebelum di-encode; sisanya dicek persis
        // di importBytes sesudah encode.
        if (text.length > ConfigDetector.MAX_IMPORT_BYTES) {
            _uiState.update {
                it.copy(
                    lastImportOk = false,
                    lastMessageShowConnect = false,
                    lastMessage = "Tempel teks terlalu besar " +
                        "(maksimum 2 MB) — impor ditolak sebelum " +
                        "dibaca. Tempel per bagian yang lebih kecil."
                )
            }
            return
        }
        // Link langganan HTTPS tunggal (0.3.9): unduh
        // isinya dulu (IO), lalu isi itu masuk jalur impor
        // yang sama (daftar URI / Base64 / JSON, dedup +
        // hitung berhasil/gagal apa adanya). URL tidak
        // pernah ditampilkan/di-log (membawa token akun).
        val subscriptionUrl = SubscriptionLink.detect(text)
        if (subscriptionUrl != null) {
            importSubscriptionLink(subscriptionUrl)
            return
        }
        importBytes("tempel-teks.txt", text.encodeToByteArray())
    }

    private fun importSubscriptionLink(url: String) {
        if (connectionLocked("mengimpor konfig")) return
        if (_uiState.value.importRunning ||
            _uiState.value.pendingLockedName != null ||
            _uiState.value.pendingDuplicateName != null
        ) {
            _uiState.update {
                it.copy(
                    lastImportOk = false,
                    lastMessageShowConnect = false,
                    lastMessage = "Selesaikan dulu impor yang " +
                        "sedang berjalan/menunggu — link " +
                        "langganan ini belum diimpor."
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    importRunning = true,
                    lastImportOk = null,
                    lastMessageShowConnect = false,
                    lastMessage = "Mengunduh isi link langganan…"
                )
            }
            val fetched = withContext(Dispatchers.IO) {
                SubscriptionLink.fetch(url)
            }
            _uiState.update { it.copy(importRunning = false) }
            when (fetched) {
                is SubscriptionLink.Result.Ok ->
                    importBytes("link-langganan.txt", fetched.bytes)
                is SubscriptionLink.Result.Fail ->
                    _uiState.update {
                        it.copy(
                            lastImportOk = false,
                            lastMessageShowConnect = false,
                            lastMessage = "Gagal impor link " +
                                "langganan: " + fetched.reason +
                                ". Daftar tidak berubah."
                        )
                    }
            }
        }
    }

    private var pendingLockedBytes: ByteArray? = null

    /** Versi format file terkunci yang menunggu (1/2). */
    private var pendingLockedVersion: Int? = null

    /**
     * Token pending terkunci: naik tiap pending baru/batal,
     * supaya unlock background yang selesai sesudah user
     * membatalkan tidak tetap mengimpor diam-diam.
     */
    private var pendingLockedToken: Int = 0

    /**
     * Buka file terkunci dengan kata sandi dari dialog.
     * PBKDF2 (600 ribu iterasi v2) + parse sesudahnya jalan
     * di Dispatchers.IO (antrean 5), bukan thread UI yang
     * dulu membekukan layar selama unlock.
     */
    fun unlockPendingImport(password: String) {
        if (_uiState.value.importRunning) return
        val bytes = pendingLockedBytes ?: return
        val name = _uiState.value.pendingLockedName ?: "config.lwk"
        val version = pendingLockedVersion
        val token = pendingLockedToken
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    importRunning = true,
                    lastImportOk = null,
                    lastMessageShowConnect = false,
                    lastMessage = "Membuka konfig terkunci…"
                )
            }
            try {
                var serverFail: String? = null
                val unlocked = withContext(Dispatchers.IO) {
                    if (version == 3) {
                        val info = LockedExport.serverInfo(bytes)
                        if (info == null) {
                            serverFail = "info server kunci di file rusak"
                            null
                        } else {
                            when (val fetched = ServerKeyClient
                                .fetchKey(info.second, info.first)) {
                                is ServerKeyClient.Result.Ok ->
                                    LockedExport.unlockV3(
                                        bytes, password, fetched.key
                                    )
                                is ServerKeyClient.Result.Fail -> {
                                    serverFail = fetched.reason
                                    null
                                }
                            }
                        }
                    } else {
                        LockedExport.unlock(bytes, password)
                    }
                }
                if (token != pendingLockedToken) {
                    // Dibatalkan saat unlock berjalan.
                    return@launch
                }
                if (unlocked == null) {
                    _uiState.update {
                        it.copy(
                            lastImportOk = false,
                            lastMessageShowConnect = false,
                            lastMessage = (if (serverFail != null) {
                                "Konfig terkunci server tidak bisa " +
                                    "dibuka: " + serverFail +
                                    " — konfig tidak diimpor."
                            } else {
                                "Kata sandi salah atau file " +
                                    "\"$name\" rusak — konfig tidak diimpor."
                            }) +
                                if (version == 1) {
                                    "\n" + LEGACY_V1_WARNING
                                } else {
                                    ""
                                }
                        )
                    }
                    return@launch
                }
                pendingLockedBytes = null
                pendingLockedVersion = null
                pendingLockedToken++
                _uiState.update { it.copy(pendingLockedName = null) }
                runImport(
                    name, unlocked,
                    if (version == 1) LEGACY_V1_WARNING else null
                )
            } finally {
                _uiState.update { it.copy(importRunning = false) }
            }
        }
    }

    fun cancelPendingImport() {
        val name = _uiState.value.pendingLockedName
        pendingLockedBytes = null
        pendingLockedVersion = null
        pendingLockedToken++
        _uiState.update {
            it.copy(
                pendingLockedName = null,
                lastImportOk = null,
                lastMessageShowConnect = false,
                lastMessage = if (name != null) {
                    "Impor file terkunci \"$name\" " +
                        "dibatalkan — daftar tidak berubah."
                } else {
                    "Impor file terkunci dibatalkan."
                }
            )
        }
    }

    /** Impor menunggu keputusan dedup (0.1.95). Isi
     * kredensial hanya di memori, tidak disimpan/log. */
    private data class PendingDuplicateImport(
        val config: LuwakConfig,
        val extraConfigs: List<LuwakConfig>,
        val failedCount: Int,
        val note: String,
        val existingId: String,
        /** Peta kunci dedup -> id entri lama, dihitung di IO. */
        val existingByKey: Map<String, String>
    )

    private var pendingDuplicate: PendingDuplicateImport? = null

    /**
     * Keputusan dialog dedup: true = tambah entri baru,
     * false = perbarui entri lama (pindah ke atas).
     * Keputusan yang sama berlaku untuk konfig tambahan
     * (extra) dari sumber yang sama (antrean 5): Tambah
     * Baru berarti extra yang duplikat entri lama juga
     * ditambah baru, bukan diam-diam menimpa; duplikat
     * persis di dalam impor yang sama tetap dilewati dan
     * dihitung di banner.
     */
    fun resolveDuplicateImport(addAsNew: Boolean) {
        val pending = pendingDuplicate ?: return
        pendingDuplicate = null
        _uiState.update {
            it.copy(
                pendingDuplicateName = null,
                pendingDuplicateExistingName = null
            )
        }
        finishImport(
            pending.config, pending.extraConfigs,
            pending.failedCount, pending.note,
            if (addAsNew) null else pending.existingId,
            updateExtraExisting = !addAsNew,
            existingByKey = pending.existingByKey
        )
    }

    fun cancelDuplicateImport() {
        val pending = pendingDuplicate ?: return
        pendingDuplicate = null
        _uiState.update {
            it.copy(
                pendingDuplicateName = null,
                pendingDuplicateExistingName = null,
                lastImportOk = null,
                lastMessageShowConnect = false,
                lastMessage = "Impor \"${pending.config.name}\" " +
                    "dibatalkan — daftar tidak berubah."
            )
        }
    }

    /**
     * Pintu masuk impor file/tempel: cap ukuran + guard
     * impor bersamaan, lalu parse di background. Parse
     * importer (JSON/Base64/multi-URI sampai 2 MiB) dan
     * hitung kunci dedup daftar TIDAK lagi di thread UI
     * (antrean 5).
     */
    private fun importBytes(fileName: String, bytes: ByteArray) {
        if (connectionLocked("mengimpor konfig")) return
        if (_uiState.value.pendingLockedName != null ||
            _uiState.value.pendingDuplicateName != null
        ) {
            _uiState.update {
                it.copy(
                    lastImportOk = false,
                    lastMessageShowConnect = false,
                    lastMessage = "Selesaikan dulu impor yang " +
                        "menunggu kata sandi/keputusan duplikat — " +
                        "konfig ini belum diimpor."
                )
            }
            return
        }
        if (_uiState.value.importRunning) {
            _uiState.update {
                it.copy(
                    lastImportOk = false,
                    lastMessageShowConnect = false,
                    lastMessage = "Impor sebelumnya masih berjalan — " +
                        "tunggu selesai dulu, konfig ini belum diimpor."
                )
            }
            return
        }
        // File cadangan yang diketuk/diimpor biasa masuk
        // jalur pulihkan yang sama (0.2.24), bukan parser
        // konfig tunggal. Batas ukurannya batas cadangan.
        if (bytes.size <= ConfigBackup.MAX_BACKUP_BYTES &&
            ConfigBackup.isBackup(bytes)
        ) {
            restoreBackupBytes(fileName, bytes)
            return
        }
        if (bytes.size > ConfigDetector.MAX_IMPORT_BYTES) {
            _uiState.update {
                it.copy(
                    lastImportOk = false,
                    lastMessageShowConnect = false,
                    lastMessage = "Konfig terlalu besar " +
                        "(maksimum 2 MB) — impor ditolak sebelum " +
                        "dibaca. Kecilkan file/teks-nya atau impor " +
                        "per bagian."
                )
            }
            return
        }
        viewModelScope.launch {
            runImport(fileName, bytes, null)
        }
    }

    /**
     * Jalankan satu impor sampai selesai/pending. Dipanggil
     * dari importBytes (launch baru) dan unlockPendingImport
     * (sesudah unlock background, dalam launch yang sama).
     * [legacyWarning] = peringatan format terkunci v1 yang
     * wajib ikut tampil di banner hasil, bukan hilang
     * tertimpa pesan berhasil.
     */
    private suspend fun runImport(
        fileName: String,
        bytes: ByteArray,
        legacyWarning: String?
    ) {
        _uiState.update {
            it.copy(
                importRunning = true,
                lastImportOk = null,
                lastMessageShowConnect = false,
                // Temuan 11: sebut sumbernya, bukan
                // generik "konfig".
                lastMessage = "Mengimpor " +
                    importSourceLabel(fileName) + "…"
            )
        }
        try {
            val lockedVersion = withContext(Dispatchers.IO) {
                LockedExport.version(bytes)
            }
            if (lockedVersion != null) {
                pendingLockedBytes = bytes
                pendingLockedVersion = lockedVersion
                pendingLockedToken++
                _uiState.update {
                    it.copy(
                        pendingLockedName = fileName,
                        lastImportOk = null,
                        lastMessageShowConnect = false,
                        lastMessage = "File \"$fileName\" " +
                            "terkunci — masukkan kata sandi " +
                            "untuk membuka." +
                            if (lockedVersion == 1) {
                                "\n" + LEGACY_V1_WARNING
                            } else {
                                ""
                            }
                    )
                }
                return
            }
            val serversSnapshot = _uiState.value.servers
            // Parse + cari duplikat konfig utama di IO:
            // kunci dedup meng-hash raw JSON/profil, daftar
            // besar tidak boleh membekukan UI.
            val parsed = withContext(Dispatchers.IO) {
                val result = ConfigDetector.import(fileName, bytes)
                val existingByKey = HashMap<String, String>()
                for (server in serversSnapshot) {
                    val key = ServerListStore.dedupKey(server.config)
                    if (key != null && key !in existingByKey) {
                        existingByKey[key] = server.id
                    }
                }
                val existing = (result as? ImportResult.Success)
                    ?.let { success ->
                        ServerListStore.dedupKey(success.config)
                            ?.let { key ->
                                serversSnapshot.firstOrNull {
                                    it.id == existingByKey[key]
                                }
                            }
                    }
                Triple(result, existing, existingByKey)
            }
            val (result, existingSnapshot, existingByKey) = parsed
            when (result) {
                is ImportResult.Success -> {
                    // Point 10: sisa hari relatif dijangkar
                    // jadi tanggal absolut sekali saat impor.
                    val importNow = System.currentTimeMillis()
                    val config = RelativeExpiry.anchor(
                        result.config, importNow
                    )
                    val extraConfigs = result.extraConfigs.map {
                        RelativeExpiry.anchor(it, importNow)
                    }
                    val note = listOf(
                        result.note, legacyWarning ?: ""
                    ).filter { it.isNotBlank() }
                        .joinToString("\n")
                    // Dedup (0.1.95, permintaan conk): akun/
                    // server sama dengan entri lama TIDAK lagi
                    // diam-diam menimpa — tanya dulu lewat
                    // dialog: perbarui lama atau tambah baru.
                    // Nama/promo/kedaluwarsa tidak ikut kunci,
                    // jadi file beda promo pun kena dialog ini
                    // dan tidak hilang diam-diam. Entri lama
                    // dicek ulang masih ada (daftar bisa
                    // berubah selama parse background).
                    val existing = existingSnapshot?.takeIf { snap ->
                        _uiState.value.servers.any {
                            it.id == snap.id
                        }
                    }
                    if (existing != null) {
                        pendingDuplicate = PendingDuplicateImport(
                            config, extraConfigs,
                            result.failedCount, note,
                            existing.id, existingByKey
                        )
                        _uiState.update {
                            it.copy(
                                pendingDuplicateName = config.name,
                                pendingDuplicateExistingName =
                                    existing.config.name,
                                lastImportOk = null,
                                lastMessageShowConnect = false,
                                lastMessage = "Konfig \"${config.name}\" " +
                                    "sama akun/server-nya dengan " +
                                    "\"${existing.config.name}\" yang " +
                                    "sudah ada — pilih perbarui lama " +
                                    "atau tambah sebagai konfig baru." +
                                    if (legacyWarning != null) {
                                        "\n" + legacyWarning
                                    } else {
                                        ""
                                    }
                            )
                        }
                    } else {
                        finishImport(
                            config, extraConfigs,
                            result.failedCount, note, null,
                            updateExtraExisting = true,
                            existingByKey = existingByKey
                        )
                    }
                }
                is ImportResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            lastImportOk = false,
                            lastMessageShowConnect = false,
                            lastMessage = "Gagal impor ${result.fileName}. " +
                                shortFailureReason(result.reason)
                        )
                    }
                }
            }
        } finally {
            _uiState.update { it.copy(importRunning = false) }
        }
    }

    /**
     * Selesaikan impor sesudah keputusan dedup (0.1.95).
     * [existingId] non-null = perbarui entri lama DAN
     * perbarui addedAtMillis supaya pindah ke atas daftar;
     * null = entri baru. Banner eksplisit menyebut jumlah
     * daftar supaya tidak terasa file hilang.
     *
     * Konfig tambahan (extra, antrean 5): tidak lagi
     * diam-diam menimpa. [updateExtraExisting] mengikuti
     * keputusan dialog konfig utama (Perbarui Lama = extra
     * duplikat memperbarui entri lama; Tambah Baru = extra
     * duplikat ikut ditambah baru; tanpa dialog = extra
     * duplikat memperbarui). Duplikat persis di DALAM impor
     * yang sama (termasuk menyamai konfig utama) dilewati,
     * bukan menimpa entri yang baru masuk. Semua dihitung
     * dan disebut di banner: baru / memperbarui / dilewati.
     */
    private fun finishImport(
        config: LuwakConfig,
        extraConfigs: List<LuwakConfig>,
        failedCount: Int,
        note: String,
        existingId: String?,
        updateExtraExisting: Boolean,
        existingByKey: Map<String, String>
    ) {
        // CONNECT bisa mulai saat parse impor berjalan:
        // hasil impor tidak disimpan menimpa sesi aktif.
        if (connectionLocked("mengimpor konfig")) return
        val current = _uiState.value
        val now = System.currentTimeMillis()
        val mainUpdated = existingId != null &&
            current.servers.any { it.id == existingId }
        val (updated, activeId) = if (mainUpdated) {
            val replaced = current.servers.map {
                if (it.id == existingId) {
                    it.copy(
                        config = config,
                        addedAtMillis = now,
                        lastPingMs = null,
                        lastPingAtMillis = null
                    )
                } else {
                    it
                }
            }
            ServerListStore.sortServers(replaced) to existingId
        } else {
            val entry = StoredServer(
                id = ServerListStore.newId(),
                config = config,
                favorite = false,
                addedAtMillis = now
            )
            ServerListStore.sortServers(
                current.servers + entry
            ) to entry.id
        }
        // existingByKey (kunci -> id entri lama) dihitung di
        // IO saat parse; kunci yang sudah masuk dari impor
        // ini dicatat terpisah supaya duplikat dalam sumber
        // yang sama dilewati, bukan saling menimpa.
        val seenInImport = HashSet<String>()
        ServerListStore.dedupKey(config)?.let { seenInImport.add(it) }
        var allServers = updated
        var extraAdded = 0
        var extraUpdated = 0
        var extraSkipped = 0
        for (extra in extraConfigs) {
            val extraKey = ServerListStore.dedupKey(extra)
            when {
                extraKey != null && extraKey in seenInImport -> {
                    extraSkipped++
                }
                extraKey != null && updateExtraExisting &&
                    existingByKey[extraKey]?.let { targetId ->
                        allServers.any { it.id == targetId }
                    } == true -> {
                    val targetId = existingByKey.getValue(extraKey)
                    allServers = allServers.map {
                        if (it.id == targetId) {
                            it.copy(
                                config = extra,
                                addedAtMillis = now,
                                lastPingMs = null,
                                lastPingAtMillis = null
                            )
                        } else {
                            it
                        }
                    }
                    extraUpdated++
                    seenInImport.add(extraKey)
                }
                else -> {
                    allServers = allServers + StoredServer(
                        id = ServerListStore.newId(),
                        config = extra,
                        favorite = false,
                        addedAtMillis = now
                    )
                    extraAdded++
                    if (extraKey != null) {
                        seenInImport.add(extraKey)
                    }
                }
            }
        }
        val finalServers = ServerListStore.sortServers(allServers)
        if (!ServerListStore.save(finalServers, activeId)) {
            saveRejected()
            return
        }
        val totalImported = 1 + extraAdded + extraUpdated
        val verb = if (mainUpdated && extraAdded == 0) {
            "diperbarui — jumlah daftar tetap " +
                "${finalServers.size}, tidak ditambah baru"
        } else if (mainUpdated) {
            "diperbarui (daftar sekarang ${finalServers.size})"
        } else {
            "ditambahkan sebagai konfig baru dan jadi " +
                "aktif (daftar sekarang ${finalServers.size})"
        }
        val headline = if (totalImported > 1 || failedCount > 0 ||
            extraSkipped > 0
        ) {
            "Berhasil: $totalImported konfig diimpor" +
                if (failedCount > 0) {
                    ", $failedCount gagal dibaca"
                } else {
                    ""
                } +
                " — yang aktif \"${config.name}\" " +
                "(${config.mode.label}) $verb."
        } else {
            "Berhasil: \"${config.name}\" " +
                "(${config.mode.label}) $verb."
        }
        val extraLine = if (extraConfigs.isEmpty()) {
            ""
        } else {
            val parts = listOfNotNull(
                if (extraAdded > 0) {
                    "$extraAdded ditambahkan baru"
                } else {
                    null
                },
                if (extraUpdated > 0) {
                    "$extraUpdated memperbarui entri lama"
                } else {
                    null
                },
                if (extraSkipped > 0) {
                    "$extraSkipped duplikat dalam impor yang " +
                        "sama dilewati"
                } else {
                    null
                }
            )
            "\nKonfig tambahan dari sumber yang sama: " +
                parts.joinToString(", ") + "."
        }
        _uiState.update {
            it.copy(
                servers = finalServers,
                activeConfigId = activeId,
                activeConfig = config,
                lastImportOk = true,
                lastMessageShowConnect = true,
                lastMessage = headline + extraLine +
                    if (note.isNotBlank()) "\n$note" else ""
            )
        }
    }

    // ---- Cadangkan / pulihkan semua konfig (0.2.24) ----

    private var pendingBackupBytes: ByteArray? = null
    private var pendingRestore: ConfigBackup.BackupData? = null

    /**
     * Siapkan isi file cadangan di background (PBKDF2
     * 600 ribu iterasi tidak boleh di thread UI), lalu
     * [onReady] dipanggil dengan (nama file usulan, isi)
     * untuk dialog simpan sistem. Gagal = banner jujur,
     * onReady tidak dipanggil.
     */
    fun prepareBackup(
        password: String?,
        onReady: (String, String) -> Unit
    ) {
        val current = _uiState.value
        if (current.servers.isEmpty()) {
            _uiState.update {
                it.copy(
                    lastImportOk = false,
                    lastMessageShowConnect = false,
                    lastMessage = "Belum ada konfig untuk " +
                        "dicadangkan — impor atau buat konfig dulu."
                )
            }
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    ConfigBackup.create(
                        current.servers,
                        current.activeConfigId,
                        // Aturan spasi tepi sama dengan
                        // ekspor terkunci: dipotong (trim).
                        // ConfigBackup.create juga memotong
                        // sebagai pengaman kedua.
                        password?.trim()?.takeIf { it.isNotEmpty() }
                    )
                }
            }
            result.onSuccess { content ->
                val stamp = java.text.SimpleDateFormat(
                    "yyyyMMdd-HHmmss", java.util.Locale.US
                ).format(java.util.Date())
                val backupName =
                    "luwaklieuk-cadangan-$stamp.lwk"
                _uiState.update {
                    it.copy(
                        lastImportOk = null,
                        lastMessageShowConnect = false,
                        lastMessage = "Cadangan " +
                            "\"$backupName\" disiapkan — " +
                            "pilih lokasi simpan untuk " +
                            "menyelesaikan. Belum tersimpan " +
                            "sebelum dialog simpan selesai."
                    )
                }
                onReady(backupName, content)
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        lastImportOk = false,
                        lastMessageShowConnect = false,
                        lastMessage = "Cadangan gagal dibuat: " +
                            (error.message ?: "sebab tidak dikenal")
                    )
                }
            }
        }
    }

    /**
     * Hasil dialog simpan cadangan dari MainActivity
     * (batch 5, temuan 12): dulu hasil simpan cadangan
     * dilaporkan sebagai "Konfig diekspor" dan batal
     * simpan diam saja, banner "disyiapkan" basi
     * tertinggal. Sekarang banner menyebut cadangan +
     * nama file-nya, termasuk saat dibatalkan/gagal.
     */
    fun reportBackupResult(
        written: Boolean,
        fileName: String,
        cancelled: Boolean = false
    ) {
        _uiState.update {
            it.copy(
                lastImportOk = if (cancelled) null else written,
                lastMessageShowConnect = false,
                lastMessage = when {
                    cancelled ->
                        "Simpan cadangan \"$fileName\" " +
                            "dibatalkan — belum ada file " +
                            "cadangan yang tertulis."
                    written ->
                        "Cadangan tersimpan: \"$fileName\" " +
                            "(${it.servers.size} konfig)."
                    else ->
                        "Simpan cadangan \"$fileName\" " +
                            "gagal — file tidak tertulis. " +
                            "Coba lokasi simpan lain."
                }
            )
        }
    }

    /** Pintu masuk Pulihkan dari file picker. */
    fun restoreBackupFile(fileName: String, bytes: ByteArray) {
        if (_uiState.value.importRunning ||
            _uiState.value.pendingLockedName != null ||
            _uiState.value.pendingDuplicateName != null ||
            _uiState.value.pendingBackupLockedName != null ||
            _uiState.value.pendingRestoreCount != null
        ) {
            _uiState.update {
                it.copy(
                    lastImportOk = false,
                    lastMessageShowConnect = false,
                    lastMessage = "Selesaikan dulu proses yang " +
                        "sedang menunggu — cadangan ini belum " +
                        "dipulihkan."
                )
            }
            return
        }
        if (bytes.size > ConfigBackup.MAX_BACKUP_BYTES) {
            _uiState.update {
                it.copy(
                    lastImportOk = false,
                    lastMessageShowConnect = false,
                    lastMessage = "File cadangan terlalu besar " +
                        "(maksimum 10 MB) — pulihkan ditolak " +
                        "sebelum dibaca."
                )
            }
            return
        }
        restoreBackupBytes(fileName, bytes)
    }

    private fun restoreBackupBytes(
        fileName: String,
        bytes: ByteArray
    ) {
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.IO) {
                ConfigBackup.parse(bytes)
            }
            when (parsed) {
                is ConfigBackup.ParseResult.Locked -> {
                    pendingBackupBytes = bytes
                    _uiState.update {
                        it.copy(
                            pendingBackupLockedName = fileName,
                            lastImportOk = null,
                            lastMessageShowConnect = false,
                            lastMessage = "Cadangan " +
                                "\"$fileName\" terkunci — " +
                                "masukkan kata sandi cadangan."
                        )
                    }
                }
                is ConfigBackup.ParseResult.Plain ->
                    offerRestore(parsed.data, fileName)
                is ConfigBackup.ParseResult.Invalid ->
                    _uiState.update {
                        it.copy(
                            lastImportOk = false,
                            lastMessageShowConnect = false,
                            lastMessage = parsed.reason
                        )
                    }
            }
        }
    }

    /** Buka cadangan terkunci dengan kata sandi dialog. */
    fun unlockPendingBackup(password: String) {
        val bytes = pendingBackupBytes ?: return
        val fileName = _uiState.value.pendingBackupLockedName
            ?: "cadangan.lwk"
        if (_uiState.value.importRunning) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    importRunning = true,
                    lastImportOk = null,
                    lastMessageShowConnect = false,
                    lastMessage = "Membuka cadangan " +
                        "\"$fileName\"…"
                )
            }
            try {
                val data = withContext(Dispatchers.IO) {
                    ConfigBackup.unlock(bytes, password)
                }
                if (data == null) {
                    _uiState.update {
                        it.copy(
                            lastImportOk = false,
                            lastMessageShowConnect = false,
                            lastMessage = "Kata sandi salah atau " +
                                "cadangan \"$fileName\" rusak — " +
                                "daftar tidak berubah."
                        )
                    }
                    return@launch
                }
                pendingBackupBytes = null
                _uiState.update {
                    it.copy(pendingBackupLockedName = null)
                }
                offerRestore(data, fileName)
            } finally {
                _uiState.update { it.copy(importRunning = false) }
            }
        }
    }

    fun cancelPendingBackup() {
        val fileName = _uiState.value.pendingBackupLockedName
        pendingBackupBytes = null
        _uiState.update {
            it.copy(
                pendingBackupLockedName = null,
                lastImportOk = null,
                lastMessageShowConnect = false,
                lastMessage = "Pulihkan cadangan" +
                    (fileName?.let { name -> " \"$name\"" }
                        ?: "") +
                    " dibatalkan — daftar tidak berubah."
            )
        }
    }

    private fun offerRestore(
        data: ConfigBackup.BackupData,
        fileName: String
    ) {
        pendingRestore = data
        _uiState.update {
            it.copy(
                pendingRestoreCount = data.servers.size,
                pendingRestoreName = fileName,
                lastImportOk = null,
                lastMessageShowConnect = false,
                lastMessage = "Cadangan \"$fileName\" " +
                    "berisi ${data.servers.size} konfig — " +
                    "pilih Gabung atau Timpa Semua."
            )
        }
    }

    /**
     * Keputusan dialog pulihkan: [replace] true = daftar
     * sekarang diganti isi cadangan; false = gabung
     * (duplikat dilewati, aktif sekarang dipertahankan).
     */
    fun resolveRestore(replace: Boolean) {
        if (connectionLocked("memulihkan cadangan")) return
        val data = pendingRestore ?: return
        pendingRestore = null
        val restoreName = _uiState.value.pendingRestoreName
        val current = _uiState.value
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                if (replace) {
                    ConfigBackup.replace(data)
                } else {
                    ConfigBackup.merge(
                        current.servers,
                        current.activeConfigId,
                        data
                    )
                }
            }
            if (!ServerListStore.save(
                    result.servers, result.activeId
                )
            ) {
                saveRejected()
                return@launch
            }
            val active = result.servers
                .firstOrNull { it.id == result.activeId }
            _uiState.update {
                it.copy(
                    servers = result.servers,
                    activeConfigId = result.activeId,
                    activeConfig = active?.config,
                    pendingRestoreCount = null,
                    pendingRestoreName = null,
                    fastestServerId = null,
                    lastImportOk = true,
                    lastMessageShowConnect = active != null,
                    lastMessage = if (replace) {
                        "Cadangan" +
                            (restoreName?.let { name ->
                                " \"$name\""
                            } ?: "") +
                            " dipulihkan: daftar diganti " +
                            "${result.servers.size} konfig" +
                            (active?.let { a ->
                                ", aktif \"${a.config.name}\""
                            } ?: "") + "."
                    } else {
                        "Cadangan" +
                            (restoreName?.let { name ->
                                " \"$name\""
                            } ?: "") +
                            " digabung: ${result.added} " +
                            "konfig ditambahkan, " +
                            "${result.skippedDuplicates} duplikat " +
                            "dilewati — daftar sekarang " +
                            "${result.servers.size} konfig."
                    }
                )
            }
        }
    }

    fun cancelRestore() {
        val restoreName = _uiState.value.pendingRestoreName
        pendingRestore = null
        _uiState.update {
            it.copy(
                pendingRestoreCount = null,
                pendingRestoreName = null,
                lastImportOk = null,
                lastMessageShowConnect = false,
                lastMessage = "Pulihkan cadangan" +
                    (restoreName?.let { name -> " \"$name\"" }
                        ?: "") +
                    " dibatalkan — daftar tidak berubah."
            )
        }
    }

    /**
     * Simpan config hasil editor manual sebagai entri BARU.
     *
     * Sengaja TANPA dedup host+port+mode seperti impor file:
     * user yang membuat manual bisa saja punya dua akun
     * berbeda di server yang sama (username beda) — menggabung
     * diam-diam akan menghapus salah satunya. Impor file
     * berikutnya tetap memakai aturan dedup ServerListStore.
     *
     * Toggle editor dihormati penuh (0.1.30): [makeActive]
     * false = entri baru TIDAK jadi aktif, termasuk saat
     * belum ada config aktif sama sekali (keadaan tanpa
     * config aktif sah; Home/CONNECT menanganinya dengan
     * pesan jelas). Dulu toggle OFF diam-diam dipaksa aktif.
     */
    fun addManualConfig(config: LuwakConfig, makeActive: Boolean): Boolean {
        if (makeActive &&
            connectionLocked("menjadikan konfig baru aktif")
        ) {
            return false
        }
        val current = _uiState.value
        val entry = StoredServer(
            id = ServerListStore.newId(),
            config = config,
            favorite = false,
            addedAtMillis = System.currentTimeMillis()
        )
        val updated = ServerListStore.sortServers(current.servers + entry)
        val becameActive = makeActive
        val activeId = if (becameActive) entry.id else current.activeConfigId
        if (!ServerListStore.save(updated, activeId)) {
            saveRejected()
            return false
        }
        _uiState.update {
            it.copy(
                servers = updated,
                activeConfigId = activeId,
                activeConfig = if (becameActive) config else it.activeConfig,
                lastImportOk = true,
                lastMessageShowConnect = becameActive,
                lastMessage = "Konfig manual \"${config.name}\" " +
                    "(${config.mode.label}) ditambahkan ke daftar server" +
                    if (becameActive) " dan jadi aktif" else ""
            )
        }
        return true
    }

    /**
     * Perbarui entri yang sama dari editor manual: id, status
     * favorit, dan waktu ditambah dipertahankan; hasil Auto
     * Ping lama dibuang karena isi config berubah. Mengembalikan
     * false kalau entri sudah tidak ada (mis. dihapus saat
     * form terbuka) — form menampilkan error, tidak pura-pura
     * tersimpan.
     */
    fun updateConfig(id: String, config: LuwakConfig, makeActive: Boolean): Boolean {
        if ((makeActive ||
                _uiState.value.activeConfigId == id) &&
            connectionLocked("mengedit konfig aktif")
        ) {
            return false
        }
        val current = _uiState.value
        if (current.servers.none { it.id == id }) {
            _uiState.update {
                it.copy(
                    lastImportOk = false,
                    lastMessageShowConnect = false,
                    lastMessage = "Gagal menyimpan: konfig sudah tidak ada di daftar"
                )
            }
            return false
        }
        val updated = ServerListStore.sortServers(
            current.servers.map { entry ->
                if (entry.id == id) {
                    entry.copy(
                        config = config,
                        lastPingMs = null,
                        lastPingAtMillis = null
                    )
                } else {
                    entry
                }
            }
        )
        // Toggle dihormati penuh (0.1.30): makeActive false
        // pada entri yang sedang aktif = tidak ada config
        // aktif sesudah simpan; pada entri lain = config
        // aktif lama tidak berubah.
        val wasActive = current.activeConfigId == id
        val activeId = when {
            makeActive -> id
            wasActive -> null
            else -> current.activeConfigId
        }
        if (!ServerListStore.save(updated, activeId)) {
            saveRejected()
            return false
        }
        _uiState.update {
            it.copy(
                servers = updated,
                activeConfigId = activeId,
                activeConfig = when {
                    activeId == id -> config
                    wasActive && !makeActive -> null
                    else -> it.activeConfig
                },
                fastestServerId = if (it.fastestServerId == id) {
                    null
                } else {
                    it.fastestServerId
                },
                lastImportOk = true,
                lastMessageShowConnect = activeId == id,
                lastMessage = "Konfig \"${config.name}\" (${config.mode.label}) diperbarui" +
                    when {
                        activeId == id -> " dan jadi aktif"
                        wasActive && !makeActive ->
                            " dan berhenti jadi aktif — pilih konfig " +
                                "aktif di Daftar Server"
                        else -> ""
                    }
            )
        }
        return true
    }

    /** Jadikan satu entri sebagai config aktif. */
    fun selectConfig(id: String) {
        if (id != _uiState.value.activeConfigId &&
            connectionLocked("mengganti konfig aktif")
        ) {
            return
        }
        val current = _uiState.value
        val entry = current.servers.firstOrNull { it.id == id } ?: return
        if (!ServerListStore.save(current.servers, id)) {
            saveRejected()
            return
        }
        _uiState.update {
            it.copy(
                activeConfigId = id,
                activeConfig = entry.config,
                lastImportOk = true,
                lastMessageShowConnect = true,
                lastMessage = "Konfig aktif: ${entry.config.name} (${entry.config.mode.label})"
            )
        }
    }

    /** Balik status favorit satu entri, lalu urutkan ulang. */
    fun toggleFavorite(id: String) {
        val current = _uiState.value
        val updated = ServerListStore.sortServers(
            current.servers.map { if (it.id == id) it.copy(favorite = !it.favorite) else it }
        )
        if (!ServerListStore.save(
                updated, current.activeConfigId
            )
        ) {
            saveRejected()
            return
        }
        _uiState.update {
            it.copy(
                servers = updated,
                lastMessage = "",
                lastImportOk = null,
                lastMessageShowConnect = false
            )
        }
    }

    /** Hapus satu entri. Kalau yang dihapus adalah config aktif,
     * aktif pindah ke entri PERTAMA dalam urutan terurut
     * (favorit dulu, lalu terbaru); kalau daftar jadi kosong,
     * aktif = null. */
    fun deleteConfig(id: String) {
        if (id == _uiState.value.activeConfigId &&
            connectionLocked("menghapus konfig aktif")
        ) {
            return
        }
        val current = _uiState.value
        val entry = current.servers.firstOrNull { it.id == id } ?: return
        val remaining = ServerListStore.sortServers(current.servers.filterNot { it.id == id })
        val newActiveId = if (current.activeConfigId == id) {
            remaining.firstOrNull()?.id
        } else {
            current.activeConfigId
        }
        val newActive = remaining.firstOrNull { it.id == newActiveId }?.config
        if (!ServerListStore.save(remaining, newActiveId)) {
            saveRejected()
            return
        }
        _uiState.update {
            it.copy(
                servers = remaining,
                activeConfigId = newActiveId,
                activeConfig = newActive,
                fastestServerId = if (it.fastestServerId == id) null else it.fastestServerId,
                lastImportOk = null,
                // Konfig aktif yang terpromosi ditawari
                // jalan ke Home, sama seperti memilih
                // konfig aktif manual.
                lastMessageShowConnect =
                    current.activeConfigId == id &&
                        newActive != null,
                // Sebaiknya batch 5: promosi entri
                // pertama sesudah hapus aktif dikabarkan
                // eksplisit (nama + sebabnya), termasuk
                // peringatan bila yang terpromosi sudah
                // kedaluwarsa — dulu pindah diam-diam.
                lastMessage = "Konfig \"${entry.config.name}\" " +
                    "dihapus" +
                    if (current.activeConfigId == id &&
                        newActive != null
                    ) {
                        " — karena yang dihapus konfig " +
                            "aktif, konfig aktif sekarang " +
                            "\"${newActive.name}\" (entri " +
                            "pertama daftar)" +
                            if (newActive.isExpired) {
                                ". ⚠ Konfig itu sudah " +
                                    "kedaluwarsa dan tidak " +
                                    "bisa CONNECT"
                            } else {
                                ""
                            }
                    } else if (current.activeConfigId == id) {
                        " — belum ada konfig aktif, pilih " +
                            "di Daftar Server"
                    } else {
                        ""
                    }
            )
        }
    }

    /** Tutup banner pesan terakhir. */
    fun clearMessage() {
        _uiState.update { it.copy(lastMessage = "", lastImportOk = null, lastMessageShowConnect = false) }
    }

    /**
     * Auto Ping: ping host SEMUA server di daftar secara
     * paralel terbatas (maks 5 bersamaan), simpan hasilnya
     * per entri (lastPingMs + waktu cek, persisten), tandai
     * yang tercepat. TIDAK otomatis mengganti config aktif —
     * UI menawarkan tombol "Pakai yang tercepat".
     *
     * JUJUR: ini ping ICMP ke host server, bukan kecepatan
     * tunnel. Host kosong (config manual belum diisi) dilewati
     * — tidak diganti ping ke 1.1.1.1.
     */
    fun autoPing() {
        val current = _uiState.value
        if (current.autoPingRunning) return
        if (current.servers.isEmpty()) {
            _uiState.update {
                it.copy(
                    lastImportOk = false,
                    lastMessageShowConnect = false,
                    lastMessage = "Ping Semua Server: belum ada server di daftar"
                )
            }
            return
        }
        val targets = current.servers
        _uiState.update {
            it.copy(
                autoPingRunning = true,
                autoPingDone = 0,
                autoPingTotal = targets.size,
                fastestServerId = null,
                lastImportOk = null,
                lastMessageShowConnect = false,
                lastMessage = "Ping Semua Server: mengecek ${targets.size} server (ping host)..."
            )
        }
        autoPingJob = viewModelScope.launch {
            try {
                val semaphore = Semaphore(5)
                // Point 12: hasil diikat ke host saat ping
                // dimulai (snapshot), bukan id saja.
                val results: Map<String, Pair<String, Int?>> =
                    withContext(Dispatchers.IO) {
                        targets.map { server ->
                            async {
                                semaphore.withPermit {
                                    val host = server.config.serverHost
                                    val ms = if (host.isBlank()) {
                                        null
                                    } else {
                                        Ping.pingHost(host).first
                                    }
                                    _uiState.update {
                                        it.copy(
                                            autoPingDone =
                                                (it.autoPingDone + 1)
                                                    .coerceAtMost(
                                                        it.autoPingTotal
                                                    )
                                        )
                                    }
                                    server.id to (host to ms)
                                }
                            }
                        }.awaitAll().toMap()
                    }
                val now = System.currentTimeMillis()
                // Baca state TERBARU: daftar bisa berubah
                // selama ping berjalan (impor/hapus/edit).
                // Entri baru tidak disentuh; baris yang
                // host-nya berubah hasil lamanya
                // dikosongkan, tidak menempel ke host baru.
                val latest = _uiState.value
                val updated = latest.servers.map { server ->
                    val result = results[server.id]
                    when {
                        result == null -> server
                        PingResultBinding.shouldApply(
                            result.first, server.config.serverHost
                        ) -> server.copy(
                            lastPingMs = result.second,
                            lastPingAtMillis = now
                        )
                        else -> server.copy(
                            lastPingMs = null,
                            lastPingAtMillis = null
                        )
                    }
                }
                val fastest = updated
                    .filter { it.lastPingMs != null }
                    .minByOrNull { it.lastPingMs ?: Int.MAX_VALUE }
                if (!ServerListStore.save(
                        updated, latest.activeConfigId
                    )
                ) {
                    _uiState.update {
                        it.copy(
                            autoPingRunning = false,
                            autoPingDone = 0,
                            autoPingTotal = 0
                        )
                    }
                    saveRejected()
                    return@launch
                }
                _uiState.update {
                    it.copy(
                        servers = updated,
                        autoPingRunning = false,
                        autoPingDone = 0,
                        autoPingTotal = 0,
                        fastestServerId = fastest?.id,
                        lastImportOk = fastest != null,
                        lastMessageShowConnect = false,
                        lastMessage = if (fastest != null) {
                            "Ping Semua Server selesai • tercepat: ${fastest.config.name} " +
                                "(${fastest.lastPingMs}ms) — ping host, bukan kecepatan tunnel"
                        } else {
                            "Ping Semua Server selesai • tidak ada server yang merespons ping host"
                        }
                    )
                }
            } catch (e: CancellationException) {
                // Batal oleh user: hasil sebagian TIDAK
                // disimpan, keadaan kembali bersih.
                _uiState.update {
                    it.copy(
                        autoPingRunning = false,
                        autoPingDone = 0,
                        autoPingTotal = 0,
                        lastImportOk = null,
                        lastMessageShowConnect = false,
                        lastMessage = "Ping Semua Server dibatalkan."
                    )
                }
                throw e
            }
        }
    }

    /** Batalkan Ping Semua yang sedang berjalan (point 12). */
    fun cancelAutoPing() {
        autoPingJob?.cancel()
        autoPingJob = null
    }

    private companion object {
        /**
         * Peringatan format terkunci lama v1 (antrean 5):
         * field Tampil v1 tidak terikat kata sandi, jadi
         * bisa diubah tanpa kata sandi sebelum file sampai
         * ke user. Ditampilkan saat file terdeteksi, saat
         * kata sandi salah, dan ikut banner hasil impor.
         */
        const val LEGACY_V1_WARNING =
            "⚠ Konfig terkunci format lama (v1): field yang " +
                "tampil (nama/mode/host/masa berlaku/promo) " +
                "tidak terikat kata sandi dan bisa diubah " +
                "tanpa kata sandi. Periksa masa berlaku dan " +
                "isi konfig sesudah impor; minta pembuatnya " +
                "ekspor ulang dengan format baru bila ragu."
    }
}

/**
 * Ringkas alasan gagal impor untuk banner halaman Config.
 * Config tersegel/terkunci adalah kasus tersering dan
 * pesannya dari importer panjang — di UI cukup inti +
 * jalan keluarnya. Alasan lain sudah spesifik, diteruskan
 * apa adanya. Logika importer tidak diubah.
 */
/**
 * Label sumber impor untuk banner/dialog (temuan 11):
 * nama file apa adanya, kecuali nama sintetis jalur
 * tempel/QR yang diterjemahkan jadi sumber aslinya —
 * user tidak pernah memilih file bernama itu.
 */
private fun importSourceLabel(fileName: String): String =
    when (fileName) {
        "tempel-teks.txt" -> "teks tempelan"
        "link-langganan.txt" -> "link langganan"
        "qr-konfig.lwk" -> "QR konfig"
        else -> "\"$fileName\""
    }

private fun shortFailureReason(reason: String): String =
    if ("terkunci" in reason || "tersegel" in reason) {
        "Konfig-nya tersegel/terkunci, isinya tidak bisa dibaca " +
            "di luar app asalnya. Pakai ekspor JSON/URI terbuka, " +
            "atau isi lewat Buat Konfig Manual."
    } else {
        reason
    }
