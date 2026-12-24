package com.fantrative.transactionflow.ui.screens.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.CategoryType
import com.fantrative.transactionflow.domain.repository.CategoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** State UI layar kategori. */
data class CategoriesUiState(
    val selectedType: CategoryType = CategoryType.EXPENSE,
    /** Kategori aktif untuk jenis yang sedang dipilih. */
    val categories: List<Category> = emptyList(),
    val loading: Boolean = true,
    val notLoggedIn: Boolean = false,
    val saving: Boolean = false,
    val message: String? = null,
)

/**
 * ViewModel kategori: daftar kategori aktif per jenis (pemasukan/
 * pengeluaran), tambah kategori baru, ubah nama, dan nonaktifkan kategori
 * buatan pengguna (kategori bawaan tidak boleh dinonaktifkan).
 */
@HiltViewModel
class CategoriesViewModel @Inject constructor(
    private val categoryRepository: CategoryRepository,
    currentUser: CurrentUser,
) : ViewModel() {

    private val uid: String? = currentUser.uid
    private val _state = MutableStateFlow(CategoriesUiState())

    private val categoriesFlow = uid?.let { categoryRepository.observeCategories(it) }
        ?: flowOf(emptyList())

    val uiState: StateFlow<CategoriesUiState> = combine(
        _state,
        categoriesFlow,
    ) { state, categories ->
        state.copy(
            loading = false,
            notLoggedIn = uid == null,
            categories = categories.filter {
                it.isActive && it.type == state.selectedType
            },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CategoriesUiState(loading = true),
    )

    fun onTabSelect(type: CategoryType) {
        _state.update { it.copy(selectedType = type) }
    }

    /** Tambah kategori baru pada jenis yang sedang dipilih. */
    fun addCategory(name: String, colorHex: String) {
        val uid = this.uid ?: return
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            _state.update { it.copy(message = "Nama kategori belum diisi.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            when (
                val result = categoryRepository.addCategory(
                    uid = uid,
                    name = trimmed,
                    type = _state.value.selectedType,
                    iconKey = DEFAULT_ICON_KEY,
                    colorHex = colorHex,
                )
            ) {
                is AppResult.Success<*> -> _state.update {
                    it.copy(
                        saving = false,
                        message = "Kategori \"${result.dataOrNull()?.name ?: ""}\" ditambahkan",
                    )
                }
                is AppResult.Failure ->
                    _state.update { it.copy(saving = false, message = result.message) }
            }
        }
    }

    /** Ubah nama kategori (bawaan maupun buatan pengguna). */
    fun renameCategory(category: Category, newName: String) {
        val uid = this.uid ?: return
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            _state.update { it.copy(message = "Nama kategori belum diisi.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            when (val result = categoryRepository.updateCategory(uid, category.copy(name = trimmed))) {
                is AppResult.Success<*> ->
                    _state.update { it.copy(saving = false, message = "Kategori diperbarui") }
                is AppResult.Failure ->
                    _state.update { it.copy(saving = false, message = result.message) }
            }
        }
    }

    /** Nonaktifkan kategori buatan pengguna; transaksi lama tetap utuh. */
    fun deactivateCategory(categoryId: String) {
        val uid = this.uid ?: return
        viewModelScope.launch {
            when (val result = categoryRepository.deactivateCategory(uid, categoryId)) {
                is AppResult.Success<*> ->
                    _state.update { it.copy(message = "Kategori dinonaktifkan") }
                is AppResult.Failure ->
                    _state.update { it.copy(message = result.message) }
            }
        }
    }

    /** Snackbar sudah terbaca pengguna. */
    fun onMessageShown() {
        _state.update { it.copy(message = null) }
    }

    private companion object {
        /** Ikon generik untuk kategori buatan pengguna. */
        const val DEFAULT_ICON_KEY = "category"
    }
}
