package com.fantrative.transactionflow.ui.screens.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fantrative.transactionflow.core.PasswordStrength
import com.fantrative.transactionflow.core.PhoneUtils
import com.fantrative.transactionflow.domain.model.ThemeMode
import com.fantrative.transactionflow.ui.theme.TransactionFlowShapes

// ============================================================================
// TEMA MONOKROM — hitam, putih, abu-abu (fintech modern minimalis).
// Mengikuti pengaturan tema aplikasi (ThemeMode dari DataStore/Firestore).
// ============================================================================

private val MonoLightScheme = androidx.compose.material3.lightColorScheme(
    primary = Color(0xFF111111),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEAEAEA),
    onPrimaryContainer = Color(0xFF111111),
    secondary = Color(0xFF525252),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF5F5F5),
    onSecondaryContainer = Color(0xFF171717),
    tertiary = Color(0xFFB91C1C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFCE8E8),
    onTertiaryContainer = Color(0xFF7F1D1D),
    background = Color(0xFFFAFAFA),
    onBackground = Color(0xFF171717),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF171717),
    surfaceVariant = Color(0xFFF5F5F5),
    onSurfaceVariant = Color(0xFF737373),
    outline = Color(0xFFD4D4D4),
    outlineVariant = Color(0xFFE5E5E5),
    error = Color(0xFFB91C1C),
    onError = Color(0xFFFFFFFF),
)

private val MonoDarkScheme = androidx.compose.material3.darkColorScheme(
    primary = Color(0xFFFAFAFA),
    onPrimary = Color(0xFF0A0A0A),
    primaryContainer = Color(0xFF262626),
    onPrimaryContainer = Color(0xFFFAFAFA),
    secondary = Color(0xFFA3A3A3),
    onSecondary = Color(0xFF171717),
    secondaryContainer = Color(0xFF1F1F1F),
    onSecondaryContainer = Color(0xFFE5E5E5),
    tertiary = Color(0xFFF87171),
    onTertiary = Color(0xFF0A0A0A),
    tertiaryContainer = Color(0xFF3A1D1D),
    onTertiaryContainer = Color(0xFFF87171),
    background = Color(0xFF0A0A0A),
    onBackground = Color(0xFFFAFAFA),
    surface = Color(0xFF141414),
    onSurface = Color(0xFFFAFAFA),
    surfaceVariant = Color(0xFF1F1F1F),
    onSurfaceVariant = Color(0xFFA3A3A3),
    outline = Color(0xFF3F3F3F),
    outlineVariant = Color(0xFF262626),
    error = Color(0xFFF87171),
    onError = Color(0xFF0A0A0A),
)

@Composable
fun AuthMonoTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (dark) MonoDarkScheme else MonoLightScheme,
        shapes = TransactionFlowShapes,
        content = content,
    )
}

/**
 * Animasi dihormati: bila pengguna mematikan animasi sistem
 * (scale animator = 0), transisi dilewati demi kenyamanan aksesibilitas.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
}

// ============================================================================
// KERANGKA LAYAR AUTH
// ============================================================================

/** Logo Transaction Flow: kotak membulat hitam + panah dua arah putih. */
@Composable
fun BrandMark(size: Int = 56) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(size.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.SwapHoriz,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size((size * 0.55f).dp),
            )
        }
    }
}

/** Bagian atas semua layar auth: tombol tema (kanan), logo, nama, subtitle. */
@Composable
fun AuthHeader(
    themeMode: ThemeMode,
    onToggleTheme: () -> Unit,
    showThemeToggle: Boolean = true,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (showThemeToggle) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                val (icon, desc) = when (themeMode) {
                    ThemeMode.SYSTEM -> Icons.Filled.BrightnessAuto to "Tema mengikuti sistem"
                    ThemeMode.LIGHT -> Icons.Filled.LightMode to "Tema terang aktif"
                    ThemeMode.DARK -> Icons.Filled.DarkMode to "Tema gelap aktif"
                }
                IconButton(onClick = onToggleTheme) {
                    Icon(icon, contentDescription = desc)
                }
            }
        } else {
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(8.dp))
        BrandMark()
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Transaction Flow",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Your Personal Finance Companion",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Judul + deskripsi seksi utama. */
@Composable
fun AuthTitle(title: String, description: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Kerangka layar autentikasi: latar polos, konten dapat digulir,
 * fade-in halus, dan aman dari keyboard (imePadding).
 */
@Composable
fun AuthScreenScaffold(content: @Composable () -> Unit) {
    val reducedMotion = rememberReducedMotion()
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding(),
    ) {
        androidx.compose.animation.AnimatedVisibility(
            visibleState = visible,
            enter = if (reducedMotion) fadeIn(tween(0)) else fadeIn(tween(220)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                content()
            }
        }
    }
}

