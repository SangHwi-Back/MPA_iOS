// [NO AC] Spec: specs/settings/SCREEN_SPEC.md
package com.example.mpa_android.data.ai

import android.content.SharedPreferences

/** The "기기 내장 AI 사용" switch and whether its first-launch default was applied (9). */
interface OnDeviceAIPreferences {
    var isEnabled: Boolean
    var isDefaultApplied: Boolean
}

class SharedPreferencesOnDeviceAIPreferences(private val preferences: SharedPreferences) : OnDeviceAIPreferences {
    override var isEnabled: Boolean
        get() = preferences.getBoolean(KEY_ENABLED, false)
        set(value) = preferences.edit().putBoolean(KEY_ENABLED, value).apply()

    override var isDefaultApplied: Boolean
        get() = preferences.getBoolean(KEY_DEFAULT_APPLIED, false)
        set(value) = preferences.edit().putBoolean(KEY_DEFAULT_APPLIED, value).apply()

    companion object {
        const val PREFERENCES_NAME = "mpa_settings"
        private const val KEY_ENABLED = "onDeviceEnabled"
        private const val KEY_DEFAULT_APPLIED = "onDeviceDefaultApplied"
    }
}

class InMemoryOnDeviceAIPreferences(
    override var isEnabled: Boolean = false,
    override var isDefaultApplied: Boolean = false,
) : OnDeviceAIPreferences
