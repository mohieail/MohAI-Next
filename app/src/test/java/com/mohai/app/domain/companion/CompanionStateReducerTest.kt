package com.mohai.app.domain.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionStateReducerTest {
    @Test
    fun hiddenCompanionReturnsOnlyAfterEnabledWakePhrase() {
        val hidden = CompanionState(isVisible = false)
        val ignored = CompanionStateReducer.reduce(hidden, CompanionEvent.WakePhraseDetected)
        assertFalse(ignored.isVisible)

        val listening = CompanionStateReducer.reduce(hidden, CompanionEvent.ListeningEnabled)
        val shown = CompanionStateReducer.reduce(listening, CompanionEvent.WakePhraseDetected)
        assertTrue(shown.isVisible)
        assertEquals(CompanionAnimation.GREETING, shown.animation)
    }

    @Test
    fun hideAndShowUpdateVisibilityAndAnimation() {
        val hidden = CompanionStateReducer.reduce(
            CompanionState(),
            CompanionEvent.HideRequested
        )
        assertFalse(hidden.isVisible)

        val shown = CompanionStateReducer.reduce(hidden, CompanionEvent.ShowRequested)
        assertTrue(shown.isVisible)
        assertEquals(CompanionAnimation.GREETING, shown.animation)
    }

    @Test
    fun dragStateIsIndependentFromVisibility() {
        val dragging = CompanionStateReducer.reduce(
            CompanionState(),
            CompanionEvent.DragStarted
        )
        assertTrue(dragging.isDragging)

        val released = CompanionStateReducer.reduce(dragging, CompanionEvent.DragEnded)
        assertFalse(released.isDragging)
        assertTrue(released.isVisible)
    }
}
