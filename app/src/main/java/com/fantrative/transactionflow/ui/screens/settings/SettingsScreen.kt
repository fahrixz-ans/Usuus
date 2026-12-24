package com.fantrative.transactionflow.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.domain.model.SmartRule
import com.fantrative.transactionflow.domain.model.ThemeMode
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.SectionTitle
import com.fantrative.transactionflow.ui.components.SecondaryButton
import com.fantrative.transactionflow.ui.components.TFCard
import com.fantrative.transactionflow.ui.components.TFTextField

private const val LOGIN_REQUIRED_MESSAGE = "Silakan login terlebih dahulu."

/** Batas valid jendela deteksi duplikat (jam). */
private const val MIN_DUPLICATE_HOURS = 1
private const val MAX_DUPLICATE_HOURS = 168

/**
 * Layar Pengaturan Aplikasi: tampilan (tema & sembunyi saldo), pencatatan
 * (jendela duplikat), aturan pintar, serta tautan ke pengaturan notifikasi
 * dan keamanan.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(navController: NavHostController) {
    val viewModel: SettingsViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var showAddRuleDialog by remember { mutableStateOf(false) }
    var ruleKeyword by remember { mutableStateOf("") }
    var ruleCategory by remember { mutableStateOf("") }
    var duplicateHoursText by remember(uiState.settings.duplicateWindowHours) {
        mutableStateOf(uiState.settings.duplicateWindowHours.toString())
    }

    val duplicateHours = duplicateHoursText.toIntOrNull()
    val duplicateHoursValid =
        duplicateHours != null && duplicateHours in MIN_DUPLICATE_HOURS..MAX_DUPLICATE_HOURS

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Pengaturan Aplikasi") },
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
                // ---------------------------------------------- Tampilan
                SectionTitle("Tampilan")
                TFCard {
                    Text(
                        text = "Tema",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = uiState.settings.themeMode == ThemeMode.SYSTEM,
                            onClick = { viewModel.setThemeMode(ThemeMode.SYSTEM) },
                            label = { Text("Sistem") },
                        )
                        FilterChip(
                            selected = uiState.settings.themeMode == ThemeMode.LIGHT,
                            onClick = { viewModel.setThemeMode(ThemeMode.LIGHT) },
                            label = { Text("Terang") },
                        )
                        FilterChip(
                            selected = uiState.settings.themeMode == ThemeMode.DARK,
                            onClick = { viewModel.setThemeMode(ThemeMode.DARK) },
                            label = { Text("Gelap") },
                        )
                    }
                    SettingsSwitchRow(
                        title = "Sembunyikan saldo",
                        subtitle = "Nominal disembunyikan di seluruh aplikasi",
                        checked = uiState.settings.hideBalance,
                        onCheckedChange = viewModel::setHideBalance,
                    )
                }

                // ---------------------------------------------- Pencatatan
                SectionTitle("Pencatatan")
                TFCard {
                    TFTextField(
                        label = "Jendela deteksi duplikat (jam)",
                        value = duplicateHoursText,
                        onValueChange = { value ->
                            if (value.length <= 3 &&
                                (value.isEmpty() || value.all(Char::isDigit))
                            ) {
                                duplicateHoursText = value
                            }
                        },
                        keyboardType = KeyboardType.Number,
                        isError = duplicateHoursText.isNotEmpty() && !duplicateHoursValid,
                        supportingText = when {
                            duplicateHoursText.isEmpty() ->
                                "Rentang $MIN_DUPLICATE_HOURS–$MAX_DUPLICATE_HOURS jam."
                            duplicateHoursValid ->
                                "Transaksi serupa dalam rentang ini dianggap duplikat."
                            else -> "Harus angka $MIN_DUPLICATE_HOURS–$MAX_DUPLICATE_HOURS."
                        },
                    )
                    SecondaryButton(
                        text = "Simpan",
                        enabled = duplicateHoursValid &&
                            duplicateHours != uiState.settings.duplicateWindowHours,
                        onClick = {
                            duplicateHours?.let(viewModel::setDuplicateWindowHours)
                        },
                    )
                }

                // ---------------------------------------------- Aturan pintar
                SectionTitle("Aturan Pintar (Smart Rules)")
                TFCard {
                    Text(
                        text = "Kata kunci pada nama transaksi otomatis menyarankan kategori.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (uiState.smartRules.isEmpty()) {
                        Text(
                            text = "Belum ada aturan.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        uiState.smartRules.forEach { rule ->
                            SmartRuleRow(
                                rule = rule,
                                onRemove = { viewModel.removeSmartRule(rule) },
                            )
                        }
                    }
                    SecondaryButton(
                        text = "Tambah Aturan",
                        onClick = { showAddRuleDialog = true },
                    )
                }

                // ---------------------------------------------- Tautan lainnya
                SectionTitle("Lainnya")
                TFCard {
                    SettingsLinkRow(
                        title = "Pengaturan Notifikasi",
                        subtitle = "Atur jenis pengingat dan jadwalnya",
                        onClick = {
                            navController.navigate(Routes.NOTIFICATION_SETTINGS) {
                                launchSingleTop = true
                            }
                        },
                    )
                    SettingsLinkRow(
                        title = "Keamanan",
                        subtitle = "PIN, biometrik, dan auto-lock",
                        onClick = {
                            navController.navigate(Routes.SECURITY) { launchSingleTop = true }
                        },
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    // Dialog tambah aturan pintar (kata kunci + kategori teks bebas).
    if (showAddRuleDialog) {
        AlertDialog(
            onDismissRequest = { showAddRuleDialog = false },
            title = { Text("Tambah Aturan Pintar") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TFTextField(
                        label = "Kata Kunci",
                        value = ruleKeyword,
                        onValueChange = { ruleKeyword = it },
                    )
                    TFTextField(
                        label = "Nama Kategori",
                        value = ruleCategory,
                        onValueChange = { ruleCategory = it },
                    )
                    Text(
                        text = "Contoh: kata kunci \"kopi\" menyarankan kategori \"Makanan & Minuman\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.addSmartRule(ruleKeyword, ruleCategory)
                        ruleKeyword = ""
                        ruleCategory = ""
                        showAddRuleDialog = false
                    },
                    enabled = ruleKeyword.isNotBlank() && ruleCategory.isNotBlank(),
                ) { Text("Tambah") }
            },
            dismissButton = {
                TextButton(onClick = { showAddRuleDialog = false }) { Text("Batal") }
            },
        )
    }
}

/** Baris pengaturan dengan switch + teks bantuan opsional. */
@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** Satu baris aturan pintar: kata kunci → kategori + tombol hapus. */
@Composable
private fun SmartRuleRow(
    rule: SmartRule,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "\"${rule.keyword}\"",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = "→ ${rule.categoryName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Hapus aturan",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Baris tautan ke layar pengaturan lain. */
@Composable
private fun SettingsLinkRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
