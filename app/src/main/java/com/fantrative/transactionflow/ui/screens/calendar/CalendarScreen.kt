package com.fantrative.transactionflow.ui.screens.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.EmptyState
import com.fantrative.transactionflow.ui.components.SectionTitle
import com.fantrative.transactionflow.ui.components.TransactionListItem
import com.fantrative.transactionflow.ui.theme.ExpenseRedLight
import com.fantrative.transactionflow.ui.theme.IncomeGreenLight
import java.time.LocalDate
import java.time.YearMonth

/**
 * Layar Kalender Keuangan: grid bulanan berpenanda pemasukan/pengeluaran
 * dan daftar transaksi tanggal yang dipilih.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    navController: NavHostController,
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val today = remember { DateUtils.today() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
            title = { Text("Kalender Keuangan") },
            navigationIcon = {
                IconButton(onClick = { navController.popBackStack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                }
            },
            // Inset status bar sudah dikonsumsi scaffold utama.
            windowInsets = WindowInsets(0, 0, 0, 0),
        )

        // Navigasi bulan: panah kiri/kanan + nama bulan.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { viewModel.onMonthChange(uiState.month.minusMonths(1)) }) {
                Icon(Icons.Filled.ChevronLeft, contentDescription = "Bulan sebelumnya")
            }
            Text(
                text = "${DateUtils.MONTH_NAMES_ID[uiState.month.monthValue - 1]} ${uiState.month.year}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            IconButton(onClick = { viewModel.onMonthChange(uiState.month.plusMonths(1)) }) {
                Icon(Icons.Filled.ChevronRight, contentDescription = "Bulan berikutnya")
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            if (uiState.loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else {
                CalendarMonthGrid(
                    month = uiState.month,
                    dayData = uiState.dayData,
                    selectedDate = uiState.selectedDate,
                    today = today,
                    onDateClick = viewModel::onDateClick,
                )
            }

            // Daftar transaksi tanggal terpilih.
            val selectedDate = uiState.selectedDate
            SectionTitle(
                title = selectedDate?.let { DateUtils.formatForDisplay(it) } ?: "Pilih Tanggal",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            when {
                selectedDate == null -> EmptyState(
                    title = "Pilih Tanggal",
                    subtitle = "Pilih salah satu tanggal pada kalender untuk melihat rinciannya",
                )
                uiState.selectedItems.isEmpty() -> EmptyState(
                    title = "Tidak ada transaksi",
                    subtitle = "Belum ada transaksi pada tanggal ini",
                )
                else -> uiState.selectedItems.forEach { tx ->
                    TransactionListItem(
                        transaction = tx,
                        onClick = { navController.navigate(Routes.transactionDetail(tx.id)) },
                        hidden = uiState.hideBalance,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Grid kalender satu bulan, pekan dimulai Senin. */
@Composable
private fun CalendarMonthGrid(
    month: YearMonth,
    dayData: Map<String, DaySummary>,
    selectedDate: LocalDate?,
    today: LocalDate,
    onDateClick: (LocalDate) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 8.dp)) {
        // Header hari Senin–Minggu.
        Row(modifier = Modifier.fillMaxWidth()) {
            DateUtils.DAY_SHORT_ID.forEach { dayName ->
                Text(
                    text = dayName,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(4.dp))

        val leadingBlanks = month.atDay(1).dayOfWeek.value - 1 // Senin = hari pertama
        val totalCells = leadingBlanks + month.lengthOfMonth()
        val rowCount = (totalCells + 6) / 7
        repeat(rowCount) { rowIndex ->
            Row(modifier = Modifier.fillMaxWidth()) {
                repeat(7) { columnIndex ->
                    val cellIndex = rowIndex * 7 + columnIndex
                    val dayOfMonth = cellIndex - leadingBlanks + 1
                    if (dayOfMonth in 1..month.lengthOfMonth()) {
                        val date = month.atDay(dayOfMonth)
                        CalendarDayCell(
                            date = date,
                            summary = dayData[DateUtils.dateKey(date)],
                            isSelected = selectedDate == date,
                            isToday = date == today,
                            onClick = { onDateClick(date) },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        // Sel kosong di awal/akhir pekan.
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** Satu sel tanggal: angka, penanda titik, latar terpilih, lingkaran hari ini. */
@Composable
private fun CalendarDayCell(
    date: LocalDate,
    summary: DaySummary?,
    isSelected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .padding(2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
            )
            .clickable { onClick() }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            // Lingkaran primary sebagai penanda hari ini.
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .then(
                        if (isToday) {
                            Modifier.border(
                                width = 1.5.dp,
                                color = MaterialTheme.colorScheme.primary,
                                shape = CircleShape,
                            )
                        } else {
                            Modifier
                        },
                    ),
            )
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = if (isToday) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
            )
        }
        // Titik hijau bila ada pemasukan, merah bila ada pengeluaran.
        val hasIncome = summary != null && summary.income > 0L
        val hasExpense = summary != null && summary.expense > 0L
        if (hasIncome || hasExpense) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                if (hasIncome) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(IncomeGreenLight),
                    )
                }
                if (hasExpense) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(ExpenseRedLight),
                    )
                }
            }
        } else {
            // Jaga tinggi sel tetap seragam.
            Spacer(modifier = Modifier.size(5.dp))
        }
    }
}
