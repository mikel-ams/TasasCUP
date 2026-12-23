package com.example.ui.viewmodel

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.AppUpdateManager
import com.example.domain.model.AppUpdateState
import com.example.domain.model.GitHubReleaseInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class AppUpdateViewModel @Inject constructor(
    private val updateManager: AppUpdateManager
) : ViewModel() {

    val uiState: StateFlow<AppUpdateState> = updateManager.state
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

    fun setAutomatic(enabled: Boolean) = updateManager.setAutomatic(enabled)
    fun changeChannel(value: com.example.domain.model.UpdateChannel) {
        _dismissedReleaseKey.value = null
        viewModelScope.launch { updateManager.changeChannel(value) }
    }

    fun checkOnOpen() {
        if (hasCheckedOnOpen || !automatic.value) return
        hasCheckedOnOpen = true
        if (uiState.value is AppUpdateState.Checking || uiState.value is AppUpdateState.Downloading) return
        activeJob = viewModelScope.launch {
            updateManager.checkForUpdates()
        }
    }

    fun checkForUpdates() {
        if (uiState.value is AppUpdateState.Checking || uiState.value is AppUpdateState.Downloading) {
            return
        }
        _dismissedReleaseKey.value = null
        activeJob = viewModelScope.launch {
            updateManager.checkForUpdates()
        }
    }

    fun downloadUpdate() {
        if (uiState.value is AppUpdateState.Checking || uiState.value is AppUpdateState.Downloading) {
            return
        }
        _dismissedReleaseKey.value = null
        activeJob = viewModelScope.launch {
            updateManager.downloadUpdate()
        }
    }

    fun cancelDownload() {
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
}
