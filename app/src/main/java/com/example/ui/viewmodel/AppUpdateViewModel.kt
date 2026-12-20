package com.example.ui.viewmodel

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.AppUpdateManager
import com.example.domain.model.AppUpdateState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class AppUpdateViewModel @Inject constructor(
    private val updateManager: AppUpdateManager
) : ViewModel() {

    val uiState: StateFlow<AppUpdateState> = updateManager.state
    val autoInstallRequests: SharedFlow<File> = updateManager.autoInstallRequests

    private var activeJob: Job? = null

    fun checkForUpdates() {
        if (uiState.value is AppUpdateState.Checking || uiState.value is AppUpdateState.Downloading) {
            return
        }
        activeJob = viewModelScope.launch {
            updateManager.checkForUpdates()
        }
    }

    fun downloadUpdate() {
        if (uiState.value is AppUpdateState.Checking || uiState.value is AppUpdateState.Downloading) {
            return
        }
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

    fun refreshInstallPermission() {
        updateManager.refreshInstallPermission()
    }

    fun canInstallPackages(): Boolean = updateManager.canInstallPackages()

    fun buildInstallIntent(apkFile: File): Intent = updateManager.buildInstallIntent(apkFile)

    fun buildInstallPermissionIntent(): Intent = updateManager.buildInstallPermissionIntent()
}
