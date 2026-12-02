package com.example.mpa_android.model

/**
 * Progress of one AI call (Part B 2). Failures are not stored; only [AIText] is cached.
 * The key error and the help card are not calls: the screen reads them from the connection and the entries.
 */
sealed interface HomeAIPhase {
    data object Idle : HomeAIPhase
    data object Loading : HomeAIPhase
    data class Loaded(override val text: AIText) : HomeAIPhase
    data object Failed : HomeAIPhase
    /** Three failures in a row today: "오늘은 쉬어 갈게요". */
    data object Resting : HomeAIPhase

    val text: AIText? get() = null
}