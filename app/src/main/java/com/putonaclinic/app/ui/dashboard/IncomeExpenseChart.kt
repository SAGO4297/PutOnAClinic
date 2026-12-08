package com.putonaclinic.app.ui.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.putonaclinic.app.domain.MonthBucket
import com.putonaclinic.app.domain.Money
import com.putonaclinic.app.ui.theme.ExpenseRed
import com.putonaclinic.app.ui.theme.IncomeGreen
import com.putonaclinic.app.util.Dates

/** Grouped monthly bar chart of income vs expenses, drawn with Canvas (no chart library needed). */
@Composable
fun IncomeExpenseChart(buckets: List<MonthBucket>, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Legend(IncomeGreen, "Income")
            Legend(ExpenseRed, "Expenses")
        }
        Spacer(Modifier.height(8.dp))
        Canvas(Modifier.fillMaxWidth().height(220.dp)) {
            drawChart(buckets, measurer, labelColor, gridColor)
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp))) {
            Canvas(Modifier.size(10.dp)) { drawRect(color) }
        }
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

private fun DrawScope.drawChart(
    buckets: List<MonthBucket>,
    measurer: TextMeasurer,
    labelColor: Color,
    gridColor: Color,
) {
    if (buckets.isEmpty()) return
    val labelStyle = TextStyle(color = labelColor, fontSize = 10.sp)
    val axisWidth = 40.dp.toPx()
    val bottomLabelHeight = 18.dp.toPx()
    val chartWidth = size.width - axisWidth
    val chartHeight = size.height - bottomLabelHeight
    val maxValue = buckets.maxOf { maxOf(it.incomeMinor, it.expenseMinor) }.coerceAtLeast(1L)

    // Horizontal grid lines with value labels.
    val gridLines = 4
    for (i in 0..gridLines) {
        val y = chartHeight - chartHeight * i / gridLines
        drawLine(gridColor, Offset(axisWidth, y), Offset(size.width, y), strokeWidth = 1f)
        val label = measurer.measure(Money.compact(maxValue * i / gridLines), labelStyle)
        drawText(label, topLeft = Offset(axisWidth - label.size.width - 4.dp.toPx(), y - label.size.height / 2f))
    }

    val groupWidth = chartWidth / buckets.size
    val barWidth = (groupWidth * 0.35f).coerceAtMost(18.dp.toPx())
    val gap = 2.dp.toPx()
    // Show at most ~8 month labels so they don't overlap on "All time".
    val labelEvery = ((buckets.size + 7) / 8).coerceAtLeast(1)

    buckets.forEachIndexed { index, b ->
        val centerX = axisWidth + groupWidth * index + groupWidth / 2f
        val incomeH = chartHeight * b.incomeMinor / maxValue.toFloat()
        val expenseH = chartHeight * b.expenseMinor / maxValue.toFloat()
        drawRoundRect(
            IncomeGreen,
            topLeft = Offset(centerX - barWidth - gap / 2, chartHeight - incomeH),
            size = Size(barWidth, incomeH),
            cornerRadius = CornerRadius(3.dp.toPx()),
        )
        drawRoundRect(
            ExpenseRed,
            topLeft = Offset(centerX + gap / 2, chartHeight - expenseH),
            size = Size(barWidth, expenseH),
            cornerRadius = CornerRadius(3.dp.toPx()),
        )
        if (index % labelEvery == 0) {
            val label = measurer.measure(b.month.format(Dates.shortMonthFmt), labelStyle)
            drawText(label, topLeft = Offset(centerX - label.size.width / 2f, chartHeight + 4.dp.toPx()))
        }
    }
}
