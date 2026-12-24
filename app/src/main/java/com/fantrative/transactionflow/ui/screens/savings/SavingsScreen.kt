package com.fantrative.transactionflow.ui.screens.savings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.engine.SavingsProgressCalculator
import com.fantrative.transactionflow.domain.model.SavingsGoal
import com.fantrative.transactionflow.domain.repository.SavingsGoalRepository
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.EmptyState
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.LoadingListSkeleton
import com.fantrative.transactionflow.ui.components.StatusChip
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.theme.IncomeGreenLight
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** State UI layar daftar target tabungan. */
data class SavingsUiState(
    val goals: List<SavingsGoal> = emptyList(),
    val loading: Boolean = true,
    val notLoggedIn: Boolean = false,
)

/** ViewModel daftar target tabungan (murni observasi Firestore). */
@HiltViewModel
class SavingsViewModel @Inject constructor(
    savingsGoalRepository: SavingsGoalRepository,
    currentUser: CurrentUser,
) : ViewModel() {

    private val uid: String? = currentUser.uid

    private val goalsFlow: Flow<List<SavingsGoal>> =
        uid?.let { savingsGoalRepository.observeGoals(it) } ?: flowOf(emptyList())

    val uiState: StateFlow<SavingsUiState> = goalsFlow
        .map { goals ->
            SavingsUiState(
                loading = false,
                notLoggedIn = uid == null,
                goals = goals.filter { it.isActive },
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SavingsUiState(loading = true),
        )
}

/**
 * Layar daftar target tabungan: progres tiap target, tanggal target, dan
 * penanda tercapai. Menekan kartu membuka detail target.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavingsScreen(
    navController: NavHostController,
    viewModel: SavingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Target Tabungan") },
            actions = {
                IconButton(onClick = {
                    navController.navigate(Routes.savingsEdit()) { launchSingleTop = true }
                }) {
                    Icon(Icons.Filled.Add, contentDescription = "Tambah Target Tabungan")
                }
            },
            // Inset status bar sudah dikonsumsi scaffold utama.
            windowInsets = WindowInsets(0, 0, 0, 0),
        )

        when {
            uiState.notLoggedIn -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                ErrorState(message = "Silakan login terlebih dahulu.")
            }

            uiState.loading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 8.dp),
            ) {
                LoadingListSkeleton(itemCount = 4)
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "info") { SavingsPlanningNote() }
                if (uiState.goals.isEmpty()) {
                    item(key = "empty") {
                        EmptyState(
                            title = "Belum ada target tabungan",
                            subtitle = "Tetapkan target agar nabunganmu lebih terarah",
                        )
                    }
                } else {
                    items(uiState.goals, key = { it.id }) { goal ->
                        SavingsGoalItem(
                            goal = goal,
                            onClick = {
                                navController.navigate(Routes.savingsDetail(goal.id))
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Info penting: target tabungan hanyalah perencanaan — saldo akun tidak
 * berubah otomatis sampai pengguna mencatat transfer nyata.
 */
@Composable
private fun SavingsPlanningNote() {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "Target tabungan adalah rencana — saldo hanya berkurang " +
                    "bila kamu mencatat perpindahan uang sungguhan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Kartu satu target tabungan dengan progres dan tanggal target. */
@Composable
private fun SavingsGoalItem(
    goal: SavingsGoal,
    onClick: () -> Unit,
) {
    val percent = SavingsProgressCalculator.progressPercent(goal)
    TFCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = goal.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (goal.isCompleted) StatusChip(label = "Tercapai", positive = true)
        }

        LinearProgressIndicator(
            progress = { percent / 100f },
            color = if (percent >= 100) IncomeGreenLight else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp),
        )

        Text(
            text = "${CurrencyUtils.formatRupiah(goal.savedAmount)} / " +
                CurrencyUtils.formatRupiah(goal.targetAmount),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )

        goal.targetDate?.let { date ->
            Text(
                text = "Target: ${DateUtils.formatForDisplay(date)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
