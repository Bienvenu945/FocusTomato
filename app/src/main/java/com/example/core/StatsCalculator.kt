/**
 * Calculateur pur des statistiques de concentration et formateur d'export CSV/Markdown.
 * Aucune dépendance Android : toutes les dates sont résolues via java.time.
 */
package com.example.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

enum class StatsPeriod {
    TODAY,
    WEEK,
    MONTH
}

data class SessionRecord(
    val id: Long,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val durationSeconds: Long,
    val phase: TimerPhase,
    val taskId: Long?,
    val taskTitle: String?,
    val tag: String?,
    val note: String?
)

data class DailyFocusPoint(
    val date: LocalDate,
    val shortLabel: String,
    val focusMinutes: Int,
    val sessionCount: Int
)

data class HourlyBucket(
    val hour: Int,
    val focusMinutes: Int
)

data class CalendarDaySummary(
    val date: LocalDate,
    val focusMinutes: Int,
    val sessions: List<SessionRecord>
)

data class TagFocusStat(
    val tag: String,
    val focusMinutes: Int,
    val percentage: Int
)

data class StatsSummary(
    val totalFocusMinutes: Int,
    val todayFocusMinutes: Int,
    val sessionCount: Int,
    val averageSessionMinutes: Int,
    val bestFocusHour: Int?,
    val currentStreakDays: Int,
    val weekOverWeekDeltaPercent: Int?,
    val last7DaysTrend: List<DailyFocusPoint>,
    val monthlyHourlyDistribution: List<HourlyBucket>,
    val tagBreakdown: List<TagFocusStat>,
    val calendarDays: Map<LocalDate, CalendarDaySummary>
)

object StatsCalculator {

    private val frenchLocale: Locale = Locale.FRENCH

    /** Retourne vrai pour les phases productives comptabilisées dans les statistiques de focus. */
    fun isFocusPhase(phase: TimerPhase): Boolean =
        phase == TimerPhase.WORK || phase == TimerPhase.FREE_TIMER

