/**
 * Machine à états pure du minuteur Pomodoro et du chronomètre libre.
 * Aucune dépendance Android : le temps restant est toujours calculé à partir
 * des horodatages (timestamps) pour éviter toute dérive en arrière-plan.
 */
package com.example.core

import kotlin.math.max

enum class TimerPhase {
    WORK,
    SHORT_BREAK,
    LONG_BREAK,
    FREE_TIMER
}

enum class TimerStatus {
    IDLE,
    RUNNING,
    PAUSED
}

data class PomodoroConfig(
    val workMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val cyclesBeforeLongBreak: Int = 4,
    val longBreakEnabled: Boolean = true,
    val autoStartBreak: Boolean = false,
    val autoStartWork: Boolean = false
) {
    /** Retourne une configuration bornée selon les limites produit. */
    fun clamped(): PomodoroConfig = copy(
        workMinutes = workMinutes.coerceIn(MIN_WORK_MINUTES, MAX_WORK_MINUTES),
        shortBreakMinutes = shortBreakMinutes.coerceIn(MIN_SHORT_BREAK_MINUTES, MAX_SHORT_BREAK_MINUTES),
        longBreakMinutes = longBreakMinutes.coerceIn(MIN_LONG_BREAK_MINUTES, MAX_LONG_BREAK_MINUTES),
        cyclesBeforeLongBreak = cyclesBeforeLongBreak.coerceIn(MIN_CYCLES, MAX_CYCLES)
    )

    fun durationMsFor(phase: TimerPhase): Long = when (phase) {
        TimerPhase.WORK -> workMinutes.coerceIn(MIN_WORK_MINUTES, MAX_WORK_MINUTES) * 60_000L
        TimerPhase.SHORT_BREAK -> shortBreakMinutes.coerceIn(MIN_SHORT_BREAK_MINUTES, MAX_SHORT_BREAK_MINUTES) * 60_000L
        TimerPhase.LONG_BREAK -> longBreakMinutes.coerceIn(MIN_LONG_BREAK_MINUTES, MAX_LONG_BREAK_MINUTES) * 60_000L
        TimerPhase.FREE_TIMER -> 0L
    }

    companion object {
        const val MIN_WORK_MINUTES = 1
        const val MAX_WORK_MINUTES = 180
        const val MIN_SHORT_BREAK_MINUTES = 1
        const val MAX_SHORT_BREAK_MINUTES = 30
        const val MIN_LONG_BREAK_MINUTES = 10
        const val MAX_LONG_BREAK_MINUTES = 15
        const val MIN_CYCLES = 2
        const val MAX_CYCLES = 8
    }
}

data class CompletedPhaseEvent(
    val phase: TimerPhase,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val durationSeconds: Long,
    val taskId: Long?,
    val naturalCompletion: Boolean
)

data class TimerSnapshot(
    val phase: TimerPhase,
    val status: TimerStatus,
    val targetEndEpochMs: Long,
    val remainingOnPauseMs: Long,
    val phaseStartEpochMs: Long,
    val freeSegmentStartEpochMs: Long,
    val freeAccumulatedOnPauseMs: Long,
    val completedWorkCycles: Int,
    val isFreeTimerMode: Boolean,
    val activeTaskId: Long?,
    val activeTaskTitle: String?,
    val overrideTotalPhaseMs: Long? = null
)

data class PomodoroState(
    val phase: TimerPhase = TimerPhase.WORK,
    val status: TimerStatus = TimerStatus.IDLE,
    val remainingMs: Long = 25 * 60_000L,
    val elapsedMs: Long = 0L,
    val totalPhaseMs: Long = 25 * 60_000L,
    val completedWorkCycles: Int = 0,
    val cyclesBeforeLongBreak: Int = 4,
    val longBreakEnabled: Boolean = true,
    val isFreeTimerMode: Boolean = false,
    val activeTaskId: Long? = null,
    val activeTaskTitle: String? = null,
    val targetEndEpochMs: Long = 0L,
    val phaseStartEpochMs: Long = 0L
) {
    val progress: Float
        get() = when {
            isFreeTimerMode || phase == TimerPhase.FREE_TIMER -> 0f
            totalPhaseMs <= 0L -> 0f
            else -> (elapsedMs.toFloat() / totalPhaseMs.toFloat()).coerceIn(0f, 1f)
        }
}

