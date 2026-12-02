package com.example.mpa_android.model

/** State of one AI card (Part B 2). Failures are not stored; only [AIText] is cached. */
sealed interface HomeAIPhase {
    data object Idle : HomeAIPhase
    data object Loading : HomeAIPhase
    data class Loaded(override val text: AIText) : HomeAIPhase
    data object Failed : HomeAIPhase
    /** Three failures in a row today: "오늘은 쉬어 갈게요". */
    data object Resting : HomeAIPhase
    data object KeyError : HomeAIPhase
    /** Recent entries look distressing: the help resource card replaces the advice. */
    data object Sensitive : HomeAIPhase

    val text: AIText? get() = null
}