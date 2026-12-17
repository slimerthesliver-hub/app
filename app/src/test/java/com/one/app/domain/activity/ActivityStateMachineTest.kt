package com.one.app.domain.activity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActivityStateMachineTest {

    @Test
    fun `start pause resume and complete tracks net duration and segments`() {
        val started = ActivityStateMachine.start(ActivityType.RUNNING, nowMillis = 1_000L)
        assertEquals(ActivityStatus.RECORDING, started.status)
        assertEquals(0, started.currentSegmentIndex)
        assertEquals(0L, started.activeDurationMillis)

        // 10s gravando
        val paused = ActivityStateMachine.pause(started, nowMillis = 11_000L)
        assertEquals(ActivityStatus.PAUSED, paused.status)
        assertEquals(10_000L, paused.activeDurationMillis)
        assertNull(paused.lastResumedAtMillis)
        assertEquals(10_000L, ActivityStateMachine.computeElapsedDurationMillis(paused, nowMillis = 99_000L))

        // 50s pausado (não devem entrar na duração líquida)
        val resumed = ActivityStateMachine.resume(paused, nowMillis = 61_000L)
        assertEquals(ActivityStatus.RECORDING, resumed.status)
        assertEquals(1, resumed.currentSegmentIndex)
        assertEquals(10_000L, resumed.activeDurationMillis)
        assertEquals(61_000L, resumed.lastResumedAtMillis)

        // +5s gravando
        val completed = ActivityStateMachine.complete(resumed, nowMillis = 66_000L)
        assertEquals(ActivityStatus.COMPLETED, completed.status)
        assertEquals(15_000L, completed.activeDurationMillis)
        assertEquals(66_000L, completed.endedAtMillis)
        assertNull(completed.lastResumedAtMillis)
    }

    @Test
    fun `interrupted session can be resumed or completed cleanly`() {
        val started = ActivityStateMachine.start(ActivityType.CYCLING, nowMillis = 1_000L)
        val interrupted = ActivityStateMachine.markInterrupted(started, nowMillis = 21_000L)
        assertEquals(ActivityStatus.INTERRUPTED, interrupted.status)
        assertEquals(20_000L, interrupted.activeDurationMillis)

        val resumed = ActivityStateMachine.resume(interrupted, nowMillis = 100_000L)
        assertEquals(ActivityStatus.RECORDING, resumed.status)
        assertEquals(1, resumed.currentSegmentIndex)

        val completedFromInterrupted = ActivityStateMachine.complete(interrupted, nowMillis = 100_000L)
        assertEquals(ActivityStatus.COMPLETED, completedFromInterrupted.status)
        assertEquals(20_000L, completedFromInterrupted.activeDurationMillis)
    }

    @Test(expected = IllegalStateException::class)
    fun `cannot pause an already paused session`() {
        val started = ActivityStateMachine.start(ActivityType.RUNNING, nowMillis = 1_000L)
        val paused = ActivityStateMachine.pause(started, nowMillis = 2_000L)
        ActivityStateMachine.pause(paused, nowMillis = 3_000L)
    }

    @Test(expected = IllegalStateException::class)
    fun `cannot complete an already completed session`() {
        val started = ActivityStateMachine.start(ActivityType.RUNNING, nowMillis = 1_000L)
        val completed = ActivityStateMachine.complete(started, nowMillis = 5_000L)
        ActivityStateMachine.complete(completed, nowMillis = 6_000L)
    }
}
