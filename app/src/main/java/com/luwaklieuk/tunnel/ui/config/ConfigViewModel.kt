package com.luwaklieuk.tunnel.ui.config

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luwaklieuk.tunnel.core.config.ConfigDetector
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.LockedExport
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.ServerListStore
import com.luwaklieuk.tunnel.core.config.StoredServer
import com.luwaklieuk.tunnel.core.net.Ping
import com.luwaklieuk.tunnel.core.notifications.NotificationStore
import kotlinx.coroutines.Dispatchers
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
    /** Hasil impor terakhir: true berhasil, false gagal, null netral. */
    val lastImportOk: Boolean? = null,
    /** True selama Auto Ping berjalan (tombol dinonaktifkan). */
    val autoPingRunning: Boolean = false,
    /**
     * Id server tercepat hasil Auto Ping terakhir; null kalau
     * belum ada hasil / tidak ada yang merespons. UI MENAWARKAN
     * menjadikannya aktif — tidak pindah diam-diam.
     */
    val fastestServerId: String? = null,
    /** File .lwk terkunci menunggu kata sandi (0.1.48). */
    val pendingLockedName: String? = null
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
    fun importPastedText(text: String) {
        if (text.isBlank()) {
            _uiState.update {
                it.copy(
                    lastImportOk = false,
                    lastMessage = "Tempel teks kosong — tempel link/akun/" +
                        "JSON config dulu."
                )
            }
            return
        }
        importBytes("tempel-teks.txt", text.encodeToByteArray())
    }

    private var pendingLockedBytes: ByteArray? = null

    /** Buka file terkunci dengan kata sandi dari dialog. */
    fun unlockPendingImport(password: String) {
        val bytes = pendingLockedBytes ?: return
        val name = _uiState.value.pendingLockedName ?: "config.lwk"
        val unlocked = LockedExport.unlock(bytes, password)
        if (unlocked == null) {
            _uiState.update {
                it.copy(
                    lastImportOk = false,
                    lastMessage = "Kata sandi salah atau file " +
                        "terkunci rusak — konfig tidak diimpor."
                )
            }
            return
        }
        pendingLockedBytes = null
        _uiState.update { it.copy(pendingLockedName = null) }
        importBytes(name, unlocked)
    }

    fun cancelPendingImport() {
        pendingLockedBytes = null
        _uiState.update {
            it.copy(
                pendingLockedName = null,
                lastImportOk = null,
                lastMessage = "Impor file terkunci dibatalkan."
            )
        }
    }

    private fun importBytes(fileName: String, bytes: ByteArray) {
        if (LockedExport.isLocked(bytes)) {
            pendingLockedBytes = bytes
            _uiState.update {
                it.copy(
                    pendingLockedName = fileName,
                    lastImportOk = null,
                    lastMessage = "File konfig terkunci — " +
                        "masukkan kata sandi untuk membuka."
                )
            }
            return
        }
        when (val result = ConfigDetector.import(fileName, bytes)) {
            is ImportResult.Success -> {
                val config = result.config
                val current = _uiState.value
                // Dedup: kunci host lowercase + port + mode (hanya
                // kalau host tidak kosong). Entri yang sama
                // MENGGANTIKAN isi config, id + favorit lama
                // dipertahankan, lalu jadi aktif.
                val key = ServerListStore.dedupKey(config)
                val existing = key?.let { k ->
                    current.servers.firstOrNull { ServerListStore.dedupKey(it.config) == k }
                }
                val now = System.currentTimeMillis()
                val (updated, activeId, verb) = if (existing != null) {
                    val replaced = current.servers.map {
                        // Config diganti -> hasil ping lama tidak
                        // berlaku lagi untuk isi yang baru.
                        if (it.id == existing.id) {
                            it.copy(config = config, lastPingMs = null, lastPingAtMillis = null)
                        } else it
                    }
                    Triple(ServerListStore.sortServers(replaced), existing.id, "diperbarui")
                } else {
                    val entry = StoredServer(
                        id = ServerListStore.newId(),
                        config = config,
                        favorite = false,
                        addedAtMillis = now
                    )
                    Triple(
                        ServerListStore.sortServers(current.servers + entry),
                        entry.id,
                        "ditambahkan ke daftar server dan jadi aktif"
                    )
                }
                // Config tambahan dari file yang sama (export
                // app lain array): simpan semua dengan
                // dedup yang sama; yang aktif tetap config
                // pertama.
                var allServers = updated
                for (extra in result.extraConfigs) {
                    val extraKey = ServerListStore.dedupKey(extra)
                    val extraExisting = extraKey?.let { k ->
                        allServers.firstOrNull {
                            ServerListStore.dedupKey(it.config) == k
                        }
                    }
                    allServers = if (extraExisting != null) {
                        allServers.map {
                            if (it.id == extraExisting.id) {
                                it.copy(
                                    config = extra,
                                    lastPingMs = null,
                                    lastPingAtMillis = null
                                )
                            } else it
                        }
                    } else {
                        allServers + StoredServer(
                            id = ServerListStore.newId(),
                            config = extra,
                            favorite = false,
                            addedAtMillis = now
                        )
                    }
                }
                val finalServers = ServerListStore.sortServers(allServers)
                ServerListStore.save(finalServers, activeId)
                // Banner menyebut jumlah berhasil/gagal apa
                // adanya untuk impor multi (multi-URI, array
                // JSON): total config yang masuk + entri yang
                // gagal dibaca di sumber yang sama.
                val totalImported = 1 + result.extraConfigs.size
                val headline = if (totalImported > 1 || result.failedCount > 0) {
                    "Berhasil: $totalImported config diimpor" +
                        if (result.failedCount > 0) {
                            ", ${result.failedCount} gagal dibaca"
                        } else {
                            ""
                        } +
                        " — yang aktif \"${config.name}\" " +
                        "(${config.mode.label}) $verb."
                } else {
                    "Berhasil: \"${config.name}\" (${config.mode.label}) $verb."
                }
                _uiState.update {
                    it.copy(
                        servers = finalServers,
                        activeConfigId = activeId,
                        activeConfig = config,
                        lastImportOk = true,
                        lastMessage = headline +
                            if (result.note.isNotBlank()) "\n${result.note}" else ""
                    )
                }
                NotificationStore.add(
                    "Config diimpor",
                    "${config.sourceFileName} (${config.sourceFormat.label}) • mode ${config.mode.label}"
                )
            }
            is ImportResult.Failure -> {
                _uiState.update {
                    it.copy(
                        lastImportOk = false,
                        lastMessage = "Gagal impor ${result.fileName}. " +
                            shortFailureReason(result.reason)
                    )
                }
                NotificationStore.add(
                    "Gagal impor config",
                    "${result.fileName}: ${result.reason}"
                )
            }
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
        ServerListStore.save(updated, activeId)
        _uiState.update {
            it.copy(
                servers = updated,
                activeConfigId = activeId,
                activeConfig = if (becameActive) config else it.activeConfig,
                lastImportOk = becameActive,
                lastMessage = "Konfig manual \"${config.name}\" " +
                    "(${config.mode.label}) ditambahkan ke daftar server" +
                    if (becameActive) " dan jadi aktif" else ""
            )
        }
        NotificationStore.add(
            "Konfig dibuat manual",
            "${config.name} • mode ${config.mode.label}"
        )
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
        val current = _uiState.value
        if (current.servers.none { it.id == id }) {
            _uiState.update {
                it.copy(lastMessage = "Gagal menyimpan: konfig sudah tidak ada di daftar")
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
        ServerListStore.save(updated, activeId)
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
                lastImportOk = activeId == id,
                lastMessage = "Konfig \"${config.name}\" (${config.mode.label}) diperbarui" +
                    when {
                        activeId == id -> " dan jadi aktif"
                        wasActive && !makeActive ->
                            " dan berhenti jadi aktif — pilih config " +
                                "aktif di Daftar Server"
                        else -> ""
                    }
            )
        }
        NotificationStore.add(
            "Konfig diperbarui",
            "${config.name} • mode ${config.mode.label}"
        )
        return true
    }

    /** Jadikan satu entri sebagai config aktif. */
    fun selectConfig(id: String) {
        val current = _uiState.value
        val entry = current.servers.firstOrNull { it.id == id } ?: return
        ServerListStore.save(current.servers, id)
        _uiState.update {
            it.copy(
                activeConfigId = id,
                activeConfig = entry.config,
                lastImportOk = true,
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
        ServerListStore.save(updated, current.activeConfigId)
        _uiState.update { it.copy(servers = updated) }
    }

    /** Hapus satu entri. Kalau yang dihapus adalah config aktif,
     * aktif pindah ke entri PERTAMA dalam urutan terurut
     * (favorit dulu, lalu terbaru); kalau daftar jadi kosong,
     * aktif = null. */
    fun deleteConfig(id: String) {
        val current = _uiState.value
        val entry = current.servers.firstOrNull { it.id == id } ?: return
        val remaining = ServerListStore.sortServers(current.servers.filterNot { it.id == id })
        val newActiveId = if (current.activeConfigId == id) {
            remaining.firstOrNull()?.id
        } else {
            current.activeConfigId
        }
        val newActive = remaining.firstOrNull { it.id == newActiveId }?.config
        ServerListStore.save(remaining, newActiveId)
        _uiState.update {
            it.copy(
                servers = remaining,
                activeConfigId = newActiveId,
                activeConfig = newActive,
                fastestServerId = if (it.fastestServerId == id) null else it.fastestServerId,
                lastImportOk = null,
                lastMessage = "Konfig ${entry.config.name} dihapus" +
                    if (current.activeConfigId == id && newActive != null)
                        " — konfig aktif sekarang: ${newActive.name}"
                    else if (current.activeConfigId == id)
                        " — belum ada konfig aktif"
                    else ""
            )
        }
    }

    /** Tutup banner pesan terakhir. */
    fun clearMessage() {
        _uiState.update { it.copy(lastMessage = "", lastImportOk = null) }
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
            _uiState.update { it.copy(lastMessage = "Ping Semua Server: belum ada server di daftar") }
            return
        }
        val targets = current.servers
        _uiState.update {
            it.copy(
                autoPingRunning = true,
                fastestServerId = null,
                lastMessage = "Ping Semua Server: mengecek ${targets.size} server (ping host)..."
            )
        }
        viewModelScope.launch {
            val semaphore = Semaphore(5)
            val results: Map<String, Int?> = withContext(Dispatchers.IO) {
                targets.map { server ->
                    async {
                        semaphore.withPermit {
                            val host = server.config.serverHost
                            if (host.isBlank()) {
                                server.id to null
                            } else {
                                server.id to Ping.pingHost(host).first
                            }
                        }
                    }
                }.awaitAll().toMap()
            }
            val now = System.currentTimeMillis()
            // Baca state TERBARU: daftar bisa berubah selama ping
            // berjalan (impor/hapus). Entri baru tidak disentuh.
            val latest = _uiState.value
            val updated = latest.servers.map { server ->
                if (results.containsKey(server.id)) {
                    server.copy(
                        lastPingMs = results[server.id],
                        lastPingAtMillis = now
                    )
                } else {
                    server
                }
            }
            val fastest = updated
                .filter { it.lastPingMs != null }
                .minByOrNull { it.lastPingMs ?: Int.MAX_VALUE }
            ServerListStore.save(updated, latest.activeConfigId)
            _uiState.update {
                it.copy(
                    servers = updated,
                    autoPingRunning = false,
                    fastestServerId = fastest?.id,
                    lastMessage = if (fastest != null) {
                        "Ping Semua Server selesai • tercepat: ${fastest.config.name} " +
                            "(${fastest.lastPingMs}ms) — ping host, bukan kecepatan tunnel"
                    } else {
                        "Ping Semua Server selesai • tidak ada server yang merespons ping host"
                    }
                )
            }
        }
    }

}

/**
 * Ringkas alasan gagal impor untuk banner halaman Config.
 * Config tersegel/terkunci adalah kasus tersering dan
 * pesannya dari importer panjang — di UI cukup inti +
 * jalan keluarnya. Alasan lain sudah spesifik, diteruskan
 * apa adanya. Logika importer tidak diubah.
 */
private fun shortFailureReason(reason: String): String =
    if ("terkunci" in reason || "tersegel" in reason) {
        "Config-nya tersegel/terkunci, isinya tidak bisa dibaca " +
            "di luar app asalnya. Pakai ekspor JSON/URI terbuka, " +
            "atau isi lewat Buat Konfig Manual."
    } else {
        reason
    }
