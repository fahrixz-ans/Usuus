package com.fantrative.transactionflow.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.fantrative.transactionflow.core.AmountInput
import com.fantrative.transactionflow.core.CurrencyUtils

/**
 * Kolom nominal uang (Rupiah) yang selalu bisa diketik manual.
 *
 * Perbedaan penting dibanding TFTextField biasa:
 * 1. Status teks FIELD SEPENUHNYA LOKAL (menulis ke ViewModel hanya untuk
 *    memberi tahu, bukan sumber kebenaran tampilan) — mengetik tidak pernah
 *    bisa terhalang oleh round-trip state, recomposition, atau emisi flow lain.
 * 2. Input disaring ke digit murni (tanpa minus, huruf, atau desimal) sehingga
 *    nominal negatif/desimal mustahil masuk dari keyboard.
 * 3. Pemisah ribuan tampil langsung ("150.000") dengan awalan "Rp".
 * 4. Anti-overflow: maksimal [AmountInput.MAX_DIGITS] digit.
 * 5. Perubahan nilai dari LUAR (draf OCR/suara, muat data ubah, reset) tetap
 *    diikuti dengan pola "last emitted" — hanya sinkron bila benar-benar
 *    berubah dari luar, sehingga kursor tidak pernah dilompati saat mengetik.
 */
@Composable
fun AmountField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Nominal (Rp)",
    isError: Boolean = false,
    supportingText: String? = null,
    enabled: Boolean = true,
) {
    // Nilai kanonis: string digit murni ("" bila kosong).
    var fieldText by remember(value) {
        mutableStateOf(AmountInput.group(value))
    }

    OutlinedTextField(
        value = fieldText,
        onValueChange = { raw ->
            val digits = AmountInput.filter(raw)
            val grouped = AmountInput.group(digits)
            if (grouped != fieldText) {
                fieldText = grouped
            }
            // Beri tahu pemanggil dengan digit murni (bukan teks berformat).
            onValueChange(digits)
        },
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        prefix = {
            Text(
                text = "Rp ",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        leadingIcon = {
            Icon(Icons.Filled.Payments, contentDescription = null)
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
        ),
        isError = isError,
        supportingText = {
            if (supportingText != null) {
                Text(
                    text = supportingText,
                    color = if (isError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = if (isError) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        colors = OutlinedTextFieldDefaults.colors(),
    )
}

/**
 * Pratinjau ringkas nominal terformat + status validitas, untuk dipakai
 * di sebelah [AmountField] atau di dialog formulir.
 */
@Composable
fun AmountPreviewHint(digits: String, modifier: Modifier = Modifier) {
    val parsed = AmountInput.parse(digits)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = if (parsed != null) {
                "Tersimpan: ${CurrencyUtils.formatRupiah(parsed)}"
            } else {
                "Nominal belum valid."
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (parsed != null) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.error
            },
        )
    }
}

/** Kolom info vertikal kecil (dipakai dialog impor). */
@Composable
fun InfoColumn(content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}
