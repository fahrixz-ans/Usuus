package com.fantrative.transactionflow.ui.screens.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.domain.model.Category
import com.fantrative.transactionflow.domain.model.CategoryType
import com.fantrative.transactionflow.ui.components.ConfirmDialog
import com.fantrative.transactionflow.ui.components.EmptyState
import com.fantrative.transactionflow.ui.components.ErrorState
import com.fantrative.transactionflow.ui.components.LoadingListSkeleton
import com.fantrative.transactionflow.ui.components.PrimaryButton
import com.fantrative.transactionflow.ui.components.TFTextField

/** 10 pilihan warna tetap untuk kategori buatan pengguna. */
private val CATEGORY_COLOR_HEXES = listOf(
    "#F97316", "#0EA5E9", "#8B5CF6", "#EC4899", "#10B981",
    "#EF4444", "#14B8A6", "#6366F1", "#84CC16", "#64748B",
)

/**
 * Layar kategori: tab Pemasukan/Pengeluaran, daftar kategori aktif (bawaan
 * ditandai), ubah nama, tambah kategori dengan pilihan warna, dan
 * nonaktifkan kategori non-bawaan.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    navController: NavHostController,
    viewModel: CategoriesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showAddDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Category?>(null) }
    var deactivateTarget by remember { mutableStateOf<Category?>(null) }

    LaunchedEffect(uiState.message) {
        uiState.message?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onMessageShown()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Kategori") },
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
        },
    ) { padding ->
        if (uiState.notLoggedIn) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                ErrorState(message = "Silakan login terlebih dahulu.")
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            val selectedTabIndex = if (uiState.selectedType == CategoryType.INCOME) 0 else 1
            TabRow(selectedTabIndex = selectedTabIndex) {
                Tab(
                    selected = selectedTabIndex == 0,
                    onClick = { viewModel.onTabSelect(CategoryType.INCOME) },
                    text = { Text("Pemasukan") },
                )
                Tab(
                    selected = selectedTabIndex == 1,
                    onClick = { viewModel.onTabSelect(CategoryType.EXPENSE) },
                    text = { Text("Pengeluaran") },
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                when {
                    uiState.loading -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 8.dp),
                    ) {
                        LoadingListSkeleton(itemCount = 6)
                    }

                    uiState.categories.isEmpty() -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            title = "Belum ada kategori",
                            subtitle = "Tambahkan kategori agar pencatatan lebih rapi",
                        )
                    }

                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        items(uiState.categories, key = { it.id }) { category ->
                            CategoryItem(
                                category = category,
                                onRename = { renameTarget = category },
                                onDeactivate = { deactivateTarget = category },
                            )
                        }
                    }
                }
            }

            PrimaryButton(
                text = "Tambah Kategori",
                onClick = { showAddDialog = true },
                modifier = Modifier.padding(16.dp),
            )
        }
    }

    if (showAddDialog) {
        AddCategoryDialog(
            initialColorHex = CATEGORY_COLOR_HEXES.first(),
            onDismiss = { showAddDialog = false },
            onConfirm = { name, colorHex ->
                viewModel.addCategory(name, colorHex)
                showAddDialog = false
            },
        )
    }

    renameTarget?.let { category ->
        RenameCategoryDialog(
            category = category,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                viewModel.renameCategory(category, newName)
                renameTarget = null
            },
        )
    }

    deactivateTarget?.let { category ->
        ConfirmDialog(
            title = "Nonaktifkan Kategori?",
            message = "Kategori ${category.name} akan disembunyikan. " +
                "Transaksi lama tetap utuh.",
            confirmLabel = "Nonaktifkan",
            dismissLabel = "Batal",
            onConfirm = {
                viewModel.deactivateCategory(category.id)
                deactivateTarget = null
            },
            onDismiss = { deactivateTarget = null },
        )
    }
}

/** Baris satu kategori: titik warna, nama, tanda bawaan, ubah & nonaktifkan. */
@Composable
private fun CategoryItem(
    category: Category,
    onRename: () -> Unit,
    onDeactivate: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val dotColor = try {
            Color(android.graphics.Color.parseColor(category.colorHex))
        } catch (e: IllegalArgumentException) {
            MaterialTheme.colorScheme.primary
        }
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = category.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (category.isDefault) DefaultBadge()
        }
        IconButton(onClick = onRename) {
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = "Ubah Nama Kategori",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Kategori bawaan tidak boleh dinonaktifkan — tombol disembunyikan.
        if (!category.isDefault) {
            TextButton(onClick = onDeactivate) {
                Text(text = "Nonaktifkan", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/** Penanda kecil "bawaan" untuk kategori default aplikasi. */
@Composable
private fun DefaultBadge() {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = CircleShape,
    ) {
        Text(
            text = "bawaan",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/** Dialog tambah kategori: nama + pilihan 10 warna tetap. */
@Composable
private fun AddCategoryDialog(
    initialColorHex: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, colorHex: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var colorHex by remember { mutableStateOf(initialColorHex) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Kategori") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                TFTextField(
                    label = "Nama Kategori",
                    value = name,
                    onValueChange = { name = it },
                )
                Text(
                    text = "Pilih Warna",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CATEGORY_COLOR_HEXES.chunked(5).forEach { rowColors ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            rowColors.forEach { hex ->
                                ColorOption(
                                    hex = hex,
                                    selected = hex == colorHex,
                                    onClick = { colorHex = hex },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name, colorHex) },
                enabled = name.isNotBlank(),
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
        shape = MaterialTheme.shapes.large,
    )
}

/** Satu bulatan warna pilihan; yang terpilih diberi tanda centang. */
@Composable
private fun ColorOption(
    hex: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val color = try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (e: IllegalArgumentException) {
        MaterialTheme.colorScheme.primary
    }
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(color)
            .then(
                if (selected) {
                    Modifier.border(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.onSurface,
                        shape = CircleShape,
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = "Dipilih",
                tint = Color.White,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** Dialog ubah nama kategori. */
@Composable
private fun RenameCategoryDialog(
    category: Category,
    onDismiss: () -> Unit,
    onConfirm: (newName: String) -> Unit,
) {
    var name by remember(category.id) { mutableStateOf(category.name) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ubah Nama Kategori") },
        text = {
            TFTextField(
                label = "Nama Kategori",
                value = name,
                onValueChange = { name = it },
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank(),
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
        shape = MaterialTheme.shapes.large,
    )
}
