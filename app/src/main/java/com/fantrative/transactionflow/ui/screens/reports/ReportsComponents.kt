package com.fantrative.transactionflow.ui.screens.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.ui.components.AmountText
import com.fantrative.transactionflow.ui.components.SkeletonBox
import com.fantrative.transactionflow.ui.theme.ExpenseRedLight
import com.fantrative.transactionflow.ui.theme.IncomeGreenLight
import java.util.Locale

/** "35,2%" — persentase satu desimal dengan koma desimal Indonesia. */
internal fun formatPercent(value: Float): String =
    String.format(Locale.US, "%.1f", value).replace('.', ',') + "%"

/** "+12,5%" / "-3,0%" ; "-" bila null (tidak ada pembanding). */
internal fun formatSignedPercent(value: Float?): String =
    if (value == null) "-"
    else String.format(Locale.US, "%+.1f", value).replace('.', ',') + "%"

/** "+12%" / "-8%" (bilangan bulat) ; "-" bila null. */
internal fun formatSignedPercent(value: Int?): String =
    if (value == null) "-" else String.format(Locale.US, "%+d", value) + "%"

/** Satu kolom ringkasan (label + nominal) pada kartu tiga kolom. */
@Composable
internal fun SummaryMetricColumn(
    label: String,
    amount: Long,
    isIncome: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AmountText(
            amount = amount,
            isIncome = isIncome,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/** Baris "label kiri — nilai kanan" untuk analisis kebiasaan & net worth. */
@Composable
internal fun ReportInfoRow(
    label: String,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

/** Satu akun: nama + saldo kini, arus kas masuk (hijau) & keluar (merah) pada periode ini. */
@Composable
internal fun AccountFlowRow(
    name: String,
    income: Long,
    expense: Long,
    modifier: Modifier = Modifier,
    currentBalance: Long? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = name.ifBlank { "Tanpa nama" },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (currentBalance != null) {
                Text(
                    text = "Saldo ${CurrencyUtils.formatRupiah(currentBalance)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "Masuk ${CurrencyUtils.formatRupiah(income)}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = IncomeGreenLight,
            )
            Text(
                text = "Keluar ${CurrencyUtils.formatRupiah(expense)}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = ExpenseRedLight,
            )
        }
    }
}

/** Kartu kecil satu metrik net worth. */
@Composable
internal fun NetWorthItemCard(
    label: String,
    amount: Long,
    isIncome: Boolean?,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AmountText(
                amount = amount,
                isIncome = isIncome,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

/** Kerangka memuat layar laporan (kartu ringkasan, grafik, daftar). */
@Composable
internal fun ReportsLoadingSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp),
        )
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(116.dp),
        )
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(236.dp),
        )
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp),
        )
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp),
        )
    }
}
