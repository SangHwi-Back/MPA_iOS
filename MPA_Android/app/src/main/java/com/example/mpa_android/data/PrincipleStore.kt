// [NO AC] Spec: specs/principle/SCREEN_SPEC.md
package com.example.mpa_android.data

import android.content.SharedPreferences
import androidx.core.content.edit
import com.example.mpa_android.model.Principle
import com.example.mpa_android.model.PrinciplePreferences
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

/** Where [PrincipleStore] keeps its JSON. */
interface PrincipleStorage {
    fun load(): String?
    fun save(json: String)
}

class InMemoryPrincipleStorage(private var json: String? = null) : PrincipleStorage {
    override fun load(): String? = json
    override fun save(json: String) { this.json = json }
}

class SharedPrincipleStorage @Inject constructor(
    private val preferences: SharedPreferences,
) : PrincipleStorage {
    override fun load(): String? = preferences.getString(KEY, null)
    override fun save(json: String) = preferences.edit { putString(KEY, json) }

    private companion object {
        const val KEY = "principle.preferences"
    }
}

/**
 * Keeps the user's pins, hidden principles and renames (spec 5), shared by 오늘 and 원칙,
 * and the hide that the undo Snackbar can still take back.
 */
@Singleton
class PrincipleStore @Inject constructor(private val storage: PrincipleStorage) {

    private val _preferences = MutableStateFlow(decode(storage.load()))
    val preferences: StateFlow<PrinciplePreferences> = _preferences.asStateFlow()

    /** Keyword name of the principle just hidden, until its Snackbar is gone. */
    private val _pendingHide = MutableStateFlow<String?>(null)
    val pendingHide: StateFlow<String?> = _pendingHide.asStateFlow()

    fun isPinned(name: String): Boolean = name in _preferences.value.pinned

    /** Pins or unpins. Returns false, changing nothing, when a third pin is asked for (spec 2 "고정"). */
    fun togglePin(name: String): Boolean {
        val current = _preferences.value
        if (name in current.pinned) {
            change { it.copy(pinned = it.pinned - name) }
            return true
        }
        if (current.pinned.size >= Principle.MAX_PINNED) return false
        change { it.copy(pinned = it.pinned + name) }
        return true
    }

    /** Hides at once and asks for the undo Snackbar (3.2, 4.1). A hidden principle loses its pin. */
    fun hide(name: String) {
        change {
            it.copy(
                pinned = it.pinned - name,
                hidden = if (name in it.hidden) it.hidden else it.hidden + name,
            )
        }
        _pendingHide.value = name
    }

    fun undoHide() {
        val name = _pendingHide.value ?: return
        _pendingHide.value = null
        unhide(name)
    }

    /** The Snackbar went away without 실행 취소. */
    fun clearPendingHide() {
        _pendingHide.value = null
    }

    /** "다시 보이기" in the hidden list. */
    fun unhide(name: String) {
        change { it.copy(hidden = it.hidden - name) }
    }

    /** A blank name or the keyword itself clears the rename. */
    fun rename(name: String, newName: String) {
        val trimmed = newName.trim()
        change {
            it.copy(renamed = if (trimmed.isEmpty() || trimmed == name) it.renamed - name else it.renamed + (name to trimmed))
        }
    }

    private fun change(transform: (PrinciplePreferences) -> PrinciplePreferences) {
        _preferences.update(transform)
        storage.save(encode(_preferences.value))
    }

    internal companion object {
        fun encode(preferences: PrinciplePreferences): String = JSONObject()
            .put("pinned", JSONArray(preferences.pinned))
            .put("hidden", JSONArray(preferences.hidden))
            .put("renamed", JSONObject(preferences.renamed))
            .toString()

        fun decode(json: String?): PrinciplePreferences {
            if (json == null) return PrinciplePreferences()
            return runCatching {
                val root = JSONObject(json)
                val renamed = root.optJSONObject("renamed")
                PrinciplePreferences(
                    pinned = root.optJSONArray("pinned").strings(),
                    hidden = root.optJSONArray("hidden").strings(),
                    renamed = renamed?.keys()?.asSequence()?.associateWith { renamed.getString(it) }.orEmpty(),
                )
            }.getOrDefault(PrinciplePreferences())
        }

        private fun JSONArray?.strings(): List<String> =
            if (this == null) emptyList() else List(length()) { getString(it) }
    }
}
