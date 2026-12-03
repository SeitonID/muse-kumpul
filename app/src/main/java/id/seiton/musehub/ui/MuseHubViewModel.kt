package id.seiton.musehub.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import id.seiton.musehub.BuildConfig
import id.seiton.musehub.data.HubRepository
import id.seiton.musehub.engine.AppUpdater
import id.seiton.musehub.engine.DiscussionOrchestrator
import id.seiton.musehub.engine.GatewayClient
import id.seiton.musehub.engine.SingleWebViewHost
import id.seiton.musehub.engine.UpdateInfo
import id.seiton.musehub.model.DiscussionChannel
import id.seiton.musehub.model.GatewaySettings
import id.seiton.musehub.model.MuseAccount
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class HubUiState(
    val accounts: List<MuseAccount> = emptyList(),
    val channels: List<DiscussionChannel> = emptyList(),
    val activeChannelId: String = "umum",
    val activeWebAccountId: String? = null,
    val selectedParticipantIds: Set<String> = emptySet(),
    val settings: GatewaySettings = GatewaySettings(),
    val discussionProgress: String = "",
    val statusBanner: String = "",
    val selectedTab: Int = 0, // 0=Akun, 1=Diskusi, 2=Muse WebView, 3=Gateway
    val updateInfo: UpdateInfo? = null,
    val updateDownloading: Boolean = false,
    val updateProgressPct: Int = 0,
)

class MuseHubViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val repository = HubRepository(File(application.filesDir, "hub-data"))
    private val gatewayClient = GatewayClient()
    private val updater = AppUpdater()

    val webViewHost = SingleWebViewHost(
        context = application.applicationContext,
        repository = repository,
        onLoginStateChanged = { accId, loggedIn ->
            repository.updateAccount(accId) { it.copy(loggedIn = loggedIn) }
            reloadState()
        },
    )

    private val orchestrator = DiscussionOrchestrator(repository, webViewHost)

    private val _uiState = MutableStateFlow(HubUiState())
    val uiState: StateFlow<HubUiState> = _uiState.asStateFlow()

    init {
        reloadState()
        checkForUpdate(silent = true)
    }

    fun reloadState() {
        val accounts = repository.loadAccounts()
        val channels = repository.loadChannels()
        val settings = repository.loadSettings()
        _uiState.update { cur ->
            val validSelected = cur.selectedParticipantIds.intersect(accounts.map { it.id }.toSet())
            val defaultSel = if (validSelected.isEmpty()) accounts.filter { it.inGroup }.map { it.id }.toSet() else validSelected
            val activeCh = if (channels.any { it.id == cur.activeChannelId }) cur.activeChannelId else (channels.firstOrNull()?.id ?: "umum")
            cur.copy(
                accounts = accounts,
                channels = channels,
                activeChannelId = activeCh,
                activeWebAccountId = webViewHost.activeAccountId ?: cur.activeWebAccountId,
                selectedParticipantIds = defaultSel,
                settings = settings,
            )
        }
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index.coerceIn(0, 3)) }
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBanner = "") }
    }

    fun addAccount(name: String, role: String, email: String) {
        val acc = repository.addAccount(name, role, email)
        _uiState.update {
            it.copy(
                selectedParticipantIds = it.selectedParticipantIds + acc.id,
                statusBanner = "Akun '${acc.name}' ditambahkan.",
            )
        }
        reloadState()
    }

    fun deleteAccount(accountId: String) {
        repository.deleteAccount(accountId)
        _uiState.update { it.copy(statusBanner = "Akun dihapus beserta cookie-nya.") }
        reloadState()
    }

    fun importCookieJson(accountId: String, rawJson: String) {
        val res = repository.importCookieJson(accountId, rawJson)
        res.onSuccess { parsed ->
            _uiState.update {
                it.copy(statusBanner = "Cookie diimpor: ${parsed.cookies.size} item (${parsed.tier.ifBlank { "OK" }}).")
            }
            reloadState()
        }.onFailure { err ->
            _uiState.update { it.copy(statusBanner = "Gagal impor cookie: ${err.message}") }
        }
    }

    fun openAccountInSingleWebView(accountId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(selectedTab = 2, activeWebAccountId = accountId, statusBanner = "Menukar sesi cookie...") }
            webViewHost.switchToAccount(accountId)
            _uiState.update { it.copy(activeWebAccountId = accountId, statusBanner = "") }
            reloadState()
        }
    }

    fun toggleParticipant(accountId: String) {
        _uiState.update { cur ->
            val next = if (accountId in cur.selectedParticipantIds) {
                cur.selectedParticipantIds - accountId
            } else {
                cur.selectedParticipantIds + accountId
            }
            cur.copy(selectedParticipantIds = next)
        }
    }

    fun selectChannel(channelId: String) {
        _uiState.update { it.copy(activeChannelId = channelId) }
    }

    fun createChannel(name: String, desc: String) {
        val ch = repository.createChannel(name, desc)
        if (ch != null) {
            _uiState.update { it.copy(activeChannelId = ch.id, statusBanner = "Channel ${ch.name} dibuat.") }
            reloadState()
        }
    }

    fun clearActiveChannel() {
        repository.clearChannel(_uiState.value.activeChannelId)
        reloadState()
    }

    fun runDiscussion(prompt: String, rounds: Int) {
        val st = _uiState.value
        if (st.discussionProgress.isNotEmpty()) return
        viewModelScope.launch {
            val res = orchestrator.runDiscussion(
                channelId = st.activeChannelId,
                prompt = prompt,
                selectedIds = st.selectedParticipantIds,
                rounds = rounds,
                onStateUpdated = { reloadState() },
                onProgress = { txt -> _uiState.update { it.copy(discussionProgress = txt) } },
            )
            res.onFailure { err ->
                _uiState.update { it.copy(statusBanner = err.message ?: "Diskusi gagal.") }
            }
        }
    }

    fun saveGatewaySettings(settings: GatewaySettings) {
        repository.saveSettings(settings)
        _uiState.update { it.copy(settings = settings, statusBanner = "Pengaturan Gateway disimpan.") }
    }

    fun testGatewayHealth() {
        viewModelScope.launch {
            _uiState.update { it.copy(statusBanner = "Mengecek /health Gateway...") }
            val res = gatewayClient.testHealth(_uiState.value.settings)
            _uiState.update { it.copy(statusBanner = if (res.ok) "[OK] ${res.detail}" else "[X] ${res.detail}") }
        }
    }

    fun checkForUpdate(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(statusBanner = "Mengecek update terbaru dari GitHub...") }
            }
            val info = updater.checkForUpdate(
                repoSlug = BuildConfig.GITHUB_REPO,
                currentVersion = BuildConfig.VERSION_NAME,
            )
            _uiState.update { cur ->
                val msg = when {
                    info.available -> "Update tersedia: ${info.latestVersion} (saat ini v${info.currentVersion})"
                    !silent && info.error.isNotEmpty() -> "Cek update: ${info.error}"
                    !silent -> "Aplikasi sudah versi terbaru (v${info.currentVersion})."
                    else -> cur.statusBanner
                }
                cur.copy(updateInfo = if (info.available) info else cur.updateInfo, statusBanner = msg)
            }
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update { it.copy(updateInfo = null) }
    }

    fun downloadAndInstallUpdate() {
        val info = _uiState.value.updateInfo ?: return
        if (_uiState.value.updateDownloading || info.apkUrl.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(updateDownloading = true, updateProgressPct = 0) }
            val res = updater.downloadApk(appContext, info.apkUrl) { pct ->
                _uiState.update { it.copy(updateProgressPct = pct) }
            }
            _uiState.update { it.copy(updateDownloading = false) }
            res.onSuccess { file ->
                val launched = updater.launchInstaller(appContext, file)
                _uiState.update {
                    it.copy(
                        statusBanner = if (launched) {
                            "Installer dibuka untuk ${info.latestVersion}."
                        } else {
                            "Izinkan 'Install unknown apps' untuk Muse Hub lalu tekan Update lagi."
                        }
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusBanner = "Download update gagal: ${err.message}") }
            }
        }
    }

    override fun onCleared() {
        webViewHost.destroy()
        super.onCleared()
    }
}
