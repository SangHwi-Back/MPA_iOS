package com.example.mpa_android.ui.view

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavController
import com.example.mpa_android.*
import com.example.mpa_android.ui.view.home.HomeActions
import com.example.mpa_android.ui.view.home.HomeScreen
import com.example.mpa_android.ui.view.journal.JournalScreen
import com.example.mpa_android.ui.view.principle.PrincipleScreen
import com.example.mpa_android.ui.view.settings.SettingsScreen
import com.example.mpa_android.viewmodel.JournalViewModel
import com.example.mpa_android.viewmodel.PrincipleViewModel
import com.example.mpa_android.viewmodel.SettingsViewModel
import java.time.LocalDate

data class TabViewContentsModel(
    val destination: TabDestination,
    val selectTab: (TabDestination) -> Unit,
    val onDrawTopAppBar: (TopAppBarModel) -> Unit,
    val openEditor: (LocalDate?, String?) -> Unit,
)

@Composable
fun TabViewContents(
    navController: NavController,
    model: TabViewContentsModel,
    // Activity-scoped instances from MainActivity. hiltViewModel() here would scope a separate copy
    // to each tab's back stack entry, which misses changes made on other screens
    // (a key connected on the AI connection screen, an entry saved from the editor).
    settingsViewModel: SettingsViewModel,
    journalViewModel: JournalViewModel,
    principleViewModel: PrincipleViewModel,
) {
    val settingsState by settingsViewModel.uiState.collectAsState()
    val journals by journalViewModel.visibleJournals.collectAsState()
    val globalModel = LocalAppGlobalModel.current

    when (model.destination) {
        TabDestination.TODAY -> HomeScreen(
            aiConnection = settingsState.aiConnection,
            actions = HomeActions(
                onWrite = { date, prompt -> model.openEditor(date, prompt) },
                onOpenEntry = { navController.navigate("$JOURNAL_DETAIL_ROUTE/${it.id}") },
                onOpenPrinciples = { model.selectTab(TabDestination.PRINCIPAL) },
                onOpenJournal = { model.selectTab(TabDestination.JOURNAL) },
                onConnectKey = { navController.navigate(SETTINGS_AI_CONNECTION_ROUTE) },
            ),
            dynamicTopAppBar = { model.onDrawTopAppBar(it) },
            onFabExpandedChange = { globalModel.isHomeFabExpanded = it },
        )
        TabDestination.JOURNAL -> JournalScreen(
            viewModel = journalViewModel,
            onWrite = { date -> navController.navigate("$JOURNAL_EDITOR_ROUTE?$JOURNAL_EDITOR_DATE_ARG=$date") },
            onOpenEntry = { navController.navigate("$JOURNAL_DETAIL_ROUTE/${it.id}") },
            // The list menu opens the editor as a modal, like iOS (no detail is on the stack here).
            onEditEntry = { model.openEditor(it.day, null) },
            onOpenKeyword = { navController.navigate("$JOURNAL_COLLECTION_ROUTE/${Uri.encode(it)}") },
            onSearchActiveChange = { globalModel.isJournalSearchActive = it },
            scrollToTopSignal = globalModel.journalScrollToTopSignal,
        )
        TabDestination.PRINCIPAL -> PrincipleScreen(
            journals = journals,
            viewModel = principleViewModel,
            onOpenPrinciple = { navController.navigate("$PRINCIPLE_DETAIL_ROUTE/${Uri.encode(it)}") },
            dynamicTopAppBar = { model.onDrawTopAppBar(it) },
        )
        TabDestination.SETTINGS -> SettingsScreen(
            viewModel = settingsViewModel,
            journals = journals,
            onOpenAIConnection = { navController.navigate(SETTINGS_AI_CONNECTION_ROUTE) },
            onOpenPrivacyDescription = { navController.navigate(SETTINGS_PRIVACY_DESCRIPTION_ROUTE) },
            dynamicTopAppBar = { model.onDrawTopAppBar(it) },
        )
    }
}