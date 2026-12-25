package com.fantrative.transactionflow.ui.screens.transaction

import android.graphics.Bitmap
import android.speech.SpeechRecognizer
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.data.repository.AttachmentManager
import com.fantrative.transactionflow.data.work.NotificationScheduler
import com.fantrative.transactionflow.domain.engine.SmartRuleEngine
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.CategoryType
import com.fantrative.transactionflow.domain.model.EntrySource
import com.fantrative.transactionflow.domain.model.ReimbursementStatus
import com.fantrative.transactionflow.domain.model.SmartRule
import com.fantrative.transactionflow.domain.model.SplitPart
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.domain.repository.AccountRepository
import com.fantrative.transactionflow.domain.repository.CategoryRepository
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ocr.OcrDraft
import com.fantrative.transactionflow.ocr.ReceiptOcrAnalyzer
import com.fantrative.transactionflow.voice.VoiceDraft
import com.fantrative.transactionflow.voice.VoiceInputController
import com.fantrative.transactionflow.voice.VoiceParser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

/**
 * Status UI layar catat/ubah transaksi. [voiceDraft] dan [ocrDraft] selalu
 * berupa DRAF yang harus dikonfirmasi pengguna sebelum diterapkan.
 */
data class AddTransactionUiState(
    val editMode: Boolean = false,
    val type: TransactionType = TransactionType.EXPENSE,
    val amountText: String = "",
    val selectedCategoryId: String = "",
    val selectedCategoryName: String = "",
    val name: String = "",
    val nameTouched: Boolean = false,
    val selectedAccountId: String = "",
    val selectedAccountName: String = "",
    val date: LocalDate = DateUtils.today(),
    val time: LocalTime = LocalTime.now(),
    val note: String = "",
    val tagsText: String = "",
    val attachments: List<String> = emptyList(),
    val splits: List<SplitPart> = emptyList(),
    val reimbursement: Boolean = false,
    val smartRuleSuggestion: String? = null,
    val duplicateWarning: Transaction? = null,
    val voiceHint: String? = null,
    val voiceDraft: VoiceDraft? = null,
    val ocrDraft: OcrDraft? = null,
    val loading: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val saved: Boolean = false,
)

/**
 * ViewModel catat/ubah transaksi. Menggabungkan input manual, input suara,
 * pindai struk (OCR), lampiran foto, pembagian pengeluaran (split), saran
 * kategori pintar, dan deteksi duplikat berbasis data nyata.
 */
