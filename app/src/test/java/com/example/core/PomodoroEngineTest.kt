/**
 * Suite de tests JUnit complète pour vérifier PomodoroEngine :
 * cycle complet jusqu'à la pause longue, pause/reprise sans dérive, skip, reset,
 * désactivation de la pause longue et mode chrono libre.
 */
package com.example.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PomodoroEngineTest {

    @Test
    fun `initial state reflects config work duration`() {
        val engine = PomodoroEngine(PomodoroConfig(workMinutes = 25, cyclesBeforeLongBreak = 4))
        val state = engine.currentState(nowMs = 1_000L)

        assertEquals(TimerPhase.WORK, state.phase)
        assertEquals(TimerStatus.IDLE, state.status)
        assertEquals(25 * 60_000L, state.remainingMs)
        assertEquals(0, state.completedWorkCycles)
    }

    @Test
    fun `config clamping enforces valid bounds`() {
        val clamped = PomodoroConfig(
            workMinutes = 999,
            shortBreakMinutes = 0,
            longBreakMinutes = 99,
            cyclesBeforeLongBreak = 1
        ).clamped()

        assertEquals(180, clamped.workMinutes)
        assertEquals(1, clamped.shortBreakMinutes)
        assertEquals(15, clamped.longBreakMinutes)
        assertEquals(2, clamped.cyclesBeforeLongBreak)
    }

    @Test
    fun `timestamp calculation avoids drift across background ticks`() {
        val engine = PomodoroEngine(PomodoroConfig(workMinutes = 10))
        val t0 = 100_000L
        engine.start(t0)

        // Saut direct de 3 minutes et 15 secondes sans tick intermédiaire
        val tJump = t0 + 195_000L
        assertNull(engine.tick(tJump))
        val state = engine.currentState(tJump)

        assertEquals(TimerStatus.RUNNING, state.status)
        assertEquals((10 * 60_000L) - 195_000L, state.remainingMs)
        assertEquals(195_000L, state.elapsedMs)
    }

    @Test
    fun `pause and resume preserves exact remaining time`() {
        val engine = PomodoroEngine(PomodoroConfig(workMinutes = 5))
        val t0 = 1_000L
        engine.start(t0)

        // Pause après 2 minutes
        val paused = engine.pause(t0 + 120_000L)
        assertEquals(TimerStatus.PAUSED, paused.status)
        assertEquals(180_000L, paused.remainingMs)

        // Temps qui passe pendant la pause ne doit pas modifier remainingMs
        assertEquals(180_000L, engine.currentState(t0 + 500_000L).remainingMs)

        // Reprise à t = 600_000
        val tResume = t0 + 600_000L
        val resumed = engine.start(tResume)
        assertEquals(TimerStatus.RUNNING, resumed.status)
        assertEquals(180_000L, resumed.remainingMs)

        // Fin attendue exactement 180s après tResume
        assertNull(engine.tick(tResume + 179_999L))
        val event = engine.tick(tResume + 180_000L)
        assertNotNull(event)
        assertEquals(TimerPhase.WORK, event!!.phase)
        assertEquals(300L, event.durationSeconds)
    }

    @Test
    fun `full 4-cycle sequence triggers long break and resets cycle count afterwards`() {
        val config = PomodoroConfig(
            workMinutes = 1,
            shortBreakMinutes = 1,
            longBreakMinutes = 10,
            cyclesBeforeLongBreak = 4,
            longBreakEnabled = true
        )
        val engine = PomodoroEngine(config)
        var now = 0L

        // Cycles 1, 2, 3 -> pause courte
        repeat(3) { cycleIndex ->
            assertEquals(TimerPhase.WORK, engine.currentState(now).phase)
            engine.start(now)
            now += 60_000L
            val workEvent = engine.tick(now)
            assertNotNull(workEvent)
            assertEquals(TimerPhase.WORK, workEvent!!.phase)

            val afterWork = engine.currentState(now)
            assertEquals(cycleIndex + 1, afterWork.completedWorkCycles)
            assertEquals(TimerPhase.SHORT_BREAK, afterWork.phase)
            assertEquals(TimerStatus.IDLE, afterWork.status)

            // Pause courte
            engine.start(now)
            now += 60_000L
            val breakEvent = engine.tick(now)
            assertNotNull(breakEvent)
            assertEquals(TimerPhase.SHORT_BREAK, breakEvent!!.phase)
            assertEquals(TimerPhase.WORK, engine.currentState(now).phase)
        }

        // Cycle 4 -> pause longue !
        engine.start(now)
        now += 60_000L
        val fourthWorkEvent = engine.tick(now)
        assertNotNull(fourthWorkEvent)
        val beforeLongBreak = engine.currentState(now)
        assertEquals(4, beforeLongBreak.completedWorkCycles)
        assertEquals(TimerPhase.LONG_BREAK, beforeLongBreak.phase)
        assertEquals(10 * 60_000L, beforeLongBreak.remainingMs)

        // Fin de la pause longue -> retour à WORK avec cycles remis à 0
        engine.start(now)
        now += 10 * 60_000L
        val longBreakEvent = engine.tick(now)
        assertNotNull(longBreakEvent)
        assertEquals(TimerPhase.LONG_BREAK, longBreakEvent!!.phase)

        val nextCycleState = engine.currentState(now)
        assertEquals(TimerPhase.WORK, nextCycleState.phase)
        assertEquals(0, nextCycleState.completedWorkCycles)
    }

    @Test
    fun `disabled long break transitions to short break on final cycle`() {
        val engine = PomodoroEngine(
            PomodoroConfig(
                workMinutes = 1,
                shortBreakMinutes = 2,
                cyclesBeforeLongBreak = 2,
                longBreakEnabled = false
            )
        )
        var now = 0L

        // Cycle 1
        engine.start(now)
        now += 60_000L
        engine.tick(now)
        assertEquals(TimerPhase.SHORT_BREAK, engine.currentState(now).phase)
        engine.start(now)
        now += 120_000L
        engine.tick(now)

        // Cycle 2 -> pause courte car pause longue désactivée
        engine.start(now)
        now += 60_000L
        engine.tick(now)
        val afterSecond = engine.currentState(now)
        assertEquals(TimerPhase.SHORT_BREAK, afterSecond.phase)
        assertEquals(0, afterSecond.completedWorkCycles)
    }

    @Test
    fun `skip work moves to short break without incrementing cycle count`() {
        val engine = PomodoroEngine(PomodoroConfig(workMinutes = 25, shortBreakMinutes = 5))
        engine.start(1_000L)
        val afterSkip = engine.skip(10_000L)

        assertEquals(TimerPhase.SHORT_BREAK, afterSkip.phase)
        assertEquals(TimerStatus.IDLE, afterSkip.status)
        assertEquals(0, afterSkip.completedWorkCycles)

        val backToWork = engine.skip(20_000L)
        assertEquals(TimerPhase.WORK, backToWork.phase)
    }

    @Test
    fun `reset returns running or paused phase to full duration idle`() {
        val engine = PomodoroEngine(PomodoroConfig(workMinutes = 25))
        engine.setActiveTask(42L, "Rédiger les specs")
        engine.start(1_000L)
        engine.pause(61_000L)

        val resetState = engine.reset(70_000L)
        assertEquals(TimerPhase.WORK, resetState.phase)
        assertEquals(TimerStatus.IDLE, resetState.status)
        assertEquals(25 * 60_000L, resetState.remainingMs)
        assertEquals(42L, resetState.activeTaskId)
    }

    @Test
    fun `free timer counts upwards and saves elapsed duration on finish`() {
        val engine = PomodoroEngine()
        engine.setFreeTimerMode(true, 0L)
        engine.setActiveTask(7L, "Lecture libre")

        engine.start(10_000L)
        val running = engine.currentState(55_000L)
        assertTrue(running.isFreeTimerMode)
        assertEquals(45_000L, running.elapsedMs)

        engine.pause(70_000L) // 60s écoulées
        engine.start(100_000L)
        val event = engine.finishFreeTimer(130_000L) // +30s = 90s total

        assertNotNull(event)
        assertEquals(TimerPhase.FREE_TIMER, event!!.phase)
        assertEquals(90L, event.durationSeconds)
        assertEquals(7L, event.taskId)
        assertEquals(TimerStatus.IDLE, engine.currentState(130_000L).status)
    }

    @Test
    fun `autoStartBreak and autoStartWork chain phases automatically`() {
        val engine = PomodoroEngine(
            PomodoroConfig(
                workMinutes = 1,
                shortBreakMinutes = 1,
                autoStartBreak = true,
                autoStartWork = true
            )
        )
        engine.start(0L)
        val workDone = engine.tick(60_000L)
        assertNotNull(workDone)
        val breakState = engine.currentState(60_000L)
        assertEquals(TimerPhase.SHORT_BREAK, breakState.phase)
        assertEquals(TimerStatus.RUNNING, breakState.status)
        assertEquals(60_000L, breakState.remainingMs)

        val breakDone = engine.tick(120_000L)
        assertNotNull(breakDone)
        val nextWorkState = engine.currentState(120_000L)
        assertEquals(TimerPhase.WORK, nextWorkState.phase)
        assertEquals(TimerStatus.RUNNING, nextWorkState.status)
    }

    @Test
    fun `extendCurrentPhase adds minutes without resetting elapsed time`() {
        val engine = PomodoroEngine(PomodoroConfig(workMinutes = 10))
        engine.start(0L)
        val extended = engine.extendCurrentPhase(5, 120_000L) // +5 min après 2 min écoulées

        assertEquals(TimerStatus.RUNNING, extended.status)
        assertEquals(15 * 60_000L, extended.totalPhaseMs)
        assertEquals(13 * 60_000L, extended.remainingMs)
    }
}
