package com.mohai.app.domain.companion

enum class CompanionAnimation {
    IDLE,
    GREETING,
    TALKING,
    LISTENING,
    LAUGHING
}

data class CompanionState(
    val isVisible: Boolean = true,
    val isListeningEnabled: Boolean = false,
    val isDragging: Boolean = false,
    val animation: CompanionAnimation = CompanionAnimation.IDLE
)

sealed interface CompanionEvent {
    data object DragStarted : CompanionEvent
    data object DragEnded : CompanionEvent
    data object HideRequested : CompanionEvent
    data object ShowRequested : CompanionEvent
    data object WakePhraseDetected : CompanionEvent
    data object Tapped : CompanionEvent
    data object SpeechStarted : CompanionEvent
    data object SpeechEnded : CompanionEvent
    data object ListeningEnabled : CompanionEvent
    data object ListeningDisabled : CompanionEvent
}

/**
 * Pure state reducer. Android services, microphone access, and UI rendering
 * remain outside the domain layer so this behavior is easy to test.
 */
object CompanionStateReducer {
    fun reduce(state: CompanionState, event: CompanionEvent): CompanionState =
        when (event) {
            CompanionEvent.DragStarted -> state.copy(isDragging = true)
            CompanionEvent.DragEnded -> state.copy(isDragging = false)
            CompanionEvent.HideRequested -> state.copy(
                isVisible = false,
                animation = CompanionAnimation.IDLE
            )
            CompanionEvent.ShowRequested -> state.copy(
                isVisible = true,
                animation = CompanionAnimation.GREETING
            )
            CompanionEvent.WakePhraseDetected -> {
                if (state.isListeningEnabled) {
                    state.copy(
                        isVisible = true,
                        animation = CompanionAnimation.GREETING
                    )
                } else {
                    state
                }
            }
            CompanionEvent.Tapped -> if (state.isVisible) {
                state.copy(animation = CompanionAnimation.GREETING)
            } else state
            CompanionEvent.SpeechStarted -> if (state.isVisible) {
                state.copy(animation = CompanionAnimation.TALKING)
            } else state
            CompanionEvent.SpeechEnded -> state.copy(animation = CompanionAnimation.IDLE)
            CompanionEvent.ListeningEnabled -> state.copy(isListeningEnabled = true)
            CompanionEvent.ListeningDisabled -> state.copy(isListeningEnabled = false)
        }
}
