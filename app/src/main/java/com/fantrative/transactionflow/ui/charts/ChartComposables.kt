package com.fantrative.transactionflow.ui.charts

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.fantrative.transactionflow.ui.theme.ExpenseRedLight
import com.fantrative.transactionflow.ui.theme.IncomeGreenLight
import com.fantrative.transactionflow.ui.theme.IndigoPrimary
import com.github.mikephil.charting.animation.Easing
import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.ValueFormatter

/**
 * Grafik batang pemasukan vs pengeluaran per periode.
 * @param entries daftar (label periode, pemasukan, pengeluaran).
 */
@Composable
fun IncomeExpenseBarChart(
    entries: List<Triple<String, Long, Long>>,
    modifier: Modifier = Modifier,
) {
    val incomeColor = MaterialTheme.colorScheme.secondary.toArgb()
    val expenseColor = MaterialTheme.colorScheme.tertiary.toArgb()
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val surfaceColor = MaterialTheme.colorScheme.surface.toArgb()

    AndroidView(
        modifier = modifier,
        factory = { context ->
            BarChart(context).apply {
                description.isEnabled = false
                setDrawGridBackground(false)
                setPinchZoom(false)
                isDoubleTapToZoomEnabled = false
                xAxis.position = XAxis.XAxisPosition.BOTTOM
                xAxis.setDrawGridLines(false)
                xAxis.textColor = labelColor
                axisLeft.setDrawGridLines(true)
                axisLeft.textColor = labelColor
                axisRight.isEnabled = false
                legend.isEnabled = true
                legend.textColor = labelColor
                setBackgroundColor(surfaceColor)
            }
        },
        update = { chart ->
            val data = BarData(
                BarDataSet(
                    entries.mapIndexed { i, (_, income, _) ->
                        BarEntry(i.toFloat(), income.toFloat())
                    }, "Pemasukan"
                ).apply {
                    color = incomeColor
                    setDrawValues(false)
                },
                BarDataSet(
                    entries.mapIndexed { i, (_, _, expense) ->
                        BarEntry(i.toFloat(), expense.toFloat())
                    }, "Pengeluaran"
                ).apply {
                    color = expenseColor
                    setDrawValues(false)
                },
            )
            data.barWidth = 0.35f
            data.groupBars(0f, 0.2f, 0.1f)
            chart.xAxis.valueFormatter = object : ValueFormatter() {
                override fun getFormattedValue(value: Float): String =
                    entries.getOrNull(value.toInt())?.first ?: ""
            }
            chart.data = data
            chart.invalidate()
            chart.animateY(600, Easing.EaseInOutQuad)
        },
    )
}

/** Grafik garis riwayat saldo. @param points (label, saldo). */
@Composable
fun BalanceLineChart(
    points: List<Pair<String, Long>>,
    modifier: Modifier = Modifier,
) {
    val lineColor = MaterialTheme.colorScheme.primary.toArgb()
    val fillArgb = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f).toArgb()
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val surfaceColor = MaterialTheme.colorScheme.surface.toArgb()

    AndroidView(
        modifier = modifier,
        factory = { context ->
            LineChart(context).apply {
                description.isEnabled = false
                setPinchZoom(false)
                isDoubleTapToZoomEnabled = false
                xAxis.position = XAxis.XAxisPosition.BOTTOM
                xAxis.setDrawGridLines(false)
                xAxis.textColor = labelColor
                axisLeft.textColor = labelColor
                axisRight.isEnabled = false
                legend.isEnabled = false
                setBackgroundColor(surfaceColor)
            }
        },
        update = { chart ->
            val dataSet = LineDataSet(
                points.mapIndexed { i, (_, balance) -> Entry(i.toFloat(), balance.toFloat()) },
                "Saldo",
            ).apply {
                setColor(lineColor)
                setDrawCircles(false)
                setDrawFilled(true)
                setFillColor(fillArgb)
                setDrawValues(false)
                lineWidth = 2f
            }
            chart.xAxis.valueFormatter = object : ValueFormatter() {
                override fun getFormattedValue(value: Float): String =
                    points.getOrNull(value.toInt())?.first ?: ""
            }
            chart.data = LineData(dataSet)
            chart.invalidate()
            chart.animateX(600, Easing.EaseInOutQuad)
        },
    )
}

/** Grafik donut distribusi kategori pengeluaran. */
@Composable
fun CategoryPieChart(
    entries: List<Triple<String, Float, Long>>, // (nama, persen, nominal)
    modifier: Modifier = Modifier,
) {
    val palette = remember {
        listOf(
            0xFFF97316.toInt(), 0xFF0EA5E9.toInt(), 0xFF8B5CF6.toInt(), 0xFFEC4899.toInt(),
            0xFF10B981.toInt(), 0xFFEF4444.toInt(), 0xFF14B8A6.toInt(), 0xFF6366F1.toInt(),
            0xFF84CC16.toInt(), 0xFF64748B.toInt(),
        )
    }
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val surfaceColor = MaterialTheme.colorScheme.surface.toArgb()

    AndroidView(
        modifier = modifier,
        factory = { context ->
            PieChart(context).apply {
                description.isEnabled = false
                isDrawHoleEnabled = true
                holeRadius = 62f
                transparentCircleRadius = 66f
                setUsePercentValues(true)
                legend.isEnabled = false
                setEntryLabelColor(labelColor)
                setEntryLabelTextSize(11f)
                setBackgroundColor(surfaceColor)
            }
        },
        update = { chart ->
            val dataSet = PieDataSet(
                entries.map { (name, pct, _) -> PieEntry(pct, name) },
                "Kategori",
            ).apply {
                colors = palette
                setDrawValues(false)
            }
            chart.data = PieData(dataSet)
            chart.invalidate()
            chart.animateY(600, Easing.EaseInOutQuad)
        },
    )
}
