package com.fantrative.transactionflow.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.model.AppSettings
import com.fantrative.transactionflow.domain.model.SmartRule
import com.fantrative.transactionflow.domain.model.ThemeMode
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

/** Batas valid jendela deteksi duplikat (jam). */
private const val MIN_DUPLICATE_HOURS = 1
private const val MAX_DUPLICATE_HOURS = 168

/** Kondisi UI layar Pengaturan Aplikasi. */
data class SettingsUiState(
    val uid: String? = null,
    val settings: AppSettings = AppSettings(),
    val smartRules: List<SmartRule> = emptyList(),
)

/**
 * ViewModel Pengaturan Aplikasi: tema, sembunyi saldo, jendela deteksi
 * duplikat, dan aturan pintar (smart rules) saran kategori transaksi.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    currentUser: CurrentUser,
) : ViewModel() {

    private val uid = currentUser.uid?.takeIf { it.isNotBlank() }

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        settingsRepository.smartRules,
    ) { settings, smartRules ->
        SettingsUiState(
            uid = uid,
            settings = settings,
            smartRules = smartRules,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        SettingsUiState(uid = uid),
    )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(themeMode = mode) }
        }
    }

    fun setHideBalance(hidden: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(hideBalance = hidden) }
        }
    }

    /** Rentang valid 1..168 jam; nilai di luar itu diabaikan. */
    fun setDuplicateWindowHours(hours: Int) {
        if (hours !in MIN_DUPLICATE_HOURS..MAX_DUPLICATE_HOURS) return
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(duplicateWindowHours = hours) }
        }
    }

    /**
     * Tambah aturan pintar. Kategori disimpan sebagai teks bebas
     * (categoryId kosong) karena daftar kategori tidak tersedia di sini.
     */
    fun addSmartRule(keyword: String, categoryName: String) {
        val trimmedKeyword = keyword.trim()
        val trimmedCategory = categoryName.trim()
        if (trimmedKeyword.isEmpty() || trimmedCategory.isEmpty()) return
        val rule = SmartRule(
            id = UUID.randomUUID().toString(),
            ownerId = uid.orEmpty(),
            keyword = trimmedKeyword,
            categoryId = "",
            categoryName = trimmedCategory,
            isActive = true,
        )
        viewModelScope.launch {
            settingsRepository.saveSmartRules(uiState.value.smartRules + rule)
        }
    }

    fun removeSmartRule(rule: SmartRule) {
        viewModelScope.launch {
            settingsRepository.saveSmartRules(uiState.value.smartRules - rule)
        }
    }
}
