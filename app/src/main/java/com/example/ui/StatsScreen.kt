/**
 * Écran Statistiques : anneau d'objectif quotidien Canvas, KPI, insights (durée moyenne, heure pic),
 * tendance 7 jours, répartition horaire, répartition par tag, calendrier heatmap navigable
 * et export CSV/Markdown + sauvegarde/restauration complète JSON via SAF.
 */
package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.DailyFocusPoint
import com.example.core.HourlyBucket
import com.example.core.SessionRecord
import com.example.core.StatsPeriod
import com.example.core.StatsSummary
import com.example.core.TagFocusStat
import com.example.core.TimerPhase
import com.example.ui.components.CupertinoSegmentedControl
import kotlinx.coroutines.flow.SharedFlow
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun StatsScreen(
    period: StatsPeriod,
    displayedMonth: YearMonth,
    selectedDate: LocalDate?,
    dailyGoalMinutes: Int,
    summary: StatsSummary,
    exportResult: SharedFlow<Boolean>,
    importResult: SharedFlow<Int?>,
    onSelectPeriod: (StatsPeriod) -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onExportCsv: (android.net.Uri) -> Unit,
    onExportMarkdown: (android.net.Uri) -> Unit,
    onExportBackupJson: (android.net.Uri) -> Unit,
    onImportBackupJson: (android.net.Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> if (uri != null) onExportCsv(uri) }

    val mdLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri -> if (uri != null) onExportMarkdown(uri) }

    val jsonExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) onExportBackupJson(uri) }

    val jsonImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportBackupJson(uri) }

    LaunchedEffect(exportResult) {
        exportResult.collect { success ->
            snackbarHostState.showSnackbar(
                context.getString(
                    if (success) R.string.stats_export_success else R.string.stats_export_error
                )
            )
        }
    }

    LaunchedEffect(importResult) {
        importResult.collect { count ->
            snackbarHostState.showSnackbar(
                if (count != null) {
                    context.getString(R.string.stats_import_success, count)
                } else {
                    context.getString(R.string.stats_import_error)
                }
            )
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.stats_title),
                    style = MaterialTheme.typography.headlineMedium
                )

                val periods = listOf(StatsPeriod.TODAY, StatsPeriod.WEEK, StatsPeriod.MONTH)
                CupertinoSegmentedControl(
                    options = listOf(
                        stringResource(R.string.stats_period_today),
                        stringResource(R.string.stats_period_week),
                        stringResource(R.string.stats_period_month)
                    ),
                    selectedIndex = periods.indexOf(period).coerceAtLeast(0),
                    onSelect = { idx -> onSelectPeriod(periods[idx]) },
                    modifier = Modifier.fillMaxWidth()
                )

                // Anneau d'objectif quotidien style Apple Fitness / iOS
                DailyGoalCard(
                    todayMinutes = summary.todayFocusMinutes,
                    goalMinutes = dailyGoalMinutes
                )

                // Cartes de synthèse
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatKpiCard(
                        label = stringResource(R.string.stats_total_focus),
                        value = formatMinutesReadable(summary.totalFocusMinutes),
                        modifier = Modifier.weight(1f)
                    )
                    StatKpiCard(
                        label = stringResource(R.string.stats_sessions_count),
                        value = "${summary.sessionCount}",
                        modifier = Modifier.weight(1f)
                    )
                    StatKpiCard(
                        label = stringResource(R.string.stats_streak),
                        value = stringResource(R.string.stats_streak_days, summary.currentStreakDays),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Ligne d'insights supplémentaires : Durée moy., Heure pic, Vs sem. préc.
                val wowText = summary.weekOverWeekDeltaPercent?.let { delta ->
                    if (delta >= 0) "+$delta %" else "$delta %"
                } ?: "—"
                val bestHourText = summary.bestFocusHour?.let { "${it}h" } ?: "—"
                val avgText = if (summary.averageSessionMinutes > 0) "${summary.averageSessionMinutes}m" else "—"

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatKpiCard(
                        label = stringResource(R.string.stats_avg_session),
                        value = avgText,
                        modifier = Modifier.weight(1f)
                    )
                    StatKpiCard(
                        label = stringResource(R.string.stats_best_hour),
                        value = bestHourText,
                        modifier = Modifier.weight(1f)
                    )
                    StatKpiCard(
                        label = stringResource(R.string.stats_wow_delta),
                        value = wowText,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Tendance 7 jours (Compose Canvas)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.stats_trend_7d),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        SevenDayBarChart(points = summary.last7DaysTrend)
                    }
                }

                // Répartition horaire du mois (Compose Canvas)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.stats_hourly_dist),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        HourlyDistributionChart(buckets = summary.monthlyHourlyDistribution)
                    }
                }

                // Répartition par tag
                if (summary.tagBreakdown.isNotEmpty()) {
                    TagBreakdownCard(tags = summary.tagBreakdown)
                }

                // Calendrier mensuel heatmap navigable
                MonthlyCalendarCard(
                    displayedMonth = displayedMonth,
                    selectedDate = selectedDate,
                    summary = summary,
                    onPreviousMonth = onPreviousMonth,
                    onNextMonth = onNextMonth,
                    onSelectDate = onSelectDate
                )

                // Détail des sessions du jour sélectionné
                if (selectedDate != null) {
                    val daySummary = summary.calendarDays[selectedDate]
                    val dateTitle = selectedDate.format(DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.FRENCH))
                    Text(
                        text = stringResource(R.string.stats_day_sessions_title, dateTitle),
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (daySummary == null || daySummary.sessions.isEmpty()) {
                        Text(
                            text = stringResource(R.string.stats_no_sessions),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            daySummary.sessions.forEach { session ->
                                SessionDetailRow(session = session)
                            }
                        }
                    }
                }

                // Export SAF CSV / Markdown
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { csvLauncher.launch("focustomato_sessions_${LocalDate.now()}.csv") },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("export_csv_button")
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.stats_export_csv), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { mdLauncher.launch("focustomato_journal_${LocalDate.now()}.md") },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("export_md_button")
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.stats_export_md), maxLines = 1)
                    }
                }

                // Sauvegarde / Restauration complète JSON locale
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { jsonExportLauncher.launch("focustomato_backup_${LocalDate.now()}.json") },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("backup_export_json_button")
                    ) {
                        Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.stats_backup_export), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { jsonImportLauncher.launch(arrayOf("application/json", "*/*")) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("backup_import_json_button")
                    ) {
                        Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.stats_backup_import), maxLines = 1)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun DailyGoalCard(
    todayMinutes: Int,
    goalMinutes: Int
) {
    val safeGoal = goalMinutes.coerceAtLeast(1)
    val ratio = (todayMinutes.toFloat() / safeGoal.toFloat()).coerceIn(0f, 1f)
    val pct = ((todayMinutes.toFloat() / safeGoal.toFloat()) * 100f).roundToInt().coerceAtMost(999)
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.stats_daily_goal_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.stats_daily_goal_progress, todayMinutes, safeGoal),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(64.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 6.dp.toPx()
                    drawArc(
                        color = track,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                    if (ratio > 0f) {
                        drawArc(
                            color = primary,
                            startAngle = -90f,
                            sweepAngle = 360f * ratio,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                }
                Text(
                    text = "$pct%",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun TagBreakdownCard(tags: List<TagFocusStat>) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.stats_tag_breakdown),
                style = MaterialTheme.typography.titleMedium
            )
            tags.forEach { stat ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (stat.tag == "Sans tag") stat.tag else "#${stat.tag}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "${stat.focusMinutes}m · ${stat.percentage}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((stat.percentage / 100f).coerceIn(0.04f, 1f))
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatKpiCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SevenDayBarChart(points: List<DailyFocusPoint>) {
    val maxMinutes = max(30, points.maxOfOrNull { it.focusMinutes } ?: 30)
    val accent = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant

    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
        ) {
            val count = points.size.coerceAtLeast(1)
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.45f).coerceAtMost(28.dp.toPx())
            points.forEachIndexed { idx, point ->
                val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                drawRoundRect(
                    color = track,
                    topLeft = Offset(left, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                val ratio = (point.focusMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f)
                if (ratio > 0f) {
                    val barHeight = (size.height * ratio).coerceAtLeast(4.dp.toPx())
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(left, size.height - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEach { point ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = point.shortLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${point.focusMinutes}m",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun HourlyDistributionChart(buckets: List<HourlyBucket>) {
    val maxMinutes = max(15, buckets.maxOfOrNull { it.focusMinutes } ?: 15)
    val accent = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant

    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
        ) {
            val count = 24
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.6f).coerceAtLeast(3.dp.toPx())
            buckets.forEachIndexed { idx, bucket ->
                val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                drawRoundRect(
                    color = track,
                    topLeft = Offset(left, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
                val ratio = (bucket.focusMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f)
                if (ratio > 0f) {
                    val barHeight = (size.height * ratio).coerceAtLeast(3.dp.toPx())
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(left, size.height - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("0h", "6h", "12h", "18h", "23h").forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MonthlyCalendarCard(
    displayedMonth: YearMonth,
    selectedDate: LocalDate?,
    summary: StatsSummary,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit
) {
    val monthTitle = remember(displayedMonth) {
        val m = displayedMonth.month.getDisplayName(TextStyle.FULL, Locale.FRENCH)
            .replaceFirstChar { it.uppercase(Locale.FRENCH) }
        "$m ${displayedMonth.year}"
    }
    val daysOfWeek = listOf("L", "M", "M", "J", "V", "S", "D")
    val firstDayOfMonth = displayedMonth.atDay(1)
    val leadingBlanks = firstDayOfMonth.dayOfWeek.value - 1
    val daysInMonth = displayedMonth.lengthOfMonth()
    val totalCells = leadingBlanks + daysInMonth
    val rows = (totalCells + 6) / 7

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.stats_calendar_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onPreviousMonth,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = null)
                    }
                    Text(monthTitle, style = MaterialTheme.typography.labelLarge)
                    IconButton(
                        onClick = onNextMonth,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                daysOfWeek.forEach { d ->
                    Text(
                        text = d,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            repeat(rows) { row ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    repeat(7) { col ->
                        val cellIndex = row * 7 + col
                        val dayNum = cellIndex - leadingBlanks + 1
                        if (dayNum in 1..daysInMonth) {
                            val date = displayedMonth.atDay(dayNum)
                            val dayData = summary.calendarDays[date]
                            val isSelected = selectedDate == date
                            val focusMins = dayData?.focusMinutes ?: 0
                            val cellBg = when {
                                isSelected -> MaterialTheme.colorScheme.primary
                                focusMins >= 90 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                focusMins >= 45 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                focusMins > 0 -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .padding(2.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(cellBg)
                                    .clickable { onSelectDate(date) }
                            ) {
                                Text(
                                    text = "$dayNum",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected || focusMins >= 90) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        } else {
                            Spacer(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionDetailRow(session: SessionRecord) {
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val startStr = remember(session.startEpochMs) {
        Instant.ofEpochMilli(session.startEpochMs).atZone(ZoneId.systemDefault()).format(timeFmt)
    }
    val phaseLabel = when (session.phase) {
        TimerPhase.WORK -> stringResource(R.string.phase_work)
        TimerPhase.SHORT_BREAK -> stringResource(R.string.phase_short_break)
        TimerPhase.LONG_BREAK -> stringResource(R.string.phase_long_break)
        TimerPhase.FREE_TIMER -> stringResource(R.string.phase_free_timer)
    }
    val mins = max(1L, session.durationSeconds / 60L)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$startStr · $phaseLabel",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "${mins} min",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!session.taskTitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(session.taskTitle, style = MaterialTheme.typography.bodyLarge)
            }
            if (!session.tag.isNullOrBlank() || !session.note.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                val meta = buildString {
                    if (!session.tag.isNullOrBlank()) append("#${session.tag} ")
                    if (!session.note.isNullOrBlank()) append(session.note)
                }
                Text(
                    text = meta.trim(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatMinutesReadable(totalMinutes: Int): String {
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}
