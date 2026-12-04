// [NO AC] Spec: specs/principle/SCREEN_SPEC.md

package com.example.mpa_android.viewmodel

import androidx.lifecycle.ViewModel
import com.example.mpa_android.data.InMemoryPrincipleStorage
import com.example.mpa_android.data.PrincipleStore
import com.example.mpa_android.model.PrinciplePreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/** 원칙 목록과 상세가 함께 쓰는 고정 / 숨김 / 이름 바꾸기. The store is a singleton, so 오늘 sees the same. */
@HiltViewModel
class PrincipleViewModel @Inject constructor(
    private val store: PrincipleStore,
) : ViewModel() {

    val preferences: StateFlow<PrinciplePreferences> = store.preferences
    val pendingHide: StateFlow<String?> = store.pendingHide

    /** False when a third pin was asked for; the screen shows the limit notice. */
    fun togglePin(name: String): Boolean = store.togglePin(name)
    fun hide(name: String) = store.hide(name)
    fun undoHide() = store.undoHide()
    fun clearPendingHide() = store.clearPendingHide()
    fun unhide(name: String) = store.unhide(name)
    fun rename(name: String, newName: String) = store.rename(name, newName)

    companion object {
        /** For previews. */
        fun preview(preferences: PrinciplePreferences = PrinciplePreferences()) =
            PrincipleViewModel(PrincipleStore(InMemoryPrincipleStorage(PrincipleStore.encode(preferences))))
    }
}
