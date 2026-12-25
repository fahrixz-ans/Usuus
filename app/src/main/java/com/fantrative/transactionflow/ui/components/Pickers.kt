package com.fantrative.transactionflow.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import com.fantrative.transactionflow.core.DateUtils
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Kolom tanggal (klik untuk membuka DatePicker).
 *
 * PENTING — pola sentuh yang andal: `Modifier.clickable` biasa pada
 * OutlinedTextField readOnly sering TIDAK merespons di banyak perangkat
 * karena gesture internal field teks mengonsumsi tap lebih dulu. Solusi:
 * interactionSource yang SAMA dipakai oleh field dan clickable, ditambah
 * pemantauan PressInteraction.Release, sehingga dialog pemilih DIJAMIN
 * terbuka saat kolom disentuh.
 *
 * Semua tanggal dapat dipilih: lampau, hari ini, hingga mendatang
 * (tanggal transaksi adalah data yang ditentukan pengguna, bukan waktu
 * pembuatan data).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerField(
    label: String,
    value: LocalDate,
    onValueChange: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPicker by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release) showPicker = true
        }
    }
    OutlinedTextField(
        value = DateUtils.formatForDisplay(value),
        onValueChange = {},
        label = { Text(label) },
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) { showPicker = true },
        readOnly = true,
        interactionSource = interactionSource,
        shape = MaterialTheme.shapes.medium,
        leadingIcon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null) },
        colors = OutlinedTextFieldDefaults.colors(
            disabledTextColor = MaterialTheme.colorScheme.onSurface,
            disabledBorderColor = MaterialTheme.colorScheme.outline,
            disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            disabledLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    )
    if (showPicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = value
                .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        )
        BasicAlertDialog(onDismissRequest = { showPicker = false }) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column {
                    DatePicker(state = state)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { showPicker = false }) { Text("Batal") }
                        TextButton(
                            onClick = {
                                val millis = state.selectedDateMillis
                                if (millis != null) {
                                    onValueChange(
                                        Instant.ofEpochMilli(millis)
                                            .atZone(ZoneId.systemDefault()).toLocalDate()
                                    )
                                }
                                showPicker = false
                            }
                        ) { Text("Pilih") }
                    }
                }
            }
        }
    }
}

/**
 * Kolom waktu (klik untuk membuka TimePicker) — memakai pola sentuh yang sama
 * dengan [DatePickerField] agar selalu responsif.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerField(
    label: String,
    value: LocalTime,
    onValueChange: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPicker by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release) showPicker = true
        }
    }
    OutlinedTextField(
        value = DateUtils.formatTime(value),
        onValueChange = {},
        label = { Text(label) },
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) { showPicker = true },
        readOnly = true,
        interactionSource = interactionSource,
        shape = MaterialTheme.shapes.medium,
        leadingIcon = { Icon(Icons.Filled.Schedule, contentDescription = null) },
        colors = OutlinedTextFieldDefaults.colors(
            disabledTextColor = MaterialTheme.colorScheme.onSurface,
            disabledBorderColor = MaterialTheme.colorScheme.outline,
            disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            disabledLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    )
    if (showPicker) {
        val state = rememberTimePickerState(
            initialHour = value.hour,
            initialMinute = value.minute,
            is24Hour = true,
        )
        BasicAlertDialog(onDismissRequest = { showPicker = false }) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column {
                    TimePicker(state = state)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { showPicker = false }) { Text("Batal") }
                        TextButton(
                            onClick = {
                                onValueChange(LocalTime.of(state.hour, state.minute))
                                showPicker = false
                            }
                        ) { Text("Pilih") }
                    }
                }
            }
        }
    }
}
