package com.fantrative.transactionflow.ui.screens.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.ConfirmDialog

/** Satu baris menu pada layar "Lainnya". */
private data class MoreMenuItem(
    val label: String,
    val icon: ImageVector,
    val route: String,
)

private val moreMenuItems = listOf(
    MoreMenuItem("Manajemen Akun", Icons.Filled.AccountBalanceWallet, Routes.ACCOUNTS),
    MoreMenuItem("Transfer Antar Akun", Icons.Filled.SwapHoriz, Routes.TRANSFER),
    MoreMenuItem("Kalender Keuangan", Icons.Filled.CalendarMonth, Routes.CALENDAR),
    MoreMenuItem("Anggaran", Icons.Filled.PieChart, Routes.BUDGET),
    MoreMenuItem("Target Tabungan", Icons.Filled.Savings, Routes.SAVINGS),
    MoreMenuItem("Utang & Piutang", Icons.Filled.Handshake, Routes.DEBTS),
    MoreMenuItem("Tagihan", Icons.Filled.ReceiptLong, Routes.BILLS),
    MoreMenuItem("Langganan", Icons.Filled.Subscriptions, Routes.SUBSCRIPTIONS),
    MoreMenuItem("Transaksi Berulang", Icons.Filled.Repeat, Routes.RECURRING),
    MoreMenuItem("Kategori", Icons.Filled.Category, Routes.CATEGORIES),
    MoreMenuItem("Backup & Restore", Icons.Filled.Backup, Routes.BACKUP),
    MoreMenuItem("Keamanan", Icons.Filled.Security, Routes.SECURITY),
    MoreMenuItem("Pengaturan Notifikasi", Icons.Filled.Notifications, Routes.NOTIFICATION_SETTINGS),
    MoreMenuItem("Pengaturan Aplikasi", Icons.Filled.Settings, Routes.SETTINGS),
    MoreMenuItem("Profil Saya", Icons.Filled.Person, Routes.PROFILE),
    MoreMenuItem("Pusat Autentikasi", Icons.Filled.ManageAccounts, Routes.AUTH_CENTER),
)

/**
 * Tab "Lainnya": seluruh fitur sekunder dalam satu daftar plus tombol keluar
 * akun (dengan dialog konfirmasi karena sifatnya mengakhiri sesi).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreScreen(navController: NavHostController, onSignOut: () -> Unit) {
    var showSignOutDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Lainnya",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                // Inset status bar sudah ditangani scaffold utama (MainScaffold).
                windowInsets = WindowInsets(0.dp),
            )
        },
        contentWindowInsets = WindowInsets(0.dp),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(moreMenuItems, key = { it.route }) { item ->
                MoreMenuItemRow(
                    item = item,
                    onClick = {
                        navController.navigate(item.route) { launchSingleTop = true }
                    },
                )
            }

            item(key = "sign_out") {
                Button(
                    onClick = { showSignOutDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp)
                        .height(52.dp),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Keluar Akun",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    if (showSignOutDialog) {
        ConfirmDialog(
            title = "Keluar Akun?",
            message = "Sesi Anda akan diakhiri. Data aman di cloud.",
            confirmLabel = "Keluar",
            dismissLabel = "Batal",
            onConfirm = {
                showSignOutDialog = false
                onSignOut()
            },
            onDismiss = { showSignOutDialog = false },
        )
    }
}

/** Baris menu: ikon + judul + panah. */
@Composable
private fun MoreMenuItemRow(
    item: MoreMenuItem,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = item.label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = item.label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
