package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.repository.AppUpdateManager
import com.example.domain.model.AppUpdateState
import com.example.domain.model.GitHubReleaseInfo
import com.example.domain.model.SemVer
import com.example.domain.model.UpdateChannel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

internal object UpdateSimulationFactory {
    fun nextVersion(currentVersionName: String): SemVer {
        val parsed = SemVer.parse(currentVersionName) ?: SemVer(1, 0, 0)
        return SemVer(parsed.major, parsed.minor, parsed.patch + 1)
    }

    fun buildSimulatedRelease(
        currentVersionName: String = BuildConfig.VERSION_NAME,
        currentVersionCode: Long = BuildConfig.VERSION_CODE.toLong()
    ): GitHubReleaseInfo {
        val next = nextVersion(currentVersionName)
        val tag = "v$next"
        return GitHubReleaseInfo(
            tagName = tag,
            version = next,
            name = "elCAMBIO $tag (Simulación)",
            body = """
                *Simulación local de prueba — sin descarga ni instalación real.*

                ### Añadido
                - **Indicador animado**: punto rojo con flecha descendente sobre **Ajustes** cuando existe una nueva versión.

                ### Cambiado
                - **Comparativa rápida**: vista compacta simulada para verificar el diseño de **Novedades** y el modal de actualización.

                ### Corregido
                - **Estabilidad**: ajustes ficticios de ejemplo para comprobar formato Markdown, negritas y desplazamiento en pantalla.
            """.trimIndent(),
            htmlUrl = "",
            publishedAt = null,
            apkAsset = null,
            manifest = null,
            versionCode = currentVersionCode + 1L,
            channel = UpdateChannel.STABLE,
            isPrerelease = false
        )
    }
}

@HiltViewModel
class AppUpdateViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val updateManager: AppUpdateManager
) : ViewModel() {

    private val devPrefs = context.getSharedPreferences(DEV_TOOLS_PREFS, Context.MODE_PRIVATE)

    private val _developerToolsEnabled = MutableStateFlow(
        devPrefs.getBoolean(KEY_DEV_TOOLS_ENABLED, false)
    )
    val developerToolsEnabled: StateFlow<Boolean> = _developerToolsEnabled.asStateFlow()

    private val _simulatedRelease = MutableStateFlow<GitHubReleaseInfo?>(null)
    val isSimulatingUpdate: StateFlow<Boolean> = _simulatedRelease
        .map { it != null }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = false
        )

    val nextSimulatedVersionName: String
        get() = UpdateSimulationFactory.nextVersion(BuildConfig.VERSION_NAME).toString()

    val uiState: StateFlow<AppUpdateState> = combine(
        updateManager.state,
        _simulatedRelease
    ) { realState, simulated ->
        if (simulated != null) {
            AppUpdateState.UpdateAvailable(release = simulated)
        } else {
            realState
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = updateManager.state.value
    )

    val autoInstallRequests: SharedFlow<File> = updateManager.autoInstallRequests

    val channel = updateManager.channel
    val automatic = updateManager.automatic
    val lastCheck = updateManager.lastCheck

    private val _dismissedReleaseKey = MutableStateFlow<String?>(null)
    val dismissedReleaseKey: StateFlow<String?> = _dismissedReleaseKey.asStateFlow()

    private var hasCheckedOnOpen = false
    private var activeJob: Job? = null

    init {
        viewModelScope.launch {
            updateManager.restoreCachedUpdateIfValid()
        }
    }

    fun unlockDeveloperTools() {
        if (!_developerToolsEnabled.value) {
            devPrefs.edit().putBoolean(KEY_DEV_TOOLS_ENABLED, true).apply()
            _developerToolsEnabled.value = true
        }
    }

    fun disableDeveloperTools() {
        devPrefs.edit().putBoolean(KEY_DEV_TOOLS_ENABLED, false).apply()
        _developerToolsEnabled.value = false
        setSimulatedUpdateEnabled(false)
    }

    fun setSimulatedUpdateEnabled(enabled: Boolean) {
        if (enabled && _developerToolsEnabled.value) {
            val fakeRelease = UpdateSimulationFactory.buildSimulatedRelease()
            _dismissedReleaseKey.value = null
            _simulatedRelease.value = fakeRelease
        } else {
            val previous = _simulatedRelease.value
            _simulatedRelease.value = null
            if (previous != null && _dismissedReleaseKey.value == releaseSessionKey(previous)) {
                _dismissedReleaseKey.value = null
            }
        }
    }

    fun showUpdateModal() {
        _dismissedReleaseKey.value = null
    }

    fun setAutomatic(enabled: Boolean) = updateManager.setAutomatic(enabled)
    fun changeChannel(value: com.example.domain.model.UpdateChannel) {
        _dismissedReleaseKey.value = null
        viewModelScope.launch { updateManager.changeChannel(value) }
    }

    fun checkOnOpen() {
        if (hasCheckedOnOpen || !automatic.value) return
        hasCheckedOnOpen = true
        if (_simulatedRelease.value != null) return
        if (uiState.value is AppUpdateState.Checking || uiState.value is AppUpdateState.Downloading) return
        activeJob = viewModelScope.launch {
            updateManager.checkForUpdates()
        }
    }

    fun checkForUpdates() {
        if (_simulatedRelease.value != null) {
            _dismissedReleaseKey.value = null
            return
        }
        if (uiState.value is AppUpdateState.Checking || uiState.value is AppUpdateState.Downloading) {
            return
        }
        _dismissedReleaseKey.value = null
        activeJob = viewModelScope.launch {
            updateManager.checkForUpdates()
        }
    }

    fun downloadUpdate() {
        if (_simulatedRelease.value != null) return
        if (uiState.value is AppUpdateState.Checking || uiState.value is AppUpdateState.Downloading) {
            return
        }
        _dismissedReleaseKey.value = null
        activeJob = viewModelScope.launch {
            updateManager.downloadUpdate()
        }
    }

    fun cancelDownload() {
        if (_simulatedRelease.value != null) return
        if (uiState.value is AppUpdateState.Downloading) {
            activeJob?.cancel()
            activeJob = null
        }
    }

    fun dismissUpdateModalForSession(release: GitHubReleaseInfo) {
        _dismissedReleaseKey.value = releaseSessionKey(release)
    }

    fun clearSessionDismissal() {
        _dismissedReleaseKey.value = null
    }

    fun releaseSessionKey(release: GitHubReleaseInfo): String =
        "${release.tagName}#${release.versionCode ?: 0L}"

    fun refreshInstallPermission() {
        updateManager.refreshInstallPermission()
    }

    fun canInstallPackages(): Boolean = updateManager.canInstallPackages()

    suspend fun buildInstallIntent(apkFile: File): Intent = updateManager.buildInstallIntent(apkFile)

    fun buildInstallPermissionIntent(): Intent = updateManager.buildInstallPermissionIntent()

    private companion object {
        const val DEV_TOOLS_PREFS = "tasascup_developer_tools"
        const val KEY_DEV_TOOLS_ENABLED = "developer_tools_enabled"
    }
}
