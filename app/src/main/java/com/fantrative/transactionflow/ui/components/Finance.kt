package com.fantrative.transactionflow.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowRightAlt
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.domain.model.AccountType
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.ui.theme.ExpenseRedLight
import com.fantrative.transactionflow.ui.theme.IncomeGreenLight
import com.fantrative.transactionflow.ui.theme.NeutralBlueGray

/**
 * Nominal rupiah dengan warna semantik & dukungan sembunyikan saldo
 * (tampilkan "Rp ••••••" ketika hidden).
 */
@Composable
fun AmountText(
    amount: Long,
    isIncome: Boolean? = null,
    hidden: Boolean = false,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleMedium,
    fontWeight: FontWeight = FontWeight.SemiBold,
) {
    val color = when (isIncome) {
        true -> IncomeGreenLight
        false -> ExpenseRedLight
        null -> MaterialTheme.colorScheme.onSurface
    }
    Text(
        text = if (hidden) "Rp ••••••" else CurrencyUtils.formatRupiah(amount),
        style = style,
        fontWeight = fontWeight,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Ikon jenis akun. */
fun AccountType.icon(): ImageVector = when (this) {
    AccountType.BALANCE -> Icons.Filled.AccountBalanceWallet
    AccountType.CASH -> Icons.Filled.Payments
    AccountType.BANK -> Icons.Filled.AccountBalance
    AccountType.E_WALLET -> Icons.Filled.Payments
    AccountType.SAVINGS -> Icons.Filled.Savings
    AccountType.OTHER -> Icons.Filled.Category
}

/** Ikon berdasarkan iconKey kategori (mengikuti set kategori bawaan). */
fun categoryIcon(iconKey: String): ImageVector = when (iconKey) {
    "restaurant" -> Icons.Filled.Category
    "directions_car" -> Icons.Filled.SwapHoriz
    "receipt_long" -> Icons.Filled.AccountBalance
    "shopping_bag" -> Icons.Filled.Category
    "movie" -> Icons.Filled.Category
    "favorite" -> Icons.Filled.Category
    "school" -> Icons.Filled.Category
    "family_restroom" -> Icons.Filled.Category
    "home" -> Icons.Filled.AccountBalance
    "volunteer_activism" -> Icons.Filled.Category
    "payments" -> Icons.Filled.Payments
    "card_giftcard" -> Icons.Filled.Category
    "store" -> Icons.Filled.Category
    "trending_up" -> Icons.Filled.Category
    else -> Icons.Filled.Category
}

/** Item daftar transaksi (beranda, riwayat, kalender). */
@Composable
fun TransactionListItem(
    transaction: Transaction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hidden: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val (label, color) = when (transaction.type) {
            TransactionType.INCOME -> "Masuk" to IncomeGreenLight
            TransactionType.EXPENSE -> "Keluar" to ExpenseRedLight
            TransactionType.TRANSFER -> "Transfer" to NeutralBlueGray
        }
        Surface(
            color = color.copy(alpha = 0.12f),
            shape = CircleShape,
        ) {
            Icon(
                imageVector = when (transaction.type) {
                    TransactionType.INCOME -> Icons.Filled.Payments
                    TransactionType.EXPENSE -> Icons.Filled.Category
                    TransactionType.TRANSFER -> Icons.Filled.SwapHoriz
                },
                contentDescription = label,
                tint = color,
                modifier = Modifier
                    .padding(10.dp)
                    .size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = when (transaction.type) {
                    TransactionType.TRANSFER -> {
                        val preposition = if (transaction.direction ==
                            com.fantrative.transactionflow.domain.model.TransferDirection.OUT
                        ) "ke" else "dari"
                        "Transfer $preposition ${transaction.counterAccountName}"
                    }
                    else -> transaction.name.ifBlank { transaction.categoryName }
                },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(transaction.accountName)
                    if (transaction.categoryName.isNotBlank()) append(" • ")
                        .append(transaction.categoryName)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val sign = when (transaction.type) {
                TransactionType.INCOME -> "+"
                TransactionType.EXPENSE -> "-"
                TransactionType.TRANSFER -> ""
            }
            Text(
                text = if (hidden) "Rp ••••••"
                else "$sign${CurrencyUtils.formatRupiah(transaction.amount)}",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = color,
            )
            Text(
                text = com.fantrative.transactionflow.core.DateUtils
                    .formatTime(transaction.time),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Chip kategori berwarna. */
@Composable
fun CategoryChip(
    name: String,
    colorHex: String,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val color = try {
        Color(android.graphics.Color.parseColor(colorHex))
    } catch (e: IllegalArgumentException) {
        MaterialTheme.colorScheme.primary
    }
    Surface(
        onClick = onClick ?: {},
        enabled = onClick != null,
        shape = CircleShape,
        color = if (selected) color else color.copy(alpha = 0.14f),
        contentColor = if (selected) androidx.compose.ui.graphics.Color.White else color,
    ) {
        Text(
            text = name,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** Progress anggaran dengan penanda 75/90/100. */
@Composable
fun BudgetProgressBar(
    spent: Long,
    limit: Long,
    modifier: Modifier = Modifier,
) {
    val fraction = if (limit <= 0) 0f else (spent.toFloat() / limit).coerceIn(0f, 1f)
    val color = when {
        fraction >= 1f -> ExpenseRedLight
        fraction >= 0.9f -> Color(0xFFF59E0B)
        fraction >= 0.75f -> Color(0xFFEA580C)
        else -> IncomeGreenLight
    }
    LinearProgressIndicator(
        progress = { fraction },
        color = color,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp),
    )
}

/** Chip status (Lunas/Belum Lunas/Aktif). */
@Composable
fun StatusChip(label: String, positive: Boolean) {
    val bg = if (positive) IncomeGreenLight.copy(alpha = 0.14f)
    else ExpenseRedLight.copy(alpha = 0.14f)
    val fg = if (positive) IncomeGreenLight else ExpenseRedLight
    Surface(color = bg, shape = CircleShape) {
        Text(
            text = label,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}