    fun calculate(
        sessions: List<SessionRecord>,
        period: StatsPeriod,
        displayedMonth: YearMonth,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): StatsSummary {
        val focusSessions = sessions.filter { isFocusPhase(it.phase) }

        val datedSessions = focusSessions.map { record ->
            val zdt = Instant.ofEpochMilli(record.startEpochMs).atZone(zoneId)
            Triple(record, zdt.toLocalDate(), zdt.hour)
        }

        val currentWeekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val currentWeekEnd = currentWeekStart.plusDays(6)
        val prevWeekStart = currentWeekStart.minusWeeks(1)
        val prevWeekEnd = currentWeekStart.minusDays(1)
        val currentMonth = YearMonth.from(today)

        val periodFiltered = datedSessions.filter { (_, date, _) ->
            when (period) {
                StatsPeriod.TODAY -> date == today
                StatsPeriod.WEEK -> !date.isBefore(currentWeekStart) && !date.isAfter(currentWeekEnd)
                StatsPeriod.MONTH -> YearMonth.from(date) == currentMonth
            }
        }

        val totalFocusSeconds = periodFiltered.sumOf { it.first.durationSeconds }
        val totalFocusMinutes = (totalFocusSeconds / 60L).toInt()
        val sessionCount = periodFiltered.size
        val averageSessionMinutes = if (sessionCount > 0) (totalFocusMinutes / sessionCount).coerceAtLeast(1) else 0

        val todayFocusMinutes = (datedSessions
            .filter { (_, date, _) -> date == today }
            .sumOf { it.first.durationSeconds } / 60L).toInt()

        // Calcul du streak (série de jours consécutifs actifs jusqu'à aujourd'hui ou hier)
        val activeDates = datedSessions.map { it.second }.toSet()
        val streak = computeStreak(activeDates, today)

        // Comparaison semaine sur semaine (ISO semaine courante vs précédente)
        val currentWeekMinutes = datedSessions
            .filter { (_, date, _) -> !date.isBefore(currentWeekStart) && !date.isAfter(currentWeekEnd) }
            .sumOf { it.first.durationSeconds } / 60.0
        val prevWeekMinutes = datedSessions
            .filter { (_, date, _) -> !date.isBefore(prevWeekStart) && !date.isAfter(prevWeekEnd) }
            .sumOf { it.first.durationSeconds } / 60.0
        val wowDelta = when {
            prevWeekMinutes <= 0.0 && currentWeekMinutes <= 0.0 -> null
            prevWeekMinutes <= 0.0 -> 100
            else -> (((currentWeekMinutes - prevWeekMinutes) / prevWeekMinutes) * 100.0).roundToInt()
        }

        // Tendance glissante sur 7 jours
        val byDate = datedSessions.groupBy { it.second }
        val trend = (6L downTo 0L).map { offset ->
            val date = today.minusDays(offset)
            val dayEntries = byDate[date].orEmpty()
            val minutes = (dayEntries.sumOf { it.first.durationSeconds } / 60L).toInt()
            val label = date.dayOfWeek.getDisplayName(TextStyle.SHORT, frenchLocale)
                .replace(".", "")
                .take(3)
                .replaceFirstChar { it.uppercase(frenchLocale) }
            DailyFocusPoint(
                date = date,
                shortLabel = label,
                focusMinutes = minutes,
                sessionCount = dayEntries.size
            )
        }

        // Répartition horaire du mois affiché (0h..23h)
        val monthSessions = datedSessions.filter { (_, date, _) -> YearMonth.from(date) == displayedMonth }
        val byHour = monthSessions.groupBy { it.third }
        val hourly = (0..23).map { hour ->
            val minutes = (byHour[hour].orEmpty().sumOf { it.first.durationSeconds } / 60L).toInt()
            HourlyBucket(hour = hour, focusMinutes = minutes)
        }
        val bestHour = hourly.filter { it.focusMinutes > 0 }.maxByOrNull { it.focusMinutes }?.hour

        // Répartition par tag sur la période sélectionnée
        val tagBreakdown = if (totalFocusSeconds <= 0L) {
            emptyList()
        } else {
            periodFiltered
                .groupBy { it.first.tag?.trim()?.takeIf { t -> t.isNotEmpty() } ?: "Sans tag" }
                .map { (tagName, list) ->
                    val secs = list.sumOf { it.first.durationSeconds }
                    val mins = (secs / 60L).toInt().coerceAtLeast(if (secs > 0L) 1 else 0)
                    val pct = ((secs.toDouble() / totalFocusSeconds.toDouble()) * 100.0).roundToInt()
                    TagFocusStat(tag = tagName, focusMinutes = mins, percentage = pct)
                }
                .sortedByDescending { it.focusMinutes }
                .take(5)
        }

        // Détail du calendrier pour le mois affiché (inclut toutes les sessions du mois)
        val allDatedInMonth = sessions
            .map { it to Instant.ofEpochMilli(it.startEpochMs).atZone(zoneId).toLocalDate() }
            .filter { YearMonth.from(it.second) == displayedMonth }
            .groupBy { it.second }
            .mapValues { (date, pairs) ->
                val daySessions = pairs.map { it.first }.sortedByDescending { it.startEpochMs }
                val focusMin = (daySessions.filter { isFocusPhase(it.phase) }
                    .sumOf { it.durationSeconds } / 60L).toInt()
                CalendarDaySummary(
                    date = date,
                    focusMinutes = focusMin,
                    sessions = daySessions
                )
            }

        return StatsSummary(
            totalFocusMinutes = totalFocusMinutes,
            todayFocusMinutes = todayFocusMinutes,
            sessionCount = sessionCount,
            averageSessionMinutes = averageSessionMinutes,
            bestFocusHour = bestHour,
            currentStreakDays = streak,
            weekOverWeekDeltaPercent = wowDelta,
            last7DaysTrend = trend,
            monthlyHourlyDistribution = hourly,
            tagBreakdown = tagBreakdown,
            calendarDays = allDatedInMonth
        )
    }

