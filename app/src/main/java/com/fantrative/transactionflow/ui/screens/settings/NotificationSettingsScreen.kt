package com.fantrative.transactionflow.ui.screens.settings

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.firebase.CurrentUser
import com.fantrative.transactionflow.domain.model.NotificationSettings
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.SectionTitle
import com.fantrative.transactionflow.ui.components.TFCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val LOGIN_REQUIRED_MESSAGE = "Silakan login terlebih dahulu."

/** Opsi jam 00-23. */
private val HOUR_OPTIONS = (0..23).map { "%02d".format(it) }

/** Opsi menit untuk ringkasan harian (setiap 15 menit). */
private val MINUTE_OPTIONS = listOf("00", "15", "30", "45")

/** Hari rekonsiliasi: Senin..Minggu (reconciliationDay 1..7). */
private val DAY_OPTIONS = DateUtils.DAY_NAMES_ID.toList()

/** Kondisi UI pengaturan notifikasi. */
data class NotificationSettingsUiState(
    val uid: String? = null,
    val settings: NotificationSettings = NotificationSettings(),
)

/**
 * ViewModel pengaturan notifikasi: 12 jenis pengingat, jadwal ringkasan
 * harian, hari/jam rekonsiliasi, dan preferensi umum (suara/getar/privasi).
 */
@HiltViewModel
class NotificationSettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    currentUser: CurrentUser,
) : ViewModel() {

    private val uid = currentUser.uid?.takeIf { it.isNotBlank() }

    val uiState: StateFlow<NotificationSettingsUiState> =
        settingsRepository.notificationSettings
            .map { settings -> NotificationSettingsUiState(uid = uid, settings = settings) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                NotificationSettingsUiState(uid = uid),
            )

    /** Terapkan perubahan atomik pada pengaturan notifikasi. */
    fun update(transform: (NotificationSettings) -> NotificationSettings) {
        viewModelScope.launch {
            settingsRepository.updateNotificationSettings(transform)
        }
    }
}

