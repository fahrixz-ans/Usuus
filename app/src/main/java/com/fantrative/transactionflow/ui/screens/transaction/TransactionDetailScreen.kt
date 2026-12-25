package com.fantrative.transactionflow.ui.screens.transaction

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.domain.model.EntrySource
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransferDirection
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.AmountText
import com.fantrative.transactionflow.ui.components.CategoryChip
import com.fantrative.transactionflow.ui.components.ConfirmDialog
import com.fantrative.transactionflow.ui.components.EmptyState
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.SecondaryButton
import com.fantrative.transactionflow.ui.components.StatusChip
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.theme.ExpenseRedLight
import com.fantrative.transactionflow.ui.theme.IncomeGreenLight
import com.fantrative.transactionflow.ui.theme.NeutralBlueGray

/** Label ramah untuk sumber input transaksi. */
private fun EntrySource.label(): String = when (this) {
    EntrySource.MANUAL -> "Input manual"
    EntrySource.VOICE -> "Input suara"
    EntrySource.OCR -> "Scan struk"
    EntrySource.RECURRING -> "Transaksi berulang"
    EntrySource.TEMPLATE -> "Template"
    EntrySource.SMART_RULE -> "Aturan pintar"
    EntrySource.ADJUSTMENT -> "Penyesuaian"
    EntrySource.IMPORT -> "Impor e-statement"
}

/**
 * Layar detail satu transaksi: ikon & nominal besar, kategori, akun (kedua
 * sisi bila transfer), tanggal-waktu, catatan, tag, sumber input, dan
 * lampiran; tombol Ubah & Hapus (transfer dihapus berpasangan).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailScreen(
    navController: NavHostController,
    transactionId: String,
) {
    val viewModel: TransactionDetailViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showDeleteDialog by remember { mutableStateOf(false) }

    // Error snackbar
    LaunchedEffect(state.error) {
        state.error?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onErrorShown()
        }
    }

    // Terhapus -> kembali ke layar sebelumnya.
    LaunchedEffect(state.deleted) {
        if (state.deleted) navController.popBackStack()
    }

    val tx = state.transaction

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Detail Transaksi") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        when {
            state.loading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            tx == null && state.error != null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                ErrorState(
                    message = state.error ?: "Transaksi tidak ditemukan.",
                    onRetry = viewModel::load,
                )
            }

            tx == null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                EmptyState(
                    title = "Transaksi tidak ditemukan",
                    subtitle = "Transaksi mungkin sudah dihapus atau bukan milik Anda.",
                )
            }

            else -> TransactionDetailContent(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                transaction = tx,
                counterpart = state.counterpart,
                hideBalance = state.hideBalance,
                resolveAttachment = viewModel.attachmentManager::resolveUri,
                onEdit = {
                    navController.navigate(Routes.addTransaction(editId = transactionId))
                },
                onDelete = { showDeleteDialog = true },
            )
        }
    }

    if (showDeleteDialog) {
        ConfirmDialog(
            title = "Hapus Transaksi?",
            message = "Tindakan ini tidak dapat dibatalkan.",
            confirmLabel = "Hapus",
            dismissLabel = "Batal",
            onConfirm = {
                showDeleteDialog = false
                viewModel.delete()
            },
            onDismiss = { showDeleteDialog = false },
        )
    }
}

@Composable
private fun TransactionDetailContent(
    modifier: Modifier = Modifier,
    transaction: Transaction,
    counterpart: Transaction?,
    hideBalance: Boolean,
    resolveAttachment: (String) -> Uri?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TFCard(modifier = Modifier.fillMaxWidth()) {
            // Ikon besar & warna sesuai jenis transaksi.
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val (icon, tint) = when (transaction.type) {
                    TransactionType.INCOME -> Icons.Filled.ArrowDownward to IncomeGreenLight
                    TransactionType.EXPENSE -> Icons.Filled.ArrowUpward to ExpenseRedLight
                    TransactionType.TRANSFER -> Icons.Filled.SwapHoriz to NeutralBlueGray
                }
                Surface(
                    color = tint.copy(alpha = 0.12f),
                    shape = CircleShape,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier
                            .padding(20.dp)
                            .size(36.dp),
                    )
                }
                AmountText(
                    amount = transaction.amount,
                    isIncome = when (transaction.type) {
                        TransactionType.INCOME -> true
                        TransactionType.EXPENSE -> false
                        TransactionType.TRANSFER -> null
                    },
                    hidden = hideBalance,
                    style = MaterialTheme.typography.headlineMedium,
                )
                when (transaction.type) {
                    TransactionType.INCOME -> StatusChip(label = "Pemasukan", positive = true)
                    TransactionType.EXPENSE -> StatusChip(label = "Pengeluaran", positive = false)
                    // Transfer: cukup teks abu-abu, bukan chip berwarna.
                    TransactionType.TRANSFER -> Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SwapHoriz,
                            contentDescription = null,
                            tint = NeutralBlueGray,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Transfer",
                            color = NeutralBlueGray,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                if (transaction.name.isNotBlank()) {
                    Text(
                        text = transaction.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            // Kategori.
            if (transaction.categoryName.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Kategori",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    CategoryChip(
                        name = transaction.categoryName,
                        colorHex = "#4F46E5",
                        selected = false,
                        onClick = null,
                    )
                }
            }

            // Akun (kedua sisi untuk transfer).
            val accountValue = if (transaction.type == TransactionType.TRANSFER) {
                val fromName = if (transaction.direction == TransferDirection.IN) {
                    counterpart?.accountName ?: transaction.counterAccountName
                } else {
                    transaction.accountName
                }
                val toName = if (transaction.direction == TransferDirection.OUT) {
                    counterpart?.accountName ?: transaction.counterAccountName
                } else {
                    transaction.accountName
                }
                "Dari: $fromName → Ke: $toName"
            } else {
                transaction.accountName
            }
            DetailRow(label = "Akun", value = accountValue)

            DetailRow(
                label = "Waktu",
                value = DateUtils.formatDateTimeForDisplay(transaction.date, transaction.time),
            )
            if (transaction.note.isNotBlank()) {
                DetailRow(label = "Catatan", value = transaction.note)
            }

            // Tag.
            if (transaction.tags.isNotEmpty()) {
                Text(
                    text = "Tag",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(transaction.tags.size) { index ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = "#${transaction.tags[index]}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            // Pembagian pengeluaran.
            if (transaction.splits.isNotEmpty()) {
                Text(
                    text = "Pembagian Pengeluaran",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                transaction.splits.forEach { split ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(split.categoryName, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = CurrencyUtils.formatRupiah(split.amount),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            // Sumber input (teks kecil).
            Text(
                text = "Sumber: ${transaction.source.label()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Lampiran (AsyncImage kecil).
            if (transaction.attachments.isNotEmpty()) {
                Text(
                    text = "Lampiran",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(transaction.attachments.size) { index ->
                        val fileName = transaction.attachments[index]
                        val uri = resolveAttachment(fileName)
                        if (uri != null) {
                            AsyncImage(
                                model = uri,
                                contentDescription = "Lampiran $fileName",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(MaterialTheme.shapes.medium),
                            )
                        } else {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Image,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier
                                        .padding(20.dp)
                                        .size(24.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton(
                text = "Ubah",
                onClick = onEdit,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = onDelete,
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                Text(
                    text = "Hapus",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

/** Baris label kecil + nilai pada kartu detail. */
@Composable
private fun DetailRow(label: String, value: String) {
    if (value.isBlank()) return
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
