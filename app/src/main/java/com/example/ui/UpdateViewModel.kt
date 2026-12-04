package com.example.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.update.AppUpdater
import com.example.data.update.GitHubTokenStore
import com.example.data.update.ReleaseInfo
import com.example.data.update.UpdateCheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data class Info(val message: String) : UpdateStatus
    data class Error(val message: String) : UpdateStatus
}

data class UpdateUiState(
    val currentVersion: String = BuildConfig.VERSION_NAME,
    val hasToken: Boolean = false,
    val maskedToken: String? = null,
    val isChecking: Boolean = false,
    val availableRelease: ReleaseInfo? = null,
    val showUpdateDialog: Boolean = false,
    val showBanner: Boolean = false,
    /** Download progress 0..100 while downloading, null otherwise. */
    val downloadProgress: Int? = null,
    val readyToInstall: Boolean = false,
    val status: UpdateStatus = UpdateStatus.Idle
)

/** One-shot requests for the UI to launch a system screen. */
sealed interface UpdateLaunchRequest {
    data class Install(val intent: Intent) : UpdateLaunchRequest
    data class GrantInstallPermission(val intent: Intent) : UpdateLaunchRequest
}

class UpdateViewModel(application: Application) : AndroidViewModel(application) {

    private val tokenStore = GitHubTokenStore(application)
    private val updater = AppUpdater(application, tokenStore, BuildConfig.VERSION_NAME)

    private val _state = MutableStateFlow(UpdateUiState())
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private val _launchRequest = MutableStateFlow<UpdateLaunchRequest?>(null)
    val launchRequest: StateFlow<UpdateLaunchRequest?> = _launchRequest.asStateFlow()

    private var downloadedApk: File? = null
    private var downloadJob: Job? = null

    init {
        viewModelScope.launch {
            refreshTokenState()
            // Silent check on startup: only surfaces a banner, never an error.
            checkForUpdates(silent = true)
        }
    }

    fun checkForUpdates(silent: Boolean = false) {
        if (_state.value.isChecking || _state.value.downloadProgress != null) return
        viewModelScope.launch {
            _state.update {
                it.copy(isChecking = true, status = if (silent) it.status else UpdateStatus.Idle)
            }
            val result = updater.checkForUpdate()
            _state.update { current ->
                result.fold(
                    onSuccess = { check ->
                        when (check) {
                            is UpdateCheckResult.UpdateAvailable -> current.copy(
                                isChecking = false,
                                availableRelease = check.release,
                                showBanner = silent,
                                showUpdateDialog = !silent,
                                status = UpdateStatus.Info("يتوفر إصدار جديد: ${check.release.versionName}")
                            )
                            is UpdateCheckResult.UpToDate -> current.copy(
                                isChecking = false,
                                availableRelease = null,
                                showBanner = false,
                                status = if (silent) current.status
                                else UpdateStatus.Info("أنت تستخدم أحدث إصدار (${current.currentVersion}).")
                            )
                        }
                    },
                    onFailure = { error ->
                        current.copy(
                            isChecking = false,
                            status = if (silent) current.status
                            else UpdateStatus.Error(error.message ?: "تعذر التحقق من التحديثات.")
                        )
                    }
                )
            }
        }
    }

    fun openUpdateDialog() {
        if (_state.value.availableRelease != null) {
            _state.update { it.copy(showUpdateDialog = true, showBanner = false) }
        }
    }

    fun dismissUpdateDialog() {
        if (_state.value.downloadProgress != null) return
        _state.update { it.copy(showUpdateDialog = false) }
    }

    fun dismissBanner() {
        _state.update { it.copy(showBanner = false) }
    }

    fun startUpdate() {
        val release = _state.value.availableRelease ?: return
        val ready = downloadedApk
        if (ready != null && ready.exists() && _state.value.readyToInstall) {
            requestInstall(ready)
            return
        }
        if (downloadJob?.isActive == true) return
        downloadJob = viewModelScope.launch {
            _state.update { it.copy(downloadProgress = 0, readyToInstall = false, status = UpdateStatus.Idle) }
            val result = updater.downloadApk(release) { percent ->
                _state.update { it.copy(downloadProgress = percent) }
            }
            result.fold(
                onSuccess = { file ->
                    downloadedApk = file
                    _state.update {
                        it.copy(
                            downloadProgress = null,
                            readyToInstall = true,
                            status = UpdateStatus.Info("اكتمل التنزيل. جارٍ فتح أداة التثبيت...")
                        )
                    }
                    requestInstall(file)
                },
                onFailure = { error ->
                    _state.update {
                        it.copy(
                            downloadProgress = null,
                            status = UpdateStatus.Error(error.message ?: "فشل تنزيل التحديث.")
                        )
                    }
                }
            )
        }
    }

    /** Called when the user returns from the "install unknown apps" settings screen. */
    fun onInstallPermissionResult() {
        val apk = downloadedApk ?: return
        if (updater.canInstallPackages()) {
            requestInstall(apk)
        } else {
            _state.update {
                it.copy(status = UpdateStatus.Error("يجب السماح بتثبيت التطبيقات من هذا المصدر لإتمام التحديث."))
            }
        }
    }

    fun reportError(message: String) {
        _state.update { it.copy(status = UpdateStatus.Error(message)) }
    }

    fun consumeLaunchRequest() {
        _launchRequest.value = null
    }

    fun saveToken(raw: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { tokenStore.saveToken(raw) }
            refreshTokenState()
            _state.update { it.copy(status = UpdateStatus.Info("تم حفظ رمز GitHub مشفراً.")) }
        }
    }

    fun clearToken() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { tokenStore.clearToken() }
            refreshTokenState()
            _state.update { it.copy(status = UpdateStatus.Info("تم حذف رمز GitHub من الجهاز.")) }
        }
    }

    private fun requestInstall(apk: File) {
        _launchRequest.value = if (updater.canInstallPackages()) {
            UpdateLaunchRequest.Install(updater.installIntent(apk))
        } else {
            UpdateLaunchRequest.GrantInstallPermission(updater.unknownSourcesSettingsIntent())
        }
    }

    private suspend fun refreshTokenState() {
        val masked = withContext(Dispatchers.IO) { tokenStore.maskedToken() }
        _state.update { it.copy(hasToken = masked != null, maskedToken = masked) }
    }
}