/**
 * Layar Pengaturan Notifikasi: 12 switch jenis pengingat, waktu ringkasan
 * harian (dropdown jam + menit), hari & jam rekonsiliasi, dan preferensi umum.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsScreen(navController: NavHostController) {
    val viewModel: NotificationSettingsViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Pengaturan Notifikasi") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                // Inset status bar sudah dikonsumsi scaffold utama.
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        if (uiState.uid == null) {
            ErrorState(
                message = LOGIN_REQUIRED_MESSAGE,
                modifier = Modifier.padding(innerPadding),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // ------------------------------------- 12 jenis pengingat
                SectionTitle("Jenis Notifikasi")
                TFCard {
                    NotificationSwitchRow(
                        label = "Pengingat transaksi harian (21.00)",
                        checked = settings.dailyReminder,
                    ) { value ->
                        viewModel.update { it.copy(dailyReminder = value) }
                    }
                    NotificationSwitchRow(
                        label = "Pengingat tagihan",
                        checked = settings.bills,
                    ) { value ->
                        viewModel.update { it.copy(bills = value) }
                    }
                    NotificationSwitchRow(
                        label = "Pengingat utang & piutang",
                        checked = settings.debts,
                    ) { value ->
                        viewModel.update { it.copy(debts = value) }
                    }
                    NotificationSwitchRow(
                        label = "Peringatan saldo rendah",
                        checked = settings.lowBalance,
                    ) { value ->
                        viewModel.update { it.copy(lowBalance = value) }
                    }
                    NotificationSwitchRow(
                        label = "Peringatan anggaran",
                        checked = settings.budget,
                    ) { value ->
                        viewModel.update { it.copy(budget = value) }
                    }
                    NotificationSwitchRow(
                        label = "Pengingat target tabungan",
                        checked = settings.savings,
                    ) { value ->
                        viewModel.update { it.copy(savings = value) }
                    }
                    NotificationSwitchRow(
                        label = "Transaksi berulang",
                        checked = settings.recurring,
                    ) { value ->
                        viewModel.update { it.copy(recurring = value) }
                    }
                    NotificationSwitchRow(
                        label = "Perpanjangan langganan",
                        checked = settings.subscription,
                    ) { value ->
                        viewModel.update { it.copy(subscription = value) }
                    }
                    NotificationSwitchRow(
                        label = "Status backup",
                        checked = settings.backupStatus,
                    ) { value ->
                        viewModel.update { it.copy(backupStatus = value) }
                    }
                    NotificationSwitchRow(
                        label = "Ringkasan keuangan harian",
                        checked = settings.dailySummary,
                    ) { value ->
                        viewModel.update { it.copy(dailySummary = value) }
                    }
                    NotificationSwitchRow(
                        label = "Peringatan duplikat",
                        checked = settings.duplicateWarning,
                    ) { value ->
                        viewModel.update { it.copy(duplicateWarning = value) }
                    }
                    NotificationSwitchRow(
                        label = "Rekonsiliasi saldo",
                        checked = settings.reconciliation,
                    ) { value ->
                        viewModel.update { it.copy(reconciliation = value) }
                    }
                }

                // ------------------------------------- Waktu ringkasan harian
                SectionTitle("Waktu Ringkasan Harian")
                TFCard {
                    Text(
                        text = "Ringkasan keuangan dikirim setiap hari pada waktu ini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val currentHour = (settings.dailySummaryMinutes / 60).coerceIn(0, 23)
                    val currentMinute = settings.dailySummaryMinutes % 60
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DropdownField(
                            label = "Jam",
                            options = HOUR_OPTIONS,
                            selected = HOUR_OPTIONS[currentHour],
                            onSelect = { hour ->
                                viewModel.update {
                                    it.copy(dailySummaryMinutes = hour * 60 + currentMinute)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        DropdownField(
                            label = "Menit",
                            options = MINUTE_OPTIONS,
                            selected = "%02d".format(currentMinute),
                            onSelect = { index ->
                                viewModel.update {
                                    it.copy(dailySummaryMinutes = currentHour * 60 + index * 15)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // ------------------------------------- Hari rekonsiliasi
                SectionTitle("Hari Rekonsiliasi")
                TFCard {
                    Text(
                        text = "Pemeriksaan saldo berkala setiap pekan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DropdownField(
                            label = "Hari",
                            options = DAY_OPTIONS,
                            selected = DAY_OPTIONS[(settings.reconciliationDay - 1).coerceIn(0, 6)],
                            onSelect = { index ->
                                viewModel.update { it.copy(reconciliationDay = index + 1) }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        DropdownField(
                            label = "Jam",
                            options = HOUR_OPTIONS,
                            selected = HOUR_OPTIONS[settings.reconciliationHour.coerceIn(0, 23)],
                            onSelect = { hour ->
                                viewModel.update { it.copy(reconciliationHour = hour) }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // ------------------------------------- Preferensi umum
                SectionTitle("Umum")
                TFCard {
                    NotificationSwitchRow(
                        label = "Suara notifikasi",
                        checked = settings.soundEnabled,
                    ) { value ->
                        viewModel.update { it.copy(soundEnabled = value) }
                    }
                    NotificationSwitchRow(
                        label = "Getaran",
                        checked = settings.vibrationEnabled,
                    ) { value ->
                        viewModel.update { it.copy(vibrationEnabled = value) }
                    }
                    NotificationSwitchRow(
                        label = "Sembunyikan nominal di layar kunci",
                        checked = settings.hideAmountOnLockScreen,
                    ) { value ->
                        viewModel.update { it.copy(hideAmountOnLockScreen = value) }
                    }
                }

                Text(
                    text = "Pengingat harian selalu memeriksa tanggal lokal — " +
                        "tidak muncul bila transaksi hari itu sudah dicatat.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/** Baris switch jenis notifikasi. */
@Composable
private fun NotificationSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** Dropdown sederhana: kolom teks baca-saja + menu pilihan. */
@Composable
private fun DropdownField(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedTextField(
            value = selected,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = {
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        // Lapisan transparan agar klik membuka menu (kolom read-only tak bisa fokus).
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable { expanded = true },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEachIndexed { index, option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        expanded = false
                        onSelect(index)
                    },
                )
            }
        }
    }
}
