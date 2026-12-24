package com.fantrative.transactionflow.ui.screens.history

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.CurrencyUtils
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.domain.engine.DateGroup
import com.fantrative.transactionflow.domain.model.Account
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.TransactionFilter
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.EmptyState
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.LoadingListSkeleton
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.SearchField
import com.fantrative.transactionflow.ui.components.SecondaryButton
import com.fantrative.transactionflow.ui.components.TFTextField
import com.fantrative.transactionflow.ui.components.TransactionListItem
import com.fantrative.transactionflow.ui.theme.ExpenseRedLight
import com.fantrative.transactionflow.ui.theme.IncomeGreenLight
import java.time.Instant
import java.time.LocalDate

/**
 * Layar Riwayat Transaksi: pencarian, filter lanjutan (bottom sheet), dan
 * daftar berkelompok per tanggal dengan pemuatan berhalaman otomatis.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(
    navController: NavHostController,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    // Muat halaman berikutnya secara otomatis saat item terakhir hampir terlihat.
    val itemCount = uiState.items.size
    val shouldLoadMore by remember(itemCount) {
        derivedStateOf {
            val lastVisibleIndex =
                listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            itemCount > 0 && lastVisibleIndex >= itemCount - 5
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) viewModel.loadMore()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
            title = { Text("Riwayat Transaksi") },
            actions = {
                IconButton(onClick = viewModel::openFilterSheet) {
                    Icon(Icons.Filled.FilterList, contentDescription = "Filter")
                }
            },
            // Inset status bar sudah dikonsumsi scaffold utama.
            windowInsets = WindowInsets(0, 0, 0, 0),
        )
        SearchField(
            value = uiState.filter.query,
            onValueChange = viewModel::onQueryChange,
            placeholder = "Cari transaksi…",
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
        )

        val errorMessage = uiState.error
        when {
            uiState.loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 8.dp),
                ) {
                    LoadingListSkeleton(itemCount = 6)
                }
            }
            errorMessage != null -> ErrorState(
                message = errorMessage,
                onRetry = viewModel::refresh,
            )
            uiState.items.isEmpty() -> EmptyState(
                title = "Tidak ada transaksi",
                subtitle = "Coba ubah filter atau kata kunci pencarian",
            )
            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    // Ruang bawah agar tidak tertutup tombol aksi utama.
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    uiState.groups.forEach { group ->
                        stickyHeader(key = "header_${group.dateKey}") {
                            DateGroupHeader(group = group, hidden = uiState.hideBalance)
                        }
                        items(group.items, key = { it.id }) { tx ->
                            TransactionListItem(
                                transaction = tx,
                                onClick = { navController.navigate(Routes.transactionDetail(tx.id)) },
                                hidden = uiState.hideBalance,
                            )
                        }
                    }
                    if (uiState.loadingMore) {
                        item(key = "loading_more") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.showFilterSheet) {
        HistoryFilterSheet(
            current = uiState.filter,
            accounts = uiState.accounts,
            categories = uiState.categories,
            onApply = viewModel::onFilterChange,
            onReset = { viewModel.onFilterChange(TransactionFilter()) },
            onDismiss = viewModel::closeFilterSheet,
        )
    }
}

/** Header kelompok tanggal: label kiri, total masuk/keluar kanan. */
@Composable
private fun DateGroupHeader(group: DateGroup, hidden: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = group.label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (group.income > 0L) {
                Text(
                    text = if (hidden) "Rp ••••••"
                    else CurrencyUtils.formatRupiah(group.income),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = IncomeGreenLight,
                )
            }
            if (group.expense > 0L) {
                Text(
                    text = if (hidden) "Rp ••••••"
                    else "-${CurrencyUtils.formatRupiah(group.expense)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ExpenseRedLight,
                )
            }
        }
    }
}