@HiltViewModel
class AddTransactionViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val settingsRepository: SettingsRepository,
    private val currentUser: CurrentUser,
    private val ocrAnalyzer: ReceiptOcrAnalyzer,
    private val voiceController: VoiceInputController,
    val attachmentManager: AttachmentManager,
    private val notificationScheduler: NotificationScheduler,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val editId: String =
        savedStateHandle.get<String>(Routes.ARG_EDIT_ID).orEmpty()

    private val _state = MutableStateFlow(AddTransactionUiState())
    val state: StateFlow<AddTransactionUiState> = _state.asStateFlow()

    /** Transaksi asli saat mode ubah (untuk updateTransaction(old, new)). */
    private var oldTransaction: Transaction? = null

    /** Semua kategori aktif; versi di [AddTransactionUiState.categories] difilter per jenis. */
    private var allActiveCategories: List<Category> = emptyList()

    /** Aturan pintar terbaru (koleksi flow settingsRepository.smartRules). */
    private var smartRules: List<SmartRule> = emptyList()

    private var recognizer: SpeechRecognizer? = null

    /** Sumber entri yang benar-benar dipakai pengguna (MANUAL/VOICE/OCR). */
    private var sourceUsed: EntrySource = EntrySource.MANUAL

    /** Berkas lampiran yang diimpor pada sesi ini (boleh dihapus dari disk bila dibuang). */
    private val sessionImported = mutableSetOf<String>()

    init {
        val uid = currentUser.uid
        if (uid == null) {
            _state.update { it.copy(error = "Silakan login terlebih dahulu.") }
        } else {
            // Akun aktif -> state; akun pertama dipilih otomatis bila belum ada.
            viewModelScope.launch {
                accountRepository.observeAccounts(uid).collect { list ->
                    val active = list.filter { it.isActive }
                    _state.update { st ->
                        val first = active.firstOrNull()
                        if (st.selectedAccountId.isBlank() && first != null) {
                            st.copy(
                                accounts = active,
                                selectedAccountId = first.id,
                                selectedAccountName = first.name,
                            )
                        } else {
                            st.copy(accounts = active)
                        }
                    }
                }
            }
            // Kategori aktif -> state (difilter sesuai jenis transaksi saat ini).
            viewModelScope.launch {
                categoryRepository.observeCategories(uid).collect { list ->
                    allActiveCategories = list.filter { it.isActive }
                    _state.update { it.copy(categories = categoriesForType(it.type)) }
                }
            }
            // Aturan pintar untuk saran kategori.
            viewModelScope.launch {
                settingsRepository.smartRules.collect { rules -> smartRules = rules }
            }
            if (editId.isNotBlank()) {
                loadForEdit()
            }
        }
    }

    /** Kategori aktif yang cocok dengan jenis transaksi (TRANSFER tidak dipakai di layar ini). */
    private fun categoriesForType(type: TransactionType): List<Category> {
        val wanted = when (type) {
            TransactionType.INCOME -> CategoryType.INCOME
            else -> CategoryType.EXPENSE
        }
        return allActiveCategories.filter { it.type == wanted }
    }

    // ------------------------------------------------------------------ muat

    private fun loadForEdit() {
        val uid = currentUser.uid ?: return
        _state.update { it.copy(editMode = true, loading = true, error = null) }
        viewModelScope.launch {
            transactionRepository.getTransaction(uid, editId)
                .onSuccess { tx ->
                    when {
                        tx == null -> _state.update {
                            it.copy(loading = false, error = "Transaksi tidak ditemukan.")
                        }

                        tx.type == TransactionType.TRANSFER -> _state.update {
                            it.copy(
                                loading = false,
                                error = "Transfer tidak dapat diubah di layar ini.",
                            )
                        }

                        else -> {
                            oldTransaction = tx
                            _state.update {
                                it.copy(
                                    loading = false,
                                    type = tx.type,
                                    categories = categoriesForType(tx.type),
                                    amountText = if (tx.amount > 0) tx.amount.toString() else "",
                                    selectedCategoryId = tx.categoryId,
                                    selectedCategoryName = tx.categoryName,
                                    name = tx.name,
                                    selectedAccountId = tx.accountId,
                                    selectedAccountName = tx.accountName,
                                    date = tx.date,
                                    time = tx.time,
                                    note = tx.note,
                                    tagsText = tx.tags.joinToString(", "),
                                    attachments = tx.attachments,
                                    splits = tx.splits,
                                    reimbursement = tx.reimbursementStatus !=
                                        ReimbursementStatus.NONE,
                                )
                            }
                        }
                    }
                }
                .onFailure { message ->
                    _state.update { it.copy(loading = false, error = message) }
                }
        }
    }

    // ------------------------------------------------------------- perubahan

    fun onTypeChange(type: TransactionType) {
        _state.update {
            it.copy(
                type = type,
                categories = categoriesForType(type),
                selectedCategoryId = "",
                selectedCategoryName = "",
                splits = if (type == TransactionType.EXPENSE) it.splits else emptyList(),
                smartRuleSuggestion = null,
            )
        }
    }

    fun onAmountChange(value: String) {
        _state.update { it.copy(amountText = value) }
    }

    fun onCategorySelect(category: Category) {
        _state.update {
            it.copy(
                selectedCategoryId = category.id,
                selectedCategoryName = category.name,
                smartRuleSuggestion = null,
            )
        }
    }

    fun onNameChange(value: String) {
        _state.update { it.copy(name = value, nameTouched = true) }
        refreshSmartRuleSuggestion()
    }

    fun onAccountSelect(account: Account) {
        _state.update {
            it.copy(selectedAccountId = account.id, selectedAccountName = account.name)
        }
    }

    fun onDateChange(date: LocalDate) {
        _state.update { it.copy(date = date) }
    }

    fun onTimeChange(time: LocalTime) {
        _state.update { it.copy(time = time) }
    }

    fun onNoteChange(value: String) {
        _state.update { it.copy(note = value) }
        refreshSmartRuleSuggestion()
    }

    fun onTagsChange(value: String) {
        _state.update { it.copy(tagsText = value) }
    }

    fun onReimbursementChange(value: Boolean) {
        _state.update { it.copy(reimbursement = value) }
    }

    /** Saran kategori pintar dari nama + catatan (selamanya hanya saran). */
    private fun refreshSmartRuleSuggestion() {
        val s = _state.value
        val text = "${s.name} ${s.note}".trim()
        val rule = if (text.isBlank()) null
        else SmartRuleEngine.suggestCategory(text, smartRules)
        _state.update { it.copy(smartRuleSuggestion = rule?.categoryName) }
    }

    // --------------------------------------------------------------- pembagian

    fun addSplit(category: Category, amount: Long) {
        if (amount <= 0L) return
        _state.update {
            it.copy(splits = it.splits + SplitPart(category.id, category.name, amount))
        }
    }

    fun removeSplit(index: Int) {
        _state.update { st ->
            if (index in st.splits.indices) {
                st.copy(splits = st.splits.filterIndexed { i, _ -> i != index })
            } else {
                st
            }
        }
    }

    // --------------------------------------------------------------- lampiran

    fun addAttachment(fileName: String) {
        if (fileName.isBlank()) return
        sessionImported += fileName
        _state.update { it.copy(attachments = (it.attachments + fileName).distinct()) }
    }

    fun removeAttachment(fileName: String) {
        _state.update { it.copy(attachments = it.attachments - fileName) }
        // Hanya berkas yang diimpor pada sesi ini yang boleh dihapus dari disk;
        // milik transaksi asli dipertahankan agar data lama tetap utuh.
        if (fileName in sessionImported &&
            fileName !in (oldTransaction?.attachments ?: emptyList())
        ) {
            attachmentManager.delete(fileName)
            sessionImported.remove(fileName)
        }
    }

    // ------------------------------------------------------------------ suara

    /**
     * Mulai mendengarkan satu perintah suara (dipanggil setelah izin mikrofon
     * diberikan). Hasil parsing disimpan sebagai [AddTransactionUiState.voiceDraft]
     * dan baru diterapkan saat pengguna menekan "Gunakan".
     */
    fun startVoiceInput() {
        if (!voiceController.isAvailable) {
            _state.update { it.copy(error = "Input suara tidak tersedia di perangkat ini.") }
            return
        }
        destroyVoice()
        _state.update { it.copy(voiceHint = null, voiceDraft = null) }
        recognizer = voiceController.startListening(
            onPartial = { partial ->
                _state.update { it.copy(voiceHint = partial) }
            },
            onResult = { text ->
                val categoryNames = _state.value.categories.map { it.name }
                val draft = VoiceParser.parse(text, categoryNames)
                _state.update { it.copy(voiceDraft = draft, voiceHint = text) }
            },
            onError = { message ->
                _state.update { it.copy(voiceHint = null, error = message) }
            },
        )
    }

    /** Terapkan draf suara ke formulir (tombol "Gunakan"). */
    fun applyVoiceDraft(draft: VoiceDraft, applyDate: Boolean = true) {
        _state.update { st ->
            val newType = draft.type ?: st.type
            val typeChanged = newType != st.type
            st.copy(
                type = newType,
                categories = if (typeChanged) categoriesForType(newType) else st.categories,
                selectedCategoryId = if (typeChanged) "" else st.selectedCategoryId,
                selectedCategoryName = if (typeChanged) "" else st.selectedCategoryName,
                splits = if (newType == TransactionType.EXPENSE) st.splits else emptyList(),
                amountText = draft.amount?.toString() ?: st.amountText,
                name = draft.name.ifBlank { st.name },
                date = if (applyDate && draft.dateOffsetDays != 0L) {
                    DateUtils.today().plusDays(draft.dateOffsetDays)
                } else {
                    st.date
                },
                voiceDraft = null,
                voiceHint = null,
            )
        }
        sourceUsed = EntrySource.VOICE
    }

    /** Buang draf suara tanpa menerapkannya (tombol "Batal"). */
    fun dismissVoice() {
        _state.update { it.copy(voiceDraft = null, voiceHint = null) }
    }

    /** Hentikan & lepaskan recognizer (dipanggil saat layar ditinggalkan). */
    fun destroyVoice() {
        recognizer?.destroy()
        recognizer = null
    }

    override fun onCleared() {
        destroyVoice()
        super.onCleared()
    }

    // -------------------------------------------------------------------- OCR

    /**
     * Kenali teks struk dari bitmap (dipanggil layar setelah gambar dipilih),
     * lalu simpan draf OCR untuk dikonfirmasi pengguna.
     */
    fun recognizeOcr(bitmap: Bitmap) {
        viewModelScope.launch {
            try {
                val rawText = ocrAnalyzer.recognize(bitmap)
                val draft = ocrAnalyzer.parse(rawText, DateUtils.today())
                if (draft.merchant.isBlank() &&
                    draft.total == null &&
                    draft.candidateAmounts.isEmpty()
                ) {
                    _state.update {
                        it.copy(
                            error = "Tidak ada teks yang terbaca dari struk. " +
                                "Coba gambar yang lebih jelas.",
                        )
                    }
                } else {
                    _state.update { it.copy(ocrDraft = draft) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = "Gagal membaca struk. Coba lagi.") }
            }
        }
    }

    /** Terapkan draf OCR dengan nominal terpilih dari kandidat. */
    fun applyOcrDraft(amount: Long) {
        val draft = _state.value.ocrDraft ?: return
        _state.update { st ->
            // Struk selalu pengeluaran; reset pilihan yang tidak relevan bila pindah tab.
            val typeChanged = st.type != TransactionType.EXPENSE
            st.copy(
                type = TransactionType.EXPENSE,
                categories = if (typeChanged) {
                    categoriesForType(TransactionType.EXPENSE)
                } else {
                    st.categories
                },
                selectedCategoryId = if (typeChanged) "" else st.selectedCategoryId,
                selectedCategoryName = if (typeChanged) "" else st.selectedCategoryName,
                splits = if (typeChanged) emptyList() else st.splits,
                amountText = if (amount > 0L) amount.toString() else st.amountText,
                name = draft.merchant.ifBlank { st.name },
                date = draft.date ?: st.date,
                ocrDraft = null,
            )
        }
        sourceUsed = EntrySource.OCR
    }

    fun dismissOcr() {
        _state.update { it.copy(ocrDraft = null) }
    }

    // ---------------------------------------------------------------- simpan

    fun save(force: Boolean = false) {
        val s = _state.value
        if (s.saving || s.saved) return
        val uid = currentUser.uid ?: run {
            _state.update { it.copy(error = "Silakan login terlebih dahulu.") }
            return
        }

        val amount = CurrencyUtils.parseAmount(s.amountText)
        if (amount == null || amount <= 0L) {
            _state.update { it.copy(error = "Nominal wajib diisi dengan angka lebih dari 0") }
            return
        }
        // Sumber pemasukan / tujuan pengeluaran WAJIB diisi (syarat addendum A).
        if (s.name.isBlank()) {
            _state.update {
                it.copy(
                    error = if (s.type == TransactionType.INCOME) {
                        "Isi sumber pemasukan terlebih dahulu"
                    } else {
                        "Isi tujuan pengeluaran terlebih dahulu"
                    },
                    nameTouched = true,
                )
            }
            return
        }
        if (s.name.length > 100) {
            _state.update { it.copy(error = "Nama sumber/tujuan maksimal 100 karakter") }
            return
        }
        if (s.selectedAccountId.isBlank()) {
            _state.update { it.copy(error = "Pilih akun terlebih dahulu.") }
            return
        }
        if (s.selectedCategoryId.isBlank()) {
            _state.update { it.copy(error = "Pilih kategori terlebih dahulu.") }
            return
        }
        if (s.splits.isNotEmpty() && s.splits.sumOf { it.amount } != amount) {
            _state.update { it.copy(error = "Jumlah pembagian harus sama dengan nominal") }
            return
        }

        val tx = Transaction(
            id = if (s.editMode) editId else "",
            ownerId = uid,
            type = s.type,
            direction = null,
            amount = amount,
            categoryId = s.selectedCategoryId,
            categoryName = s.selectedCategoryName,
            name = s.name.trim(),
            accountId = s.selectedAccountId,
            accountName = s.selectedAccountName,
            date = s.date,
            time = s.time,
            note = s.note.trim(),
            tags = s.tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() },
            attachments = s.attachments,
            splits = if (s.type == TransactionType.EXPENSE) s.splits else emptyList(),
            reimbursementStatus = if (s.reimbursement) {
                ReimbursementStatus.PENDING
            } else {
                ReimbursementStatus.NONE
            },
            reimbursedAmount = oldTransaction?.reimbursedAmount ?: 0L,
            source = sourceUsed,
            createdAt = oldTransaction?.createdAt ?: 0L,
            updatedAt = System.currentTimeMillis(),
        )

        viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null) }

            // Deteksi duplikat hanya bila belum dipaksa lewat konfirmasi.
            if (!force) {
                try {
                    val windowHours = settingsRepository.settings
                        .first().duplicateWindowHours
                    val duplicate = transactionRepository
                        .findPossibleDuplicate(uid, tx, windowHours)
                    if (duplicate != null) {
                        _state.update {
                            it.copy(saving = false, duplicateWarning = duplicate)
                        }
                        return@launch
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Deteksi duplikat tidak boleh menggagalkan penyimpanan.
                }
            }
            _state.update { it.copy(duplicateWarning = null) }

            val result = if (s.editMode) {
                val old = oldTransaction
                if (old == null) {
                    AppResult.failure("Data transaksi asli tidak ditemukan.")
                } else {
                    transactionRepository.updateTransaction(uid, old, tx)
                }
            } else {
                transactionRepository.addTransaction(uid, tx)
            }

            result
                .onSuccess {
                    notificationScheduler.scheduleBudgetCheck()
                    notificationScheduler.scheduleLowBalanceCheck()
                    _state.update { st -> st.copy(saving = false, saved = true) }
                }
                .onFailure { message ->
                    _state.update { st -> st.copy(saving = false, error = message) }
                }
        }
    }

    /** Tutup dialog peringatan duplikat tanpa menyimpan. */
    fun dismissDuplicate() {
        _state.update { it.copy(duplicateWarning = null) }
    }

    /** Tandai pesan galat sudah tampil (setelah snackbar ditutup). */
    fun onErrorShown() {
        _state.update { it.copy(error = null) }
    }
}
