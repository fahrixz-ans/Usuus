package com.fantrative.transactionflow.ui.screens.savings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.SavingsContribution
import com.fantrative.transactionflow.domain.model.SavingsGoal
import com.fantrative.transactionflow.domain.repository.AccountRepository
import com.fantrative.transactionflow.domain.repository.SavingsGoalRepository
import com.fantrative.transactionflow.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** State UI detail target tabungan. */
data class SavingsDetailUiState(
    val goal: SavingsGoal? = null,
    val contributions: List<SavingsContribution> = emptyList(),
    /** Akun aktif sebagai tujuan transfer saat menambah kontribusi. */
    val accounts: List<Account> = emptyList(),
    val loading: Boolean = true,
    val notLoggedIn: Boolean = false,
    val message: String? = null,
    /** true setelah goal terhapus — layar kembali ke daftar. */
    val deleted: Boolean = false,
)

/**
 * ViewModel detail target tabungan: menggabungkan goal (observeGoals),
 * riwayat kontribusi (observeContributions), dan akun aktif untuk opsi
 * "catat juga sebagai transfer nyata".
 */
@HiltViewModel
class SavingsDetailViewModel @Inject constructor(
    private val savingsGoalRepository: SavingsGoalRepository,
    accountRepository: AccountRepository,
    savedStateHandle: SavedStateHandle,
    currentUser: CurrentUser,
) : ViewModel() {

    private val goalId: String =
        savedStateHandle.get<String>(Routes.ARG_GOAL_ID).orEmpty()
    private val uid: String? = currentUser.uid
    private val _state = MutableStateFlow(SavingsDetailUiState())

    private val goalFlow: Flow<SavingsGoal?> = uid?.let {
        savingsGoalRepository.observeGoals(it).map { goals ->
            goals.firstOrNull { goal -> goal.id == goalId }
        }
    } ?: flowOf(null)

    private val contributionsFlow: Flow<List<SavingsContribution>> =
        if (uid != null && goalId.isNotBlank()) {
            savingsGoalRepository.observeContributions(uid, goalId)
        } else {
            flowOf(emptyList())
        }

    private val accountsFlow: Flow<List<Account>> = uid?.let {
        accountRepository.observeAccounts(it)
    } ?: flowOf(emptyList())

    val uiState: StateFlow<SavingsDetailUiState> = combine(
        _state,
        goalFlow,
        contributionsFlow,
        accountsFlow,
    ) { state, goal, contributions, accounts ->
        state.copy(
            loading = false,
            notLoggedIn = uid == null,
            goal = goal,
            // Terbaru dulu: tanggal lalu waktu dibuat.
            contributions = contributions.sortedWith(
                compareByDescending<SavingsContribution> { it.date }
                    .thenByDescending { it.createdAt }
            ),
            accounts = accounts.filter { it.isActive },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SavingsDetailUiState(loading = true),
    )

    /**
     * Tambah kontribusi. Bila [alsoRecordTransfer] dipilih, transfer nyata
     * ke akun tujuan juga dicatat oleh repository.
     */
    fun addContribution(
        amount: Long,
        note: String,
        alsoRecordTransfer: Boolean,
        transferToAccountId: String?,
    ) {
        val uid = this.uid ?: return
        if (goalId.isBlank()) return
        if (amount <= 0L) {
            _state.update { it.copy(message = "Nominal kontribusi harus lebih dari 0.") }
            return
        }
        if (alsoRecordTransfer && transferToAccountId.isNullOrBlank()) {
            _state.update { it.copy(message = "Pilih akun tujuan transfer.") }
            return
        }
        viewModelScope.launch {
            val result = savingsGoalRepository.addContribution(
                uid = uid,
                goalId = goalId,
                amount = amount,
                note = note,
                alsoRecordTransfer = alsoRecordTransfer,
                transferToAccountId = if (alsoRecordTransfer) transferToAccountId else null,
            )
            when (result) {
                is AppResult.Success<*> ->
                    _state.update { it.copy(message = "Kontribusi ditambahkan") }
                is AppResult.Failure ->
                    _state.update { it.copy(message = result.message) }
            }
        }
    }

    /** Hapus target tabungan (setelah konfirmasi pengguna). */
    fun deleteGoal() {
        val uid = this.uid ?: return
        if (goalId.isBlank()) return
        viewModelScope.launch {
            when (val result = savingsGoalRepository.deleteGoal(uid, goalId)) {
                is AppResult.Success<*> -> _state.update { it.copy(deleted = true) }
                is AppResult.Failure -> _state.update { it.copy(message = result.message) }
            }
        }
    }

    /** Snackbar sudah terbaca pengguna. */
    fun onMessageShown() {
        _state.update { it.copy(message = null) }
    }
}
