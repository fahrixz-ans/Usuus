package com.fantrative.transactionflow.ui.screens.transaction

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.ui.components.AmountField
import com.fantrative.transactionflow.ui.components.DatePickerField
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.TFTextField
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Layar transfer antar akun: pilih akun asal & tujuan (harus berbeda),
 * nominal, tanggal, dan catatan. Transfer tidak dihitung sebagai pemasukan
 * atau pengeluaran.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferScreen(navController: NavHostController) {
    val viewModel: TransferViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    // Error snackbar
    LaunchedEffect(state.error) {
        state.error?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onErrorShown()
        }
    }

    // Sukses -> snackbar singkat "Transfer berhasil dicatat" lalu kembali.
    LaunchedEffect(state.saved) {
        if (state.saved) {
            withTimeoutOrNull(1200L) {
                snackbarHostState.showSnackbar(
                    message = "Transfer berhasil dicatat",
                    duration = SnackbarDuration.Indefinite,
                )
            }
            navController.popBackStack()
        }
    }

    val fromName = state.accounts
        .firstOrNull { it.id == state.fromAccountId }?.name.orEmpty()
    val toName = state.accounts
        .firstOrNull { it.id == state.toAccountId }?.name.orEmpty()
    val parsedAmount = CurrencyUtils.parseAmount(state.amountText)
    val sameAccount = state.fromAccountId.isNotBlank() &&
        state.fromAccountId == state.toAccountId
    val canSave = !state.saving &&
        !sameAccount &&
        state.fromAccountId.isNotBlank() &&
        state.toAccountId.isNotBlank() &&
        parsedAmount != null &&
        parsedAmount > 0

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Transfer Antar Akun") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Info: transfer bukan pemasukan/pengeluaran.
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium,
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Transfer antar akun tidak dihitung sebagai " +
                            "pemasukan atau pengeluaran.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            AccountDropdownField(
                label = "Dari Akun",
                accounts = state.accounts,
                selectedName = fromName,
                onSelect = viewModel::onFromAccountSelect,
            )

            AccountDropdownField(
                label = "Ke Akun",
                accounts = state.accounts,
                selectedName = toName,
                onSelect = viewModel::onToAccountSelect,
                isError = sameAccount,
                supportingText = if (sameAccount) {
                    "Akun asal dan tujuan tidak boleh sama"
                } else {
                    null
                },
            )

            AmountField(
                value = state.amountText,
                onValueChange = viewModel::onAmountChange,
                isError = parsedAmount == null && state.amountText.isNotBlank(),
                supportingText = when {
                    parsedAmount != null -> CurrencyUtils.formatRupiah(parsedAmount)
                    state.amountText.isNotBlank() -> "Nominal belum valid — harus angka lebih dari 0."
                    else -> "Ketik nominal dengan keyboard angka."
                },
            )

            DatePickerField(
                label = "Tanggal",
                value = state.date,
                onValueChange = viewModel::onDateChange,
            )

            TFTextField(
                label = "Catatan (opsional)",
                value = state.note,
                onValueChange = viewModel::onNoteChange,
                singleLine = false,
            )

            PrimaryButton(
                text = if (state.saving) "Mengirim…" else "Kirim Transfer",
                onClick = viewModel::save,
                enabled = canSave,
            )
        }
    }
}