/** Footer bawah layar auth. */
@Composable
fun AuthFooter() {
    Text(
        text = "Transaction Flow · Personal Finance",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(vertical = 16.dp),
    )
}

// ============================================================================
// INPUT
// ============================================================================

/** Input teks standar layar auth (monokrom, ikon depan opsional). */
@Composable
fun AuthTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    isError: Boolean = false,
    supportingText: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        isError = isError,
        supportingText = {
            if (supportingText != null) {
                Text(
                    text = supportingText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        visualTransformation = visualTransformation,
        leadingIcon = if (leadingIcon != null) {
            { Icon(leadingIcon, contentDescription = null) }
        } else {
            null
        },
        trailingIcon = trailingIcon,
    )
}

/** Input kata sandi dengan tombol tampilkan/sembunyikan. */
@Composable
fun AuthPasswordField(
    label: String = "Kata Sandi",
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    supportingText: String? = null,
) {
    var visible by remember { mutableStateOf(false) }
    AuthTextField(
        label = label,
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        leadingIcon = Icons.Filled.Lock,
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) Icons.Filled.VisibilityOff
                    else Icons.Filled.Visibility,
                    contentDescription = if (visible) "Sembunyikan kata sandi"
                    else "Tampilkan kata sandi",
                )
            }
        },
        keyboardType = KeyboardType.Password,
        visualTransformation = if (visible) VisualTransformation.None
        else PasswordVisualTransformation(),
        isError = isError,
        supportingText = supportingText,
    )
}

/** Bar indikator kekuatan kata sandi: 3 segmen + label. */
@Composable
fun PasswordStrengthBar(password: String) {
    if (password.isEmpty()) return
    val level = PasswordStrength.evaluate(password)
    val activeSegments = when (level) {
        PasswordStrength.Level.WEAK -> 1
        PasswordStrength.Level.MEDIUM -> 2
        PasswordStrength.Level.STRONG -> 3
    }
    val activeColor = when (level) {
        PasswordStrength.Level.WEAK -> MaterialTheme.colorScheme.error
        PasswordStrength.Level.MEDIUM -> MaterialTheme.colorScheme.onSurfaceVariant
        PasswordStrength.Level.STRONG -> MaterialTheme.colorScheme.primary
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { index ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(
                            if (index < activeSegments) activeColor
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                )
            }
        }
        Text(
            text = "Kekuatan kata sandi: ${level.label}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Pesan galat yang muncul/hilang dengan animasi halus. */
@Composable
fun AuthErrorText(message: String?) {
    AnimatedVisibility(
        visible = message != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        Text(
            text = message.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
        )
    }
}

/** Pesan sukses/informasi. */
@Composable
fun AuthInfoText(message: String?) {
    AnimatedVisibility(
        visible = message != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        Text(
            text = message.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
        )
    }
}

// ============================================================================
// TOMBOL
// ============================================================================

/** Tombol utama hitam penuh dengan loading & umpan balik sentuhan. */
@Composable
fun AuthPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = tween(90),
        label = "press",
    )
    Surface(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        interactionSource = interaction,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .scale(scale),
    ) {
        Box(contentAlignment = Alignment.Center) {
            androidx.compose.animation.AnimatedVisibility(
                visible = loading,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.5.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = !loading,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * Tombol metode alternatif (outline) dengan ikon, label, dan loading.
 * Ukuran konsisten 52 dp agar selaras tombol utama.
 */
@Composable
fun AuthAlternativeButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingContent: @Composable (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = tween(90),
        label = "press",
    )
    Surface(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline,
        ),
        interactionSource = interaction,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .scale(scale),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    leadingContent?.invoke()
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

/** Monogram bundar untuk merek (mis. Google "G"). */
@Composable
fun BrandGlyph(letter: String) {
    Surface(
        shape = androidx.compose.foundation.shape.CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline,
        ),
        modifier = Modifier.size(22.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = letter,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** Ikon Apple monokrom (apel sederhana, digambar canvas). */
@Composable
fun AppleGlyph() {
    val color = MaterialTheme.colorScheme.onSurface
    androidx.compose.foundation.Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        // badan apel
        drawCircle(color = color, radius = w * 0.30f, center = androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.62f))
        // lekuk atas (menghapus lekuk dengan warna latar tidak perlu — bentuk membulat cukup)
        // tangkai
        drawLine(
            color = color,
            strokeWidth = w * 0.06f,
            start = androidx.compose.ui.geometry.Offset(w * 0.50f, h * 0.38f),
            end = androidx.compose.ui.geometry.Offset(w * 0.52f, h * 0.22f),
        )
        // daun
        drawOval(
            color = color,
            topLeft = androidx.compose.ui.geometry.Offset(w * 0.54f, h * 0.14f),
            size = androidx.compose.ui.geometry.Size(w * 0.26f, h * 0.13f),
        )
    }
}

/** Garis pemisah dengan teks "atau". */
@Composable
fun AuthDivider(label: String = "atau") {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .weight(1f)
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            Modifier
                .weight(1f)
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant)
        )
    }
}

/** Tautan bawah layar: "Belum punya akun?" + bagian yang bisa ditekan. */
@Composable
fun AuthBottomLink(
    prompt: String,
    actionLabel: String,
    onClick: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = prompt,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = actionLabel,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onClick)
                .padding(2.dp),
        )
    }
}

