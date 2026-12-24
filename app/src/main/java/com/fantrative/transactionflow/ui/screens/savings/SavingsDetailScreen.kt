package com.fantrative.transactionflow.ui.screens.savings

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.domain.engine.SavingsProgressCalculator
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.SavingsContribution
import com.fantrative.transactionflow.domain.model.SavingsGoal
import com.fantrative.transactionflow.ui.components.AmountText
import com.fantrative.transactionflow.ui.components.ConfirmDialog
import com.fantrative.transactionflow.ui.components.EmptyState
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.LoadingListSkeleton
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.SectionTitle
import com.fantrative.transactionflow.ui.components.StatusChip
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.components.TFTextField
import com.fantrative.transactionflow.ui.theme.IncomeGreenLight

/**
 * Layar detail target tabungan: header progres besar, tombol tambah
 * kontribusi (dengan opsi mencatat transfer nyata ke akun), riwayat
 * kontribusi, dan hapus target.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavingsDetailScreen(
    navController: NavHostController,
    goalId: String,
    viewModel: SavingsDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showAddDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.message) {
        uiState.message?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onMessageShown()
        }
    }
    LaunchedEffect(uiState.deleted) {
        if (uiState.deleted) navController.popBackStack()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = uiState.goal?.name ?: "Detail Target Tabungan",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Hapus Target Tabungan")
                    }
                },
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
        },
    ) { padding ->
        val goal = uiState.goal
        when {
            uiState.notLoggedIn -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                ErrorState(message = "Silakan login terlebih dahulu.")
            }

            uiState.loading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(top = 8.dp),
            ) {
                LoadingListSkeleton(itemCount = 5)
            }

            goal == null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                ErrorState(message = "Target tabungan tidak ditemukan.")
            }

            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "header") { SavingsDetailHeader(goal = goal) }
                item(key = "add_button") {
                    PrimaryButton(
                        text = "Tambah Kontribusi",
                        onClick = { showAddDialog = true },
                    )
                }
                item(key = "history_title") {
                    SectionTitle(title = "Riwayat Kontribusi")
                }
                if (uiState.contributions.isEmpty()) {
                    item(key = "empty_history") {
                        EmptyState(
                            title = "Belum ada kontribusi",
                            subtitle = "Catat kontribusi pertamamu menuju target ini",
                        )
                    }
                } else {
                    items(uiState.contributions, key = { it.id }) { contribution ->
                        ContributionItem(contribution = contribution)
                    }
                }
            }
        }
    }

    if (showAddDialog && uiState.goal != null) {
        AddContributionDialog(
            accounts = uiState.accounts,
            onDismiss = { showAddDialog = false },
            onConfirm = { amount, note, alsoTransfer, accountId ->
                viewModel.addContribution(
                    amount = amount,
                    note = note,
                    alsoRecordTransfer = alsoTransfer,
                    transferToAccountId = accountId,
                )
                showAddDialog = false
            },
        )
    }

    val goalForDelete = uiState.goal
    if (showDeleteDialog && goalForDelete != null) {
        ConfirmDialog(
            title = "Hapus Target Tabungan?",
            message = "Target tabungan ${goalForDelete.name} akan dihapus.",
            onConfirm = {
                viewModel.deleteGoal()
                showDeleteDialog = false
            },
            onDismiss = { showDeleteDialog = false },
        )
    }
}

/** Header target: persentase besar, progres, terkumpul, tersisa, tanggal. */
@Composable
private fun SavingsDetailHeader(goal: SavingsGoal) {
    val percent = SavingsProgressCalculator.progressPercent(goal)
    val remaining = SavingsProgressCalculator.remaining(goal)
    TFCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = goal.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (goal.isCompleted) StatusChip(label = "Tercapai", positive = true)
        }

        Text(
            text = "$percent%",
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (percent >= 100) IncomeGreenLight else MaterialTheme.colorScheme.primary,
        )

        LinearProgressIndicator(
            progress = { percent / 100f },
            color = if (percent >= 100) IncomeGreenLight else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Terkumpul",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "${CurrencyUtils.formatRupiah(goal.savedAmount)} / " +
                    CurrencyUtils.formatRupiah(goal.targetAmount),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Tersisa",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = CurrencyUtils.formatRupiah(remaining),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        goal.targetDate?.let { date ->
            Text(
                text = "Tanggal target: ${DateUtils.formatForDisplay(date)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Satu baris riwayat kontribusi: tanggal, catatan, dan nominal hijau. */
@Composable
private fun ContributionItem(contribution: SavingsContribution) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = DateUtils.formatForDisplay(contribution.date),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            if (contribution.note.isNotBlank()) {
                Text(
                    text = contribution.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        AmountText(amount = contribution.amount, isIncome = true)
    }
}

/**
 * Dialog tambah kontribusi: nominal, catatan, dan saklar "catat juga sebagai
 * transfer nyata" — bila aktif, pilih akun tujuan transfer.
 */
@Composable
private fun AddContributionDialog(
    accounts: List<Account>,
    onDismiss: () -> Unit,
    onConfirm: (amount: Long, note: String, alsoTransfer: Boolean, accountId: String?) -> Unit,
) {
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var alsoTransfer by remember { mutableStateOf(false) }
    var selectedAccountId by remember { mutableStateOf<String?>(null) }

    val parsedAmount = CurrencyUtils.parseAmount(amountText)
    val amountValid = parsedAmount != null && parsedAmount > 0
    val accountValid = !alsoTransfer || selectedAccountId != null
    val canSave = amountValid && accountValid

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Kontribusi") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TFTextField(
                    label = "Nominal (Rp)",
                    value = amountText,
                    onValueChange = { amountText = it },
                    keyboardType = KeyboardType.Number,
                    isError = !amountValid && amountText.isNotBlank(),
                    supportingText = when {
                        parsedAmount != null -> CurrencyUtils.formatRupiah(parsedAmount)
                        amountText.isNotBlank() -> "Nominal belum valid."
                        else -> null
                    },
                )
                TFTextField(
                    label = "Catatan (opsional)",
                    value = note,
                    onValueChange = { note = it },
                    singleLine = false,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Switch(
                        checked = alsoTransfer,
                        onCheckedChange = {
                            alsoTransfer = it
                            if (!it) selectedAccountId = null
                        },
                    )
                    Text(
                        text = "Catat juga sebagai transfer nyata ke akun",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (alsoTransfer) {
                    if (accounts.isEmpty()) {
                        Text(
                            text = "Belum ada akun aktif sebagai tujuan transfer. " +
                                "Tambahkan akun terlebih dahulu di menu Akun.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    } else {
                        AccountDropdown(
                            accounts = accounts,
                            selectedAccountId = selectedAccountId,
                            onSelect = { selectedAccountId = it },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val amount = parsedAmount
                    if (amount != null && canSave) {
                        onConfirm(amount, note.trim(), alsoTransfer, selectedAccountId)
                    }
                },
                enabled = canSave,
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
        shape = MaterialTheme.shapes.large,
    )
}

/** Dropdown pilih akun tujuan transfer. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountDropdown(
    accounts: List<Account>,
    selectedAccountId: String?,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = accounts.firstOrNull { it.id == selectedAccountId }?.name
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
    ) {
        OutlinedTextField(
            value = selectedName ?: "Pilih akun",
            onValueChange = {},
            readOnly = true,
            label = { Text("Akun Tujuan") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
            shape = MaterialTheme.shapes.medium,
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            accounts.forEach { account ->
                DropdownMenuItem(
                    text = { Text(account.name) },
                    onClick = {
                        onSelect(account.id)
                        expanded = false
                    },
                )
            }
        }
    }
}