/**
 * Lembar filter riwayat: jenis, akun, kategori, rentang tanggal, nominal
 * min/maks, dan urutan. Perubahan bersifat draf sampai "Terapkan" ditekan.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun HistoryFilterSheet(
    current: TransactionFilter,
    accounts: List<Account>,
    categories: List<Category>,
    onApply: (TransactionFilter) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Draf lokal; lembar selalu baru setiap kali dibuka.
    var type by remember { mutableStateOf(current.type) }
    var accountId by remember { mutableStateOf(current.accountId) }
    var categoryId by remember { mutableStateOf(current.categoryId) }
    var dateFrom by remember { mutableStateOf(current.dateFrom) }
    var dateTo by remember { mutableStateOf(current.dateTo) }
    var minAmountText by remember { mutableStateOf(current.minAmount?.toString().orEmpty()) }
    var maxAmountText by remember { mutableStateOf(current.maxAmount?.toString().orEmpty()) }
    var newestFirst by remember { mutableStateOf(current.sortNewestFirst) }

    val accountOptions = buildList {
        add(null to "Semua Akun")
        accounts.forEach { add(it.id to it.name) }
    }
    val categoryOptions = buildList {
        add(null to "Semua Kategori")
        categories.forEach { add(it.id to it.name) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Filter Riwayat",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )

            // Jenis transaksi.
            Text(
                text = "Jenis",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = type == null,
                    onClick = { type = null },
                    label = { Text("Semua") },
                )
                FilterChip(
                    selected = type == TransactionType.INCOME,
                    onClick = { type = TransactionType.INCOME },
                    label = { Text("Pemasukan") },
                )
                FilterChip(
                    selected = type == TransactionType.EXPENSE,
                    onClick = { type = TransactionType.EXPENSE },
                    label = { Text("Pengeluaran") },
                )
                FilterChip(
                    selected = type == TransactionType.TRANSFER,
                    onClick = { type = TransactionType.TRANSFER },
                    label = { Text("Transfer") },
                )
            }

            FilterDropdownField(
                label = "Akun",
                options = accountOptions,
                selectedId = accountId,
                onSelect = { accountId = it },
            )
            FilterDropdownField(
                label = "Kategori",
                options = categoryOptions,
                selectedId = categoryId,
                onSelect = { categoryId = it },
            )

            // Rentang tanggal.
            Text(
                text = "Rentang Tanggal",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterDateField(
                    label = "Dari",
                    value = dateFrom,
                    onChange = { dateFrom = it },
                    modifier = Modifier.weight(1f),
                )
                FilterDateField(
                    label = "Sampai",
                    value = dateTo,
                    onChange = { dateTo = it },
                    modifier = Modifier.weight(1f),
                )
            }

            // Nominal minimal / maksimal.
            Text(
                text = "Nominal",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TFTextField(
                    label = "Minimal (Rp)",
                    value = minAmountText,
                    onValueChange = { minAmountText = it },
                    modifier = Modifier.weight(1f),
                    keyboardType = KeyboardType.Number,
                )
                TFTextField(
                    label = "Maksimal (Rp)",
                    value = maxAmountText,
                    onValueChange = { maxAmountText = it },
                    modifier = Modifier.weight(1f),
                    keyboardType = KeyboardType.Number,
                )
            }

            // Urutan.
            Text(
                text = "Urutan",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = newestFirst,
                    onClick = { newestFirst = true },
                    label = { Text("Terbaru") },
                )
                FilterChip(
                    selected = !newestFirst,
                    onClick = { newestFirst = false },
                    label = { Text("Terlama") },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SecondaryButton(
                    text = "Reset",
                    onClick = onReset,
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = "Terapkan",
                    onClick = {
                        // Normalisasi: Dari <= Sampai, Minimal <= Maksimal.
                        var from = dateFrom
                        var to = dateTo
                        if (from != null && to != null && from.isAfter(to)) {
                            val swap = from; from = to; to = swap
                        }
                        var minAmount = CurrencyUtils.parseAmount(minAmountText)
                        var maxAmount = CurrencyUtils.parseAmount(maxAmountText)
                        if (minAmount != null && maxAmount != null && minAmount > maxAmount) {
                            val swap = minAmount; minAmount = maxAmount; maxAmount = swap
                        }
                        onApply(
                            current.copy(
                                accountId = accountId,
                                categoryId = categoryId,
                                type = type,
                                dateFrom = from,
                                dateTo = to,
                                minAmount = minAmount,
                                maxAmount = maxAmount,
                                sortNewestFirst = newestFirst,
                            )
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Dropdown pilihan (dipakai untuk filter akun & kategori). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterDropdownField(
    label: String,
    options: List<Pair<String?, String>>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.first == selectedId }?.second ?: label
    Box(modifier = modifier) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = {
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { (id, optionLabel) ->
                DropdownMenuItem(
                    text = { Text(optionLabel) },
                    onClick = {
                        onSelect(id)
                        expanded = false
                    },
                )
            }
        }
    }
}

/** Kolom tanggal opsional (null = semua tanggal) dengan tombol hapus. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterDateField(
    label: String,
    value: LocalDate?,
    onChange: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPicker by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value?.let { DateUtils.formatForDisplay(it) }.orEmpty(),
        onValueChange = {},
        readOnly = true,
        label = { Text(label) },
        placeholder = { Text("Semua tanggal") },
        leadingIcon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null) },
        trailingIcon = {
            if (value != null) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Hapus tanggal",
                    modifier = Modifier.clickable { onChange(null) },
                )
            }
        },
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .clickable { showPicker = true },
    )
    if (showPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = (value ?: DateUtils.today())
                .atStartOfDay(DateUtils.ZONE)
                .toInstant()
                .toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        onChange(
                            Instant.ofEpochMilli(millis)
                                .atZone(DateUtils.ZONE)
                                .toLocalDate()
                        )
                    }
                    showPicker = false
                }) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) {
                    Text("Batal")
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}
