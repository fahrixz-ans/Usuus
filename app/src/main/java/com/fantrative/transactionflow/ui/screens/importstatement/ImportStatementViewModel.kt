package com.fantrative.transactionflow.ui.screens.importstatement

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.data.statement.NeedsManualMappingException
import com.fantrative.transactionflow.data.statement.StatementImportCoordinator
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.CategoryType
import com.fantrative.transactionflow.domain.repository.AccountRepository
import com.fantrative.transactionflow.domain.repository.CategoryRepository
import com.fantrative.transactionflow.domain.statement.ColumnMapping
import com.fantrative.transactionflow.domain.statement.DuplicateMatcher
import com.fantrative.transactionflow.domain.statement.ImportPreviewStats
import com.fantrative.transactionflow.domain.statement.ImportedStatementRow
import com.fantrative.transactionflow.domain.statement.RowParseStatus
import com.fantrative.transactionflow.domain.statement.StatementAnalysis
import com.fantrative.transactionflow.domain.statement.StatementDirection
import com.fantrative.transactionflow.domain.statement.StatementImportException
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Tahapan layar impor. */
enum class ImportStage {
    IDLE,          // menunggu pemilihan berkas
    ANALYZING,     // memvalidasi & mengekstrak
    NEEDS_MAPPING, // format tak dikenali → pemetaan kolom manual
    PREVIEW,       // pratinjau & konfirmasi
    IMPORTING,     // menulis ke Room
    DONE,          // selesai
}

data class ImportUiState(
    val stage: ImportStage = ImportStage.IDLE,
    val fileName: String = "",
    val analysis: StatementAnalysis? = null,
    val rows: List<ImportedStatementRow> = emptyList(),
    val stats: ImportPreviewStats = ImportPreviewStats(0, 0, 0, 0, 0),
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val selectedAccountId: String = "",
    val selectedAccountName: String = "",
    val defaultCategoryId: String = "",
    val defaultCategoryName: String = "",
    /** Pemetaan manual yang perlu diisi pengguna (header + contoh baris). */
    val manualHeaderRow: List<String> = emptyList(),
    val manualSampleRows: List<List<String>> = emptyList(),
    val importedCount: Int = 0,
    val importTotal: Int = 0,
    val error: String? = null,
    val info: String? = null,
) {
    val canImport: Boolean
        get() = rows.any { it.include } && selectedAccountId.isNotBlank() &&
            defaultCategoryId.isNotBlank()
}

/**
 * ViewModel layar impor e-statement. SEMUA hasil ekstraksi berupa pratinjau;
 * tidak ada penulisan database sebelum pengguna menekan "Impor Sekarang".
 */
