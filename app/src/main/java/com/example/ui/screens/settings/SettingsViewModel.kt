package com.example.ui.screens.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.backup.BackupRestoreManager
import com.example.data.local.ReaderPreferencesRepository
import com.example.data.local.entity.ShelfEntity
import com.example.data.model.PageTurnAnimation
import com.example.data.model.ReaderFontFamily
import com.example.data.model.ReaderSettings
import com.example.data.model.TapAction
import com.example.data.repository.LibraryRepository
import com.example.security.SecurityRepository
import com.example.security.SecuritySettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BackupUiState(
    val isBusy: Boolean = false,
    val statusMessage: String? = null
)

class SettingsViewModel(
    private val prefs: ReaderPreferencesRepository,
    private val securityRepository: SecurityRepository,
    private val libraryRepository: LibraryRepository,
    private val backupRestoreManager: BackupRestoreManager
) : ViewModel() {

    val settings: StateFlow<ReaderSettings> = prefs.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ReaderSettings()
    )

    val securitySettings: StateFlow<SecuritySettings> = securityRepository.securitySettingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SecuritySettings()
    )

    val shelves: StateFlow<List<ShelfEntity>> = libraryRepository.shelves.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _backupState = MutableStateFlow(BackupUiState())
    val backupState: StateFlow<BackupUiState> = _backupState.asStateFlow()

    fun update(transform: (ReaderSettings) -> ReaderSettings) {
        viewModelScope.launch {
            prefs.updateSettings(transform)
        }
    }

    fun setTheme(themeId: String) = update { it.copy(themeId = themeId, useCustomColors = false) }
    fun setFont(font: ReaderFontFamily) = update { it.copy(fontFamily = font) }
    fun setDailyGoal(minutes: Int) = update { it.copy(dailyGoalMinutes = minutes) }
    fun setKeepScreenOn(enabled: Boolean) = update { it.copy(keepScreenOn = enabled) }
    fun setVolumeKeys(enabled: Boolean) = update { it.copy(volumeKeysTurnPages = enabled) }
    fun setEyeCareReminder(enabled: Boolean) = update { it.copy(eyeCareReminderEnabled = enabled) }
    fun setPageAnim(anim: PageTurnAnimation) = update { it.copy(pageTurnAnimation = anim) }
    fun setTapZones(left: TapAction, center: TapAction, right: TapAction) = update {
        it.copy(tapLeftAction = left, tapCenterAction = center, tapRightAction = right)
    }

    fun savePin(pin: String, enableAppLockAfter: Boolean = false, shelfToLockAfter: String? = null) {
        viewModelScope.launch {
            securityRepository.setPin(pin)
            if (enableAppLockAfter) {
                securityRepository.setAppLockEnabled(true)
            }
            if (shelfToLockAfter != null) {
                securityRepository.toggleShelfLocked(shelfToLockAfter)
            }
            _backupState.update { it.copy(statusMessage = "4-digit PIN saved securely") }
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityRepository.setAppLockEnabled(enabled)
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityRepository.setBiometricEnabled(enabled)
        }
    }

    fun togglePrivateShelfLock(shelfName: String) {
        viewModelScope.launch {
            securityRepository.toggleShelfLocked(shelfName)
        }
    }

    fun removePinAndLocks() {
        viewModelScope.launch {
            securityRepository.removePinAndLocks()
            _backupState.update { it.copy(statusMessage = "PIN and vault locks removed") }
        }
    }

    fun lockVaultNow() {
        securityRepository.lockAllShelvesNow()
        if (securitySettings.value.isAppLockEnabled && securitySettings.value.hasPin) {
            securityRepository.lockAppNow()
        } else {
            _backupState.update { it.copy(statusMessage = "Private bookshelves locked") }
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            _backupState.update { it.copy(isBusy = true, statusMessage = null) }
            val result = backupRestoreManager.exportBackupToUri(uri)
            result.fold(
                onSuccess = { summary ->
                    _backupState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = "Backup exported: ${summary.booksCount} books, ${summary.highlightsCount} highlights, ${summary.bookmarksCount} bookmarks"
                        )
                    }
                },
                onFailure = { err ->
                    _backupState.update {
                        it.copy(isBusy = false, statusMessage = "Backup failed: ${err.message}")
                    }
                }
            )
        }
    }

    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            _backupState.update { it.copy(isBusy = true, statusMessage = null) }
            val result = backupRestoreManager.restoreBackupFromUri(uri)
            result.fold(
                onSuccess = { summary ->
                    _backupState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = "Restored ${summary.booksCount} books, ${summary.highlightsCount} highlights, ${summary.bookmarksCount} bookmarks, ${summary.vocabCount} flashcards"
                        )
                    }
                },
                onFailure = { err ->
                    _backupState.update {
                        it.copy(isBusy = false, statusMessage = "Restore failed: ${err.message}")
                    }
                }
            )
        }
    }

    fun clearStatusMessage() {
        _backupState.update { it.copy(statusMessage = null) }
    }

    class Factory(
        private val prefs: ReaderPreferencesRepository,
        private val securityRepository: SecurityRepository,
        private val libraryRepository: LibraryRepository,
        private val backupRestoreManager: BackupRestoreManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SettingsViewModel(prefs, securityRepository, libraryRepository, backupRestoreManager) as T
    }
}
