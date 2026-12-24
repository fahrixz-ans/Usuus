package com.fantrative.transactionflow.ui.screens.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.engine.DateGroup
import com.fantrative.transactionflow.domain.engine.ReportAggregator
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionFilter
import com.fantrative.transactionflow.domain.repository.AccountRepository
import com.fantrative.transactionflow.domain.repository.CategoryRepository
import com.fantrative.transactionflow.domain.repository.PageCursor
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** State UI layar riwayat transaksi. */
data class HistoryUiState(
    /** Kelompok transaksi per tanggal (untuk daftar ber-header). */
    val groups: List<DateGroup> = emptyList(),
    val items: List<Transaction> = emptyList(),
    val cursor: PageCursor? = null,
    val hasMore: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val filter: TransactionFilter = TransactionFilter(),
    val showFilterSheet: Boolean = false,
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val hideBalance: Boolean = false,
)

/**
 * ViewModel riwayat: riwayat berhalaman berbasis kursor, pencarian dengan
 * debounce 400 ms, dan filter lanjutan (jenis, akun, kategori, rentang
 * tanggal, nominal, urutan).
 */
@HiltViewModel
@OptIn(FlowPreview::class)
class HistoryViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    accountRepository: AccountRepository,
    categoryRepository: CategoryRepository,
    settingsRepository: SettingsRepository,
    private val currentUser: CurrentUser,
) : ViewModel() {

    private val _state = MutableStateFlow(HistoryUiState())
    private val queryFlow = MutableStateFlow("")

    /** Muatan data aktif (halaman pertama maupun halaman lanjutan). */
    private var loadJob: Job? = null

    /** Akun milik pengguna (kosong bila sesi belum tersedia). */
    private val accountsFlow: Flow<List<Account>> =
        currentUser.uid?.let { accountRepository.observeAccounts(it) }
            ?: flowOf(emptyList())

    /** Kategori milik pengguna (kosong bila sesi belum tersedia). */
    private val categoriesFlow: Flow<List<Category>> =
        currentUser.uid?.let { categoryRepository.observeCategories(it) }
            ?: flowOf(emptyList())

    val uiState: StateFlow<HistoryUiState> = combine(
        _state,
        accountsFlow,
        categoriesFlow,
        settingsRepository.settings,
    ) { state, accounts, categories, settings ->
        state.copy(
            accounts = accounts,
            categories = categories,
            hideBalance = settings.hideBalance,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HistoryUiState(loading = true),
    )

    init {
        // Halaman pertama dimuat langsung; perubahan kata kunci pencarian
        // dimuat ulang dengan debounce agar tidak membanjiri Firestore.
        refresh()
        viewModelScope.launch {
            queryFlow
                .drop(1) // emisi awal (kosong) sudah ditangani refresh() di atas
                .debounce(QUERY_DEBOUNCE_MS)
                .collect { refresh() }
        }
    }

    /** Kata kunci pencarian berubah (dari SearchField). */
    fun onQueryChange(query: String) {
        updateState { it.copy(filter = it.filter.copy(query = query)) }
        queryFlow.value = query
    }

    /**
     * Terapkan filter baru dari lembar filter. Bila hanya kata kunci yang
     * berubah, pemuatan ulang mengikuti alur debounce query agar tidak dobel.
     */
    fun onFilterChange(newFilter: TransactionFilter) {
        val queryChanged = _state.value.filter.query != newFilter.query
        updateState { it.copy(filter = newFilter, showFilterSheet = false) }
        if (queryChanged) {
            queryFlow.value = newFilter.query
        } else {
            refresh()
        }
    }

    /** Muat halaman berikutnya; aman dipanggil berulang (dipicu gulir). */
    fun loadMore() {
        val current = _state.value
        val uid = currentUser.uid ?: return
        if (current.loading || current.loadingMore || !current.hasMore) return
        viewModelScope.launch {
            try {
                updateState { it.copy(loadingMore = true) }
                val result = transactionRepository.loadPage(
                    uid = uid,
                    filter = current.filter,
                    cursor = current.cursor,
                    limit = PAGE_SIZE,
                )
                when (result) {
                    is AppResult.Success<*> -> {
                        val page = result.dataOrNull()
                        if (page != null) updateState {
                            // distinctBy menjaga keunikan bila kursor tumpang tindih.
                            val merged = (it.items + page.items)
                                .distinctBy { tx -> tx.id }
                            it.copy(
                                items = merged,
                                cursor = page.nextCursor,
                                hasMore = page.nextCursor != null,
                                loadingMore = false,
                            )
                        } else {
                            updateState { it.copy(loadingMore = false) }
                        }
                    }
                    is AppResult.Failure ->
                        // Galat halaman lanjutan tidak menghapus daftar;
                        // pengguna dapat memicu ulang dengan menggulir.
                        updateState { it.copy(loadingMore = false) }
                }
            } finally {
                updateState { it.copy(loadingMore = false) }
            }
        }
    }

    /** Muat ulang dari halaman pertama (dipakai tombol "Coba Lagi"). */
    fun refresh() {
        val uid = currentUser.uid ?: return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            updateState { it.copy(loading = true, error = null, loadingMore = false) }
            val result = transactionRepository.loadPage(
                uid = uid,
                filter = _state.value.filter,
                cursor = null,
                limit = PAGE_SIZE,
            )
            when (result) {
                is AppResult.Success<*> -> {
                    val page = result.dataOrNull()
                    if (page != null) {
                        updateState {
                            it.copy(
                                items = page.items,
                                cursor = page.nextCursor,
                                hasMore = page.nextCursor != null,
                                loading = false,
                            )
                        }
                    } else {
                        updateState { it.copy(loading = false) }
                    }
                }
                is AppResult.Failure ->
                    updateState { it.copy(loading = false, error = result.message) }
            }
        }
    }

    fun openFilterSheet() {
        updateState { it.copy(showFilterSheet = true) }
    }

    fun closeFilterSheet() {
        updateState { it.copy(showFilterSheet = false) }
    }

    /** Perbarui state lalu turunkan ulang pengelompokan tanggal. */
    private fun updateState(transform: (HistoryUiState) -> HistoryUiState) {
        _state.update { current ->
            val next = transform(current)
            next.copy(groups = buildGroups(next.items, next.filter.sortNewestFirst))
        }
    }

    /**
     * Kelompokkan per tanggal — [ReportAggregator.groupByDate] selalu
     * mengurutkan tanggal terbaru dulu; untuk urutan "Terlama" urutan
     * kelompok dan item di dalamnya dibalik.
     */
    private fun buildGroups(items: List<Transaction>, newestFirst: Boolean): List<DateGroup> {
        val grouped = ReportAggregator.groupByDate(items)
        return if (newestFirst) grouped
        else grouped.asReversed().map { it.copy(items = it.items.asReversed()) }
    }

    private companion object {
        const val PAGE_SIZE = 30
        const val QUERY_DEBOUNCE_MS = 400L
    }
}