@HiltViewModel
class ImportStatementViewModel @Inject constructor(
    private val coordinator: StatementImportCoordinator,
    accountRepository: AccountRepository,
    categoryRepository: CategoryRepository,
    private val currentUser: CurrentUser,
) : ViewModel() {

    private val _state = MutableStateFlow(ImportUiState())
    val state: StateFlow<ImportUiState> = _state.asStateFlow()

    /** Berkas terakhir — dipakai ulang saat pemetaan manual. */
    private var lastFile: PendingFile? = null

    private data class PendingFile(
        val uri: Uri,
        val name: String,
        val mime: String?,
        val size: Long,
        val isPhoto: Boolean,
    )

    init {
        val uid = currentUser.uid
        if (uid != null) {
            viewModelScope.launch {
                accountRepository.observeAccounts(uid).collect { list ->
                    val active = list.filter { it.isActive }
                    _state.update { st ->
                        if (st.selectedAccountId.isBlank() && active.isNotEmpty()) {
                            st.copy(
                                accounts = active,
                                selectedAccountId = active.first().id,
                                selectedAccountName = active.first().name,
                            )
                        } else {
                            st.copy(accounts = active)
                        }
                    }
                }
            }
            viewModelScope.launch {
                categoryRepository.observeCategories(uid).collect { list ->
                    val active = list.filter { it.isActive }
                    _state.update { st ->
                        if (st.defaultCategoryId.isBlank()) {
                            // Default: kategori bebas-pengeluaran generik bila ada,
                            // kategori pertama sisanya.
                            val preferred = active.firstOrNull {
                                it.type == CategoryType.EXPENSE
                            } ?: active.firstOrNull()
                            st.copy(
                                categories = active,
                                defaultCategoryId = preferred?.id.orEmpty(),
                                defaultCategoryName = preferred?.name.orEmpty(),
                            )
                        } else {
                            st.copy(categories = active)
                        }
                    }
                }
            }
        }
    }

    /** Berkas dipilih dari pemilih dokumen (CSV/XLSX/PDF). */
    fun onFilePicked(uri: Uri?, name: String, mime: String?, size: Long) {
        if (uri == null) return
        lastFile = PendingFile(uri, name, mime, size, isPhoto = false)
        analyze(PendingFile(uri, name, mime, size, isPhoto = false))
    }

    /** Foto dokumen dipilih untuk jalur OCR. */
    fun onPhotoPicked(uri: Uri?, name: String, size: Long) {
        if (uri == null) return
        lastFile = PendingFile(uri, name, "image/*", size, isPhoto = true)
        analyze(PendingFile(uri, name, "image/*", size, isPhoto = true))
    }

    private fun analyze(file: PendingFile) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    stage = ImportStage.ANALYZING,
                    error = null,
                    info = null,
                    fileName = file.name,
                    importedCount = 0,
                )
            }
            try {
                val analysis = if (file.isPhoto) {
                    coordinator.analyzePhoto(file.uri, file.name, file.size)
                } else {
                    coordinator.analyze(file.uri, file.name, file.mime, file.size)
                }
                afterAnalysis(analysis)
            } catch (e: NeedsManualMappingException) {
                _state.update {
                    it.copy(
                        stage = ImportStage.NEEDS_MAPPING,
                        manualHeaderRow = e.headerRow,
                        manualSampleRows = e.sampleRows,
                    )
                }
            } catch (e: StatementImportException) {
                _state.update { it.copy(stage = ImportStage.IDLE, error = e.message) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        stage = ImportStage.IDLE,
                        error = "Gagal memproses berkas. Pastikan berkas tidak rusak.",
                    )
                }
            }
        }
    }

    /** Pemetaan manual dikonfirmasi → ulangi ekstraksi dengan kolom tersebut. */
    fun onManualMappingApplied(mapping: ColumnMapping) {
        val file = lastFile ?: return
        if (!mapping.isMinimal()) {
            _state.update { it.copy(error = "Petakan minimal kolom Tanggal dan Nominal/Debit/Kredit.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(stage = ImportStage.ANALYZING, error = null) }
            try {
                val analysis = coordinator.analyzeWithMapping(
                    file.uri, file.name, file.mime, file.size, mapping,
                )
                afterAnalysis(analysis)
            } catch (e: StatementImportException) {
                _state.update { it.copy(stage = ImportStage.NEEDS_MAPPING, error = e.message) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(stage = ImportStage.NEEDS_MAPPING, error = "Gagal membaca ulang berkas.")
                }
            }
        }
    }

    private suspend fun afterAnalysis(analysis: StatementAnalysis) {
        val uid = currentUser.uid ?: return
        val accountId = _state.value.selectedAccountId
        val enriched = coordinator.applyDuplicateDetection(uid, analysis, accountId)
        _state.update {
            it.copy(
                stage = ImportStage.PREVIEW,
                analysis = enriched,
                rows = enriched.rows,
                stats = DuplicateMatcher.stats(enriched.rows),
                info = if (enriched.rows.isEmpty()) {
                    "Tidak ada baris transaksi yang terdeteksi pada berkas ini."
                } else {
                    null
                },
            )
        }
    }

    // ------------------------------------------------ interaksi pratinjau

    fun toggleRow(index: Int) {
        _state.update { st ->
            val rows = st.rows.toMutableList()
            if (index in rows.indices) {
                rows[index] = rows[index].copy(include = !rows[index].include)
            }
            st.copy(rows = rows, stats = DuplicateMatcher.stats(rows))
        }
    }

    /** Hasil edit satu baris dari dialog (persyaratan G). */
    fun updateRow(index: Int, updated: ImportedStatementRow) {
        _state.update { st ->
            val rows = st.rows.toMutableList()
            if (index in rows.indices) {
                // Baris yang sudah dipetik pengguna dianggap valid.
                val status = if (updated.amount != null && updated.amount > 0 &&
                    updated.date != null &&
                    updated.direction != StatementDirection.UNKNOWN
                ) {
                    RowParseStatus.OK
                } else {
                    RowParseStatus.NEEDS_ATTENTION
                }
                rows[index] = updated.copy(status = status)
            }
            st.copy(rows = rows, stats = DuplicateMatcher.stats(rows))
        }
    }

    fun onSelectAccount(account: Account) {
        _state.update {
            it.copy(
                selectedAccountId = account.id,
                selectedAccountName = account.name,
            )
        }
        // Akun berubah → duplikat harus dihitung ulang (akun ikut dicocokkan).
        val analysis = _state.value.analysis ?: return
        viewModelScope.launch {
            val uid = currentUser.uid ?: return@launch
            val enriched = coordinator.applyDuplicateDetection(
                uid, analysis, account.id,
            )
            _state.update { st ->
                // Pertahankan pilihan include yang sudah diubah pengguna.
                val merged = enriched.rows.mapIndexed { idx, row ->
                    row.copy(include = st.rows.getOrNull(idx)?.include ?: row.include)
                }
                st.copy(
                    analysis = enriched,
                    rows = merged,
                    stats = DuplicateMatcher.stats(merged),
                )
            }
        }
    }

    fun onSelectDefaultCategory(category: Category) {
        _state.update {
            it.copy(defaultCategoryId = category.id, defaultCategoryName = category.name)
        }
    }

    /** Impor semua baris terpilih (persyaratan G: hanya setelah konfirmasi). */
    fun confirmImport() {
        val s = _state.value
        if (!s.canImport) {
            _state.update { it.copy(error = "Pilih akun & kategori dulu, dan centang minimal satu baris.") }
            return
        }
        val analysis = s.analysis ?: return
        viewModelScope.launch {
            _state.update {
                it.copy(stage = ImportStage.IMPORTING, error = null, importTotal = s.rows.count { it.include })
            }
            val uid = currentUser.uid ?: return@launch
            try {
                val saved = coordinator.importConfirmed(
                    uid = uid,
                    rows = _state.value.rows,
                    defaultCategoryId = _state.value.defaultCategoryId,
                    defaultCategoryName = _state.value.defaultCategoryName,
                    accountId = _state.value.selectedAccountId,
                    accountName = _state.value.selectedAccountName,
                    fileName = analysis.fileName,
                    providerHint = analysis.providerHint,
                    onProgress = { done, total ->
                        _state.update { it.copy(importedCount = done, importTotal = total) }
                    },
                )
                _state.update {
                    it.copy(
                        stage = ImportStage.DONE,
                        importedCount = saved,
                        info = "$saved transaksi tersimpan lokal & masuk antrean sinkronisasi.",
                    )
                }
            } catch (e: StatementImportException) {
                _state.update { it.copy(stage = ImportStage.PREVIEW, error = e.message) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(stage = ImportStage.PREVIEW, error = "Impor gagal — data lokal tidak berubah.")
                }
            }
        }
    }

    fun reset() {
        _state.update {
            ImportUiState(
                accounts = it.accounts,
                categories = it.categories,
                selectedAccountId = it.selectedAccountId,
                selectedAccountName = it.selectedAccountName,
                defaultCategoryId = it.defaultCategoryId,
                defaultCategoryName = it.defaultCategoryName,
            )
        }
    }

    fun onErrorShown() {
        _state.update { it.copy(error = null) }
    }

    fun onInfoShown() {
        _state.update { it.copy(info = null) }
    }
}