    fun computeStreak(activeDates: Set<LocalDate>, today: LocalDate): Int {
        if (activeDates.isEmpty()) return 0
        var cursor = when {
            activeDates.contains(today) -> today
            activeDates.contains(today.minusDays(1)) -> today.minusDays(1)
            else -> return 0
        }
        var streak = 0
        while (activeDates.contains(cursor)) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    /** Formate les sessions en CSV compatible tableur sans dépendance externe. */
    fun exportToCsv(
        sessions: List<SessionRecord>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val dateFmt = DateTimeFormatter.ISO_LOCAL_DATE
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss")
        val sb = StringBuilder()
        sb.appendLine("id,date,heure_debut,heure_fin,duree_sec,phase,tache,tag,note")
        sessions.sortedByDescending { it.startEpochMs }.forEach { s ->
            val startZdt = Instant.ofEpochMilli(s.startEpochMs).atZone(zoneId)
            val endZdt = Instant.ofEpochMilli(s.endEpochMs).atZone(zoneId)
            sb.append(s.id).append(',')
                .append(startZdt.format(dateFmt)).append(',')
                .append(startZdt.format(timeFmt)).append(',')
                .append(endZdt.format(timeFmt)).append(',')
                .append(s.durationSeconds).append(',')
                .append(s.phase.name).append(',')
                .append(csvEscape(s.taskTitle.orEmpty())).append(',')
                .append(csvEscape(s.tag.orEmpty())).append(',')
                .appendLine(csvEscape(s.note.orEmpty()))
        }
        return sb.toString()
    }

    /** Formate les sessions en Markdown sobre compatible Obsidian. */
    fun exportToMarkdown(
        sessions: List<SessionRecord>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd")
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
        val sb = StringBuilder()
        sb.appendLine("# Journal FocusTomato")
        sb.appendLine()
        val focusMinutes = sessions.filter { isFocusPhase(it.phase) }.sumOf { it.durationSeconds } / 60L
        sb.appendLine("- **Sessions totales** : ${sessions.size}")
        sb.appendLine("- **Temps concentré** : ${focusMinutes} min")
        sb.appendLine()
        val grouped = sessions.sortedByDescending { it.startEpochMs }
            .groupBy { Instant.ofEpochMilli(it.startEpochMs).atZone(zoneId).toLocalDate() }
        grouped.forEach { (date, list) ->
            sb.appendLine("## ${date.format(dateFmt)}")
            sb.appendLine()
            list.forEach { s ->
                val startStr = Instant.ofEpochMilli(s.startEpochMs).atZone(zoneId).format(timeFmt)
                val minStr = "${maxOf(1L, s.durationSeconds / 60L)} min"
                val phaseFr = when (s.phase) {
                    TimerPhase.WORK -> "Concentration"
                    TimerPhase.SHORT_BREAK -> "Pause courte"
                    TimerPhase.LONG_BREAK -> "Pause longue"
                    TimerPhase.FREE_TIMER -> "Chrono libre"
                }
                val taskPart = s.taskTitle?.takeIf { it.isNotBlank() }?.let { " · **$it**" }.orEmpty()
                val tagPart = s.tag?.takeIf { it.isNotBlank() }?.let { " #$it" }.orEmpty()
                val notePart = s.note?.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
                sb.appendLine("- `$startStr` [$phaseFr · $minStr]$taskPart$tagPart$notePart")
            }
            sb.appendLine()
        }
        return sb.toString()
    }

    private fun csvEscape(value: String): String {
        val escaped = value.replace("\"", "\"\"").replace("\n", " ").replace("\r", "")
        return "\"$escaped\""
    }
}