class PomodoroEngine(
    initialConfig: PomodoroConfig = PomodoroConfig()
) {
    private var config: PomodoroConfig = initialConfig.clamped()
    private var phase: TimerPhase = TimerPhase.WORK
    private var status: TimerStatus = TimerStatus.IDLE
    private var completedWorkCycles: Int = 0
    private var isFreeTimerMode: Boolean = false

    private var targetEndEpochMs: Long = 0L
    private var remainingOnPauseMs: Long = config.durationMsFor(TimerPhase.WORK)
    private var phaseStartEpochMs: Long = 0L
    private var overrideTotalPhaseMs: Long? = null

    private var freeSegmentStartEpochMs: Long = 0L
    private var freeAccumulatedOnPauseMs: Long = 0L

    private var activeTaskId: Long? = null
    private var activeTaskTitle: String? = null

    fun currentConfig(): PomodoroConfig = config

    fun currentState(nowMs: Long): PomodoroState {
        val totalMs = effectiveTotalMs()
        return if (isFreeTimerMode || phase == TimerPhase.FREE_TIMER) {
            val elapsed = when (status) {
                TimerStatus.IDLE -> 0L
                TimerStatus.PAUSED -> freeAccumulatedOnPauseMs
                TimerStatus.RUNNING -> freeAccumulatedOnPauseMs + max(0L, nowMs - freeSegmentStartEpochMs)
            }
            PomodoroState(
                phase = TimerPhase.FREE_TIMER,
                status = status,
                remainingMs = 0L,
                elapsedMs = elapsed,
                totalPhaseMs = 0L,
                completedWorkCycles = completedWorkCycles,
                cyclesBeforeLongBreak = config.cyclesBeforeLongBreak,
                longBreakEnabled = config.longBreakEnabled,
                isFreeTimerMode = true,
                activeTaskId = activeTaskId,
                activeTaskTitle = activeTaskTitle,
                targetEndEpochMs = 0L,
                phaseStartEpochMs = phaseStartEpochMs
            )
        } else {
            val remaining = when (status) {
                TimerStatus.IDLE -> totalMs
                TimerStatus.PAUSED -> remainingOnPauseMs.coerceIn(0L, totalMs)
                TimerStatus.RUNNING -> max(0L, targetEndEpochMs - nowMs)
            }
            val elapsed = max(0L, totalMs - remaining)
            PomodoroState(
                phase = phase,
                status = status,
                remainingMs = remaining,
                elapsedMs = elapsed,
                totalPhaseMs = totalMs,
                completedWorkCycles = completedWorkCycles,
                cyclesBeforeLongBreak = config.cyclesBeforeLongBreak,
                longBreakEnabled = config.longBreakEnabled,
                isFreeTimerMode = false,
                activeTaskId = activeTaskId,
                activeTaskTitle = activeTaskTitle,
                targetEndEpochMs = targetEndEpochMs,
                phaseStartEpochMs = phaseStartEpochMs
            )
        }
    }

    /** Démarre depuis IDLE ou reprend depuis PAUSED sans dérive temporelle. */
    fun start(nowMs: Long): PomodoroState {
        if (status == TimerStatus.RUNNING) return currentState(nowMs)

        if (isFreeTimerMode || phase == TimerPhase.FREE_TIMER) {
            if (status == TimerStatus.IDLE) {
                phase = TimerPhase.FREE_TIMER
                phaseStartEpochMs = nowMs
                freeAccumulatedOnPauseMs = 0L
            }
            freeSegmentStartEpochMs = nowMs
            status = TimerStatus.RUNNING
            return currentState(nowMs)
        }

        val totalMs = effectiveTotalMs()
        if (status == TimerStatus.IDLE) {
            remainingOnPauseMs = totalMs
            phaseStartEpochMs = nowMs
            targetEndEpochMs = nowMs + totalMs
        } else {
            val clampedRemaining = remainingOnPauseMs.coerceIn(0L, totalMs)
            targetEndEpochMs = nowMs + clampedRemaining
            phaseStartEpochMs = nowMs - (totalMs - clampedRemaining)
        }
        status = TimerStatus.RUNNING
        return currentState(nowMs)
    }

    /** Met le minuteur en pause en figeant le temps restant (ou écoulé en chrono libre). */
    fun pause(nowMs: Long): PomodoroState {
        if (status != TimerStatus.RUNNING) return currentState(nowMs)

        if (isFreeTimerMode || phase == TimerPhase.FREE_TIMER) {
            freeAccumulatedOnPauseMs += max(0L, nowMs - freeSegmentStartEpochMs)
            freeSegmentStartEpochMs = 0L
            status = TimerStatus.PAUSED
            return currentState(nowMs)
        }

        remainingOnPauseMs = max(0L, targetEndEpochMs - nowMs)
        targetEndEpochMs = 0L
        status = TimerStatus.PAUSED
        return currentState(nowMs)
    }

    /** Réinitialise la phase en cours à IDLE. */
    fun reset(nowMs: Long): PomodoroState {
        status = TimerStatus.IDLE
        overrideTotalPhaseMs = null
        targetEndEpochMs = 0L
        phaseStartEpochMs = 0L
        freeSegmentStartEpochMs = 0L
        freeAccumulatedOnPauseMs = 0L
        if (!isFreeTimerMode) {
            remainingOnPauseMs = config.durationMsFor(phase)
        }
        return currentState(nowMs)
    }

    /**
     * Passe à la phase suivante sans compter de cycle complété si la phase WORK est écourtée.
     * En mode chrono libre, réinitialise le chrono.
     */
    fun skip(nowMs: Long): PomodoroState {
        if (isFreeTimerMode || phase == TimerPhase.FREE_TIMER) {
            return reset(nowMs)
        }
        overrideTotalPhaseMs = null
        val nextPhase = when (phase) {
            TimerPhase.WORK -> TimerPhase.SHORT_BREAK
            TimerPhase.SHORT_BREAK -> TimerPhase.WORK
            TimerPhase.LONG_BREAK -> {
                completedWorkCycles = 0
                TimerPhase.WORK
            }
            TimerPhase.FREE_TIMER -> TimerPhase.WORK
        }
        phase = nextPhase
        status = TimerStatus.IDLE
        targetEndEpochMs = 0L
        phaseStartEpochMs = 0L
        remainingOnPauseMs = config.durationMsFor(nextPhase)
        return currentState(nowMs)
    }

    /**
     * Évalue l'horodatage courant. Si le décompte a atteint zéro, retourne un événement
     * de fin de phase et prépare la phase suivante en état IDLE.
     */
    fun tick(nowMs: Long): CompletedPhaseEvent? {
        if (status != TimerStatus.RUNNING) return null
        if (isFreeTimerMode || phase == TimerPhase.FREE_TIMER) return null

        if (nowMs < targetEndEpochMs) return null

        val finishedPhase = phase
        val totalMs = effectiveTotalMs()
        val endMs = targetEndEpochMs
        val startMs = if (phaseStartEpochMs > 0L) phaseStartEpochMs else (endMs - totalMs)
        val event = CompletedPhaseEvent(
            phase = finishedPhase,
            startEpochMs = startMs,
            endEpochMs = endMs,
            durationSeconds = max(1L, totalMs / 1000L),
            taskId = if (finishedPhase == TimerPhase.WORK) activeTaskId else null,
            naturalCompletion = true
        )

        overrideTotalPhaseMs = null
        when (finishedPhase) {
            TimerPhase.WORK -> {
                completedWorkCycles += 1
                phase = if (config.longBreakEnabled && completedWorkCycles >= config.cyclesBeforeLongBreak) {
                    TimerPhase.LONG_BREAK
                } else {
                    if (!config.longBreakEnabled && completedWorkCycles >= config.cyclesBeforeLongBreak) {
                        completedWorkCycles = 0
                    }
                    TimerPhase.SHORT_BREAK
                }
            }
            TimerPhase.SHORT_BREAK -> {
                phase = TimerPhase.WORK
            }
            TimerPhase.LONG_BREAK -> {
                completedWorkCycles = 0
                phase = TimerPhase.WORK
            }
            TimerPhase.FREE_TIMER -> {
                phase = TimerPhase.WORK
            }
        }

        val nextTotalMs = config.durationMsFor(phase)
        val shouldAutoStart = when (finishedPhase) {
            TimerPhase.WORK -> config.autoStartBreak
            TimerPhase.SHORT_BREAK, TimerPhase.LONG_BREAK -> config.autoStartWork
            TimerPhase.FREE_TIMER -> false
        }

        if (shouldAutoStart && nextTotalMs > 0L) {
            status = TimerStatus.RUNNING
            phaseStartEpochMs = endMs
            targetEndEpochMs = endMs + nextTotalMs
            remainingOnPauseMs = nextTotalMs
        } else {
            status = TimerStatus.IDLE
            targetEndEpochMs = 0L
            phaseStartEpochMs = 0L
            remainingOnPauseMs = nextTotalMs
        }
        return event
    }

    /** Prolonge la phase Pomodoro en cours de N minutes sans interrompre la session. */
    fun extendCurrentPhase(additionalMinutes: Int, nowMs: Long): PomodoroState {
        if (isFreeTimerMode || phase == TimerPhase.FREE_TIMER) return currentState(nowMs)
        if (additionalMinutes <= 0) return currentState(nowMs)
        val addMs = additionalMinutes * 60_000L
        val currentTotal = effectiveTotalMs()
        overrideTotalPhaseMs = currentTotal + addMs
        when (status) {
            TimerStatus.RUNNING -> {
                targetEndEpochMs += addMs
            }
            TimerStatus.PAUSED -> {
                remainingOnPauseMs += addMs
            }
            TimerStatus.IDLE -> {
                remainingOnPauseMs = currentTotal + addMs
            }
        }
        return currentState(nowMs)
    }

    /** Termine manuellement le chronomètre libre et produit un événement enregistrable. */
    fun finishFreeTimer(nowMs: Long): CompletedPhaseEvent? {
        if (!isFreeTimerMode && phase != TimerPhase.FREE_TIMER) return null
        val elapsedMs = when (status) {
            TimerStatus.IDLE -> 0L
            TimerStatus.PAUSED -> freeAccumulatedOnPauseMs
            TimerStatus.RUNNING -> freeAccumulatedOnPauseMs + max(0L, nowMs - freeSegmentStartEpochMs)
        }
        val startMs = if (phaseStartEpochMs > 0L) phaseStartEpochMs else (nowMs - elapsedMs)
        reset(nowMs)
        if (elapsedMs < 1000L) return null
        return CompletedPhaseEvent(
            phase = TimerPhase.FREE_TIMER,
            startEpochMs = startMs,
            endEpochMs = nowMs,
            durationSeconds = elapsedMs / 1000L,
            taskId = activeTaskId,
            naturalCompletion = true
        )
    }

    /** Lance directement une phase avec une durée personnalisée (ex : raccourcis système). */
    fun startQuickPreset(
        targetPhase: TimerPhase,
        durationMinutes: Int,
        nowMs: Long
    ): PomodoroState {
        isFreeTimerMode = false
        phase = targetPhase
        val customMs = durationMinutes.coerceIn(1, PomodoroConfig.MAX_WORK_MINUTES) * 60_000L
        overrideTotalPhaseMs = customMs
        remainingOnPauseMs = customMs
        phaseStartEpochMs = nowMs
        targetEndEpochMs = nowMs + customMs
        status = TimerStatus.RUNNING
        return currentState(nowMs)
    }

    fun setFreeTimerMode(enabled: Boolean, nowMs: Long): PomodoroState {
        if (isFreeTimerMode == enabled) return currentState(nowMs)
        isFreeTimerMode = enabled
        overrideTotalPhaseMs = null
        status = TimerStatus.IDLE
        targetEndEpochMs = 0L
        phaseStartEpochMs = 0L
        freeSegmentStartEpochMs = 0L
        freeAccumulatedOnPauseMs = 0L
        phase = if (enabled) TimerPhase.FREE_TIMER else TimerPhase.WORK
        remainingOnPauseMs = if (enabled) 0L else config.durationMsFor(TimerPhase.WORK)
        return currentState(nowMs)
    }

    fun updateConfig(newConfig: PomodoroConfig, nowMs: Long): PomodoroState {
        config = newConfig.clamped()
        if (status == TimerStatus.IDLE && !isFreeTimerMode) {
            overrideTotalPhaseMs = null
            remainingOnPauseMs = config.durationMsFor(phase)
        }
        return currentState(nowMs)
    }

    fun setActiveTask(taskId: Long?, taskTitle: String?) {
        activeTaskId = taskId
        activeTaskTitle = taskTitle
    }

    fun toSnapshot(): TimerSnapshot = TimerSnapshot(
        phase = phase,
        status = status,
        targetEndEpochMs = targetEndEpochMs,
        remainingOnPauseMs = remainingOnPauseMs,
        phaseStartEpochMs = phaseStartEpochMs,
        freeSegmentStartEpochMs = freeSegmentStartEpochMs,
        freeAccumulatedOnPauseMs = freeAccumulatedOnPauseMs,
        completedWorkCycles = completedWorkCycles,
        isFreeTimerMode = isFreeTimerMode,
        activeTaskId = activeTaskId,
        activeTaskTitle = activeTaskTitle,
        overrideTotalPhaseMs = overrideTotalPhaseMs
    )

    fun restoreFromSnapshot(snapshot: TimerSnapshot, nowMs: Long): PomodoroState {
        phase = snapshot.phase
        status = snapshot.status
        targetEndEpochMs = snapshot.targetEndEpochMs
        remainingOnPauseMs = snapshot.remainingOnPauseMs
        phaseStartEpochMs = snapshot.phaseStartEpochMs
        freeSegmentStartEpochMs = snapshot.freeSegmentStartEpochMs
        freeAccumulatedOnPauseMs = snapshot.freeAccumulatedOnPauseMs
        completedWorkCycles = snapshot.completedWorkCycles.coerceIn(0, config.cyclesBeforeLongBreak)
        isFreeTimerMode = snapshot.isFreeTimerMode
        activeTaskId = snapshot.activeTaskId
        activeTaskTitle = snapshot.activeTaskTitle
        overrideTotalPhaseMs = snapshot.overrideTotalPhaseMs
        return currentState(nowMs)
    }

    private fun effectiveTotalMs(): Long =
        overrideTotalPhaseMs ?: config.durationMsFor(phase)
}