// ============================================================================
// POPUP KONFIRMASI TAMU
// ============================================================================

@Composable
fun GuestConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lanjutkan sebagai Tamu?") },
        text = {
            Text("Data mungkin tidak akan tersimpan, tetap lanjutkan?")
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Tetap Lanjutkan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
        shape = MaterialTheme.shapes.large,
    )
}

// ============================================================================
// OTP
// ============================================================================

/**
 * Enam kotak input OTP dalam satu kolom editable tersembunyi —
 * satu fokus, dukungan backspace alami, aksesibel untuk TalkBack.
 */
@Composable
fun OtpBoxes(
    code: String,
    onCodeChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        repeat(6) { index ->
            val char = code.getOrNull(index)?.toString() ?: ""
            val active = code.length == index
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(
                    width = if (active) 2.dp else 1.dp,
                    color = when {
                        isError -> MaterialTheme.colorScheme.error
                        active -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.outline
                    },
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp)
                    .clickable(enabled = enabled) { focusRequester.requestFocus() }
                    .semantics { contentDescription = "Digit OTP ${index + 1} dari 6" },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = char,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
    // Kolom editable tersembunyi yang benar-benar menyimpan input.
    BasicTextField(
        value = code,
        onValueChange = { input ->
            val filtered = input.filter { it.isDigit() }.take(6)
            onCodeChange(filtered)
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        textStyle = TextStyle.Default,
        enabled = enabled,
        modifier = Modifier
            .height(0.dp)
            .alpha(0f)
            .focusRequester(focusRequester),
    )
}

// ============================================================================
// PEMILIH KODE NEGARA
// ============================================================================

/** Pemilih kode negara (default Indonesia +62) berbentuk dropdown ringkas. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountryCodePicker(
    selected: PhoneUtils.CountryOption,
    onSelect: (PhoneUtils.CountryOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = selected.dialCode,
            onValueChange = {},
            readOnly = true,
            label = { Text("Kode") },
            shape = MaterialTheme.shapes.medium,
            trailingIcon = {
                androidx.compose.material3.ExposedDropdownMenuDefaults.TrailingIcon(expanded)
            },
            modifier = Modifier
                .menuAnchor()
                .width(116.dp),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            PhoneUtils.COUNTRIES.forEach { country ->
                DropdownMenuItem(
                    text = { Text(country.display) },
                    onClick = {
                        expanded = false
                        onSelect(country)
                    },
                )
            }
        }
    }
}

/** Cek resource default_web_client_id dari google-services.json (runtime). */
fun hasGoogleWebClientId(context: android.content.Context): Boolean {
    val id = context.resources.getIdentifier(
        "default_web_client_id",
        "string",
        context.packageName,
    )
    return id != 0
}
