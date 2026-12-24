package com.fantrative.transactionflow.ui.screens.transaction

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.data.repository.AttachmentManager
import com.fantrative.transactionflow.data.work.NotificationScheduler
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransferDirection
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.fantrative.transactionflow.domain.repository.TransactionRepository
import com.fantrative.transactionflow.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Status UI layar detail transaksi. */
data class TransactionDetailUiState(
    val transaction: Transaction? = null,
    /** Pasangan transfer (entri lawan) bila transaksi berjenis transfer. */
    val counterpart: Transaction? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val deleted: Boolean = false,
    val hideBalance: Boolean = false,
)

/**
 * ViewModel detail transaksi: memuat satu transaksi (beserta pasangan
 * transfer bila ada) dan menghapusnya — transfer dihapus berpasangan.
 */
@HiltViewModel
class TransactionDetailViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val currentUser: CurrentUser,
    val attachmentManager: AttachmentManager,
    private val notificationScheduler: NotificationScheduler,
    settingsRepository: SettingsRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val transactionId: String =
        savedStateHandle.get<String>(Routes.ARG_TRANSACTION_ID).orEmpty()

    private val _state = MutableStateFlow(TransactionDetailUiState())
    val state: StateFlow<TransactionDetailUiState> = _state.asStateFlow()

    init {
        // Pengaturan sembunyikan saldo (dipakai AmountText).
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _state.update { it.copy(hideBalance = settings.hideBalance) }
            }
        }
        load()
    }

    /** Muat transaksi (dan pasangan transfer bila diperlukan). */
    fun load() {
        val uid = currentUser.uid ?: run {
            _state.update {
                it.copy(loading = false, error = "Silakan login terlebih dahulu.")
            }
            return
        }
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            transactionRepository.getTransaction(uid, transactionId)
                .onSuccess { tx ->
                    when {
                        tx == null -> _state.update {
                            it.copy(loading = false, error = "Transaksi tidak ditemukan.")
                        }

                        tx.type == TransactionType.TRANSFER -> {
                            transactionRepository.findTransferCounterpart(uid, tx)
                                .onSuccess { counterpart ->
                                    _state.update {
                                        it.copy(
                                            loading = false,
                                            transaction = tx,
                                            counterpart = counterpart,
                                        )
                                    }
                                }
                                .onFailure { message ->
                                    _state.update {
                                        it.copy(
                                            loading = false,
                                            transaction = tx,
                                            error = message,
                                        )
                                    }
                                }
                        }

                        else -> _state.update {
                            it.copy(loading = false, transaction = tx)
                        }
                    }
                }
                .onFailure { message ->
                    _state.update { it.copy(loading = false, error = message) }
                }
        }
    }

    /**
     * Hapus transaksi. Transfer dihapus berpasangan (OUT + IN) secara atomik;
     * bila pasangan tidak ditemukan, mundur ke penghapusan satu entri agar
     * saldo tetap kembali.
     */
    fun delete() {
        if (_state.value.deleted) return
        val uid = currentUser.uid ?: run {
            _state.update { it.copy(error = "Silakan login terlebih dahulu.") }
            return
        }
        val tx = _state.value.transaction ?: return

        viewModelScope.launch {
            val result = if (tx.type == TransactionType.TRANSFER) {
                val counterpart = _state.value.counterpart
                if (counterpart != null && tx.direction != null) {
                    val (outTx, inTx) =
                        if (tx.direction == TransferDirection.OUT) {
                            tx to counterpart
                        } else {
                            counterpart to tx
                        }
                    transactionRepository.deleteTransfer(uid, outTx, inTx)
                } else {
                    transactionRepository.deleteTransaction(uid, tx)
                }
            } else {
                transactionRepository.deleteTransaction(uid, tx)
            }

            result
                .onSuccess {
                    notificationScheduler.scheduleBudgetCheck()
                    _state.update { it.copy(deleted = true) }
                }
                .onFailure { message ->
                    _state.update { it.copy(error = message) }
                }
        }
    }

    /** Tandai pesan galat sudah tampil (setelah snackbar ditutup). */
    fun onErrorShown() {
        _state.update { it.copy(error = null) }
    }
}
