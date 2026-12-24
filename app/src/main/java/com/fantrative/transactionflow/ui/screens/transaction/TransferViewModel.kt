package com.fantrative.transactionflow.ui.screens.transaction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.data.work.NotificationScheduler
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.repository.AccountRepository
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

/** Status UI layar transfer antar akun. */
data class TransferUiState(
    val accounts: List<Account> = emptyList(),
    val fromAccountId: String = "",
    val toAccountId: String = "",
    val amountText: String = "",
    val date: LocalDate = DateUtils.today(),
    val note: String = "",
    val saving: Boolean = false,
    val error: String? = null,
    val saved: Boolean = false,
)

/**
 * ViewModel transfer antar akun. Transfer membuat DUA entri terhubung
 * (OUT + IN) dalam satu batch atomik dan tidak pernah dihitung sebagai
 * pemasukan atau pengeluaran.
 */
@HiltViewModel
class TransferViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val currentUser: CurrentUser,
    private val notificationScheduler: NotificationScheduler,
) : ViewModel() {

    private val _state = MutableStateFlow(TransferUiState())
    val state: StateFlow<TransferUiState> = _state.asStateFlow()

    init {
        val uid = currentUser.uid
        if (uid == null) {
            _state.update { it.copy(error = "Silakan login terlebih dahulu.") }
        } else {
            // Akun aktif -> state.
            viewModelScope.launch {
                accountRepository.observeAccounts(uid).collect { list ->
                    _state.update { it.copy(accounts = list.filter { account -> account.isActive }) }
                }
            }
        }
    }

    fun onFromAccountSelect(account: Account) {
        _state.update { it.copy(fromAccountId = account.id) }
    }

    fun onToAccountSelect(account: Account) {
        _state.update { it.copy(toAccountId = account.id) }
    }

    fun onAmountChange(value: String) {
        _state.update { it.copy(amountText = value) }
    }

    fun onDateChange(date: LocalDate) {
        _state.update { it.copy(date = date) }
    }

    fun onNoteChange(value: String) {
        _state.update { it.copy(note = value) }
    }

    /** Simpan transfer; validasi akun & nominal lebih dulu. */
    fun save() {
        val s = _state.value
        if (s.saving || s.saved) return
        val uid = currentUser.uid ?: run {
            _state.update { it.copy(error = "Silakan login terlebih dahulu.") }
            return
        }

        if (s.fromAccountId.isBlank() || s.toAccountId.isBlank()) {
            _state.update { it.copy(error = "Pilih akun asal dan akun tujuan terlebih dahulu.") }
            return
        }
        if (s.fromAccountId == s.toAccountId) {
            _state.update { it.copy(error = "Akun asal dan tujuan tidak boleh sama") }
            return
        }
        val amount = CurrencyUtils.parseAmount(s.amountText)
        if (amount == null || amount <= 0L) {
            _state.update { it.copy(error = "Nominal harus lebih dari 0") }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null) }
            transactionRepository.addTransfer(
                uid = uid,
                fromAccountId = s.fromAccountId,
                toAccountId = s.toAccountId,
                amount = amount,
                date = s.date,
                time = DateUtils.now().toLocalTime(),
                note = s.note.trim(),
            )
                .onSuccess {
                    notificationScheduler.scheduleLowBalanceCheck()
                    _state.update { it.copy(saving = false, saved = true) }
                }
                .onFailure { message ->
                    _state.update { it.copy(saving = false, error = message) }
                }
        }
    }

    /** Tandai pesan galat sudah tampil (setelah snackbar ditutup). */
    fun onErrorShown() {
        _state.update { it.copy(error = null) }
    }
}
