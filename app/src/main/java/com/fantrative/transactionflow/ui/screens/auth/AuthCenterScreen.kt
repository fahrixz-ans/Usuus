package com.fantrative.transactionflow.ui.screens.auth

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.fantrative.transactionflow.domain.auth.AuthProviders
import com.fantrative.transactionflow.navigation.Routes
import com.fantrative.transactionflow.ui.components.ConfirmDialog

/**
 * Authentication Center: informasi akun, status & pengelolaan metode login,
 * ubah kata sandi, verifikasi email, keluar, dan hapus akun.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthCenterScreen(navController: NavHostController) {
    val viewModel: AuthCenterViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showChangePassword by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showUnlinkProvider by remember { mutableStateOf<String?>(null) }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() }
    }
    LaunchedEffect(state.error) {
        state.error?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() }
    }
    LaunchedEffect(Unit) {
        viewModel.accountDeletedEvent.collect {
            // Navigasi balik; AppNavHost akan mengarahkan ke login karena
            // sesi sudah berakhir.
            navController.popBackStack()
        }
    }

    AuthMonoTheme(themeMode = themeMode) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    title = { Text("Pusat Autentikasi", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali",
                            )
                        }
                    },
                    windowInsets = WindowInsets(0, 0, 0, 0),
                )
            },
            containerColor = MaterialTheme.colorScheme.background,
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Spacer(Modifier.height(4.dp))

                // -------------------------- banner mode tamu ------------------
                if (state.isAnonymous) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(
                                text = "MODE TAMU",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Anda masuk sebagai tamu. Hubungkan akun " +
                                    "agar data tersimpan permanen dan bisa dipulihkan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    navController.navigate(Routes.CONNECT_ACCOUNT) {
                                        launchSingleTop = true
                                    }
                                },
                                enabled = !state.busy,
                            ) {
                                Icon(Icons.Filled.Link, contentDescription = null)
                                Spacer(Modifier.size(6.dp))
                                Text("Hubungkan Akun Sekarang")
                            }
                        }
                    }
                }

                // -------------------------- info akun -------------------------
                SectionCard(title = "Informasi Akun") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (state.photoUrl.isNotBlank()) {
                            AsyncImage(
                                model = state.photoUrl,
                                contentDescription = "Foto profil",
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = state.displayName.take(2)
                                        .uppercase().ifBlank { "?" },
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Column {
                            Text(
                                text = state.displayName.ifBlank { "Pengguna" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (state.isAnonymous) "Status: Tamu" else "Status: Permanen",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    InfoRow(
                        label = "Email",
                        value = state.email.ifBlank { "—" },
                        extra = if (state.email.isNotBlank()) {
                            if (state.emailVerified) "Terverifikasi" else "Belum terverifikasi"
                        } else {
                            null
                        },
                    )
                    InfoRow(
                        label = "Nomor Telepon",
                        value = state.phoneNumber.ifBlank { "—" },
                        extra = if (state.phoneNumber.isNotBlank()) "Terverifikasi" else null,
                    )
                    InfoRow(
                        label = "Firebase UID",
                        value = state.uid.orEmpty(),
                    )
                    viewModel.formattedJoinedDate()?.let {
                        InfoRow(label = "Bergabung", value = it)
                    }
                }

                // -------------------------- metode login ---------------------
                SectionCard(title = "Metode Autentikasi") {
                    state.providers.forEach { provider ->
                        ProviderRowItem(
                            row = provider,
                            onConnect = {
                                if (provider.id == AuthProviders.PHONE) {
                                    navController.navigate(Routes.phoneAuth(linkMode = true))
                                } else {
                                    navController.navigate(Routes.CONNECT_ACCOUNT)
                                }
                            },
                            onUnlink = { showUnlinkProvider = provider.id },
                            enabled = !state.busy,
                        )
                    }
                }

                // -------------------------- tindakan akun ---------------------
                SectionCard(title = "Keamanan & Tindakan") {
                    if (state.email.isNotBlank() && !state.emailVerified) {
                        ActionRow(
                            text = "Kirim Ulang Email Verifikasi",
                            loading = false,
                            onClick = { viewModel.resendVerification() },
                            enabled = !state.busy,
                        )
                    }
                    if (state.linkedProviders.contains(AuthProviders.PASSWORD)) {
                        ActionRow(
                            text = "Ubah Kata Sandi",
                            loading = false,
                            onClick = { showChangePassword = true },
                            enabled = !state.busy,
                        )
                    }
                    ActionRow(
                        text = "Keluar Akun",
                        leading = Icons.AutoMirrored.Filled.Logout,
                        loading = false,
                        onClick = { showLogoutConfirm = true },
                        enabled = !state.busy,
                    )
                    ActionRow(
                        text = "Hapus Akun",
                        leading = Icons.Filled.DeleteForever,
                        loading = state.busy,
                        onClick = { showDeleteConfirm = true },
                        enabled = !state.busy,
                        destructive = true,
                    )
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // ------------------------------ dialog ubah sandi -------------------------
    if (showChangePassword) {
        ChangePasswordDialog(
            busy = state.busy,
            onDismiss = { showChangePassword = false },
            onConfirm = { current, new ->
                viewModel.changePassword(current, new)
                showChangePassword = false
            },
        )
    }

    if (showUnlinkProvider != null) {
        val providerId = showUnlinkProvider.orEmpty()
        ConfirmDialog(
            title = "Lepas Metode Login?",
            message = "Anda tidak akan bisa masuk dengan metode ini lagi. " +
                "Metode login lain yang tersambung tetap bisa dipakai.",
            confirmLabel = "Lepas",
            onConfirm = {
                viewModel.unlinkProvider(providerId)
                showUnlinkProvider = null
            },
            onDismiss = { showUnlinkProvider = null },
        )
    }

    if (showLogoutConfirm) {
        ConfirmDialog(
            title = "Keluar Akun?",
            message = "Sesi Anda akan diakhiri. Data aman di cloud.",
            confirmLabel = "Keluar",
            onConfirm = {
                showLogoutConfirm = false
                // Logout ditangani layar pemanggil via navController:
                // kembali dulu agar callback onSignOut dijalankan MoreScreen.
                navController.popBackStack()
            },
            onDismiss = { showLogoutConfirm = false },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus Akun Permanen?") },
            text = {
                Text(
                    "Seluruh data transaksi, akun keuangan, kategori, dan " +
                        "pengaturan Anda akan dihapus permanen dan tidak bisa " +
                        "dikembalikan. Tindakan ini memerlukan sesi login " +
                        "yang baru — bila gagal, keluar lalu masuk kembali " +
                        "lalu coba lagi."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    viewModel.deleteAccount()
                }) {
                    Text(
                        "Hapus Akun",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Batal") }
            },
            shape = MaterialTheme.shapes.large,
        )
    }
}

// ------------------------------ sub-komponen ------------------------------

@Composable
private fun SectionCard(
    title: String,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            content()
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    extra: String? = null,
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            if (extra != null) {
                Text(
                    text = extra,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun ProviderRowItem(
    row: ProviderRow,
    onConnect: () -> Unit,
    onUnlink: () -> Unit,
    enabled: Boolean,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = row.label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        when {
            row.connected -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.Filled.Verified,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Terhubung",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = onUnlink, enabled = enabled) {
                    Icon(
                        Icons.Filled.LinkOff,
                        contentDescription = "Lepas ${row.label}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            row.available -> {
                TextButton(onClick = onConnect, enabled = enabled) {
                    Icon(Icons.Filled.Link, contentDescription = null)
                    Spacer(Modifier.size(4.dp))
                    Text("Hubungkan")
                }
            }

            else -> Text(
                text = "Tidak tersedia",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ActionRow(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: androidx.compose.ui.graphics.vector.ImageVector = Icons.Filled.Person,
    loading: Boolean,
    enabled: Boolean,
    destructive: Boolean = false,
) {
    Surface(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = leading,
                contentDescription = null,
                tint = if (destructive) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = if (destructive) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.weight(1f),
            )
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            }
        }
    }
}

@Composable
private fun ChangePasswordDialog(
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (current: String, new: String) -> Unit,
) {
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirmNew by remember { mutableStateOf("") }
    val newValid = InputValidatorBridge.validate(new)
    val match = new == confirmNew && new.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ubah Kata Sandi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AuthPasswordField(
                    label = "Kata Sandi Saat Ini",
                    value = current,
                    onValueChange = { current = it },
                )
                AuthPasswordField(
                    label = "Kata Sandi Baru",
                    value = new,
                    onValueChange = { new = it },
                )
                if (new.isNotBlank()) PasswordStrengthBar(password = new)
                AuthPasswordField(
                    label = "Konfirmasi Kata Sandi Baru",
                    value = confirmNew,
                    onValueChange = { confirmNew = it },
                    isError = confirmNew.isNotBlank() && !match,
                    supportingText = if (confirmNew.isNotBlank() && !match) {
                        "Konfirmasi tidak sama."
                    } else {
                        null
                    },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(current, new) },
                enabled = !busy && current.isNotBlank() && newValid && match,
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
        shape = MaterialTheme.shapes.large,
    )
}

/** Jembatan kecil agar validator bisa dipakai di composable. */
private object InputValidatorBridge {
    val validate: (String) -> Boolean =
        { pw -> com.fantrative.transactionflow.core.InputValidator.validatePassword(pw) ==
            com.fantrative.transactionflow.core.InputValidator.PasswordValidation.Valid }
}
