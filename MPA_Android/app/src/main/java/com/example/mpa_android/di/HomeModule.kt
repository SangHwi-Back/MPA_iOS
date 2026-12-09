// [NO AC] Spec: specs/home/SCREEN_SPEC.md

package com.example.mpa_android.di

import com.example.mpa_android.data.ai.AIJournalLookup
import com.example.mpa_android.data.ai.AIKeyRejections
import com.example.mpa_android.data.ai.AIConnectionRepository
import com.example.mpa_android.data.ai.GeminiNanoHomeAIGenerator
import com.example.mpa_android.data.ai.RoutedHomeAIGenerator
import com.example.mpa_android.data.ai.AIRouteProvider
import com.example.mpa_android.model.HomeAIGenerator
import com.example.mpa_android.usecase.JournalUseCase
import com.google.mlkit.genai.prompt.GenerativeModel
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object HomeModule {

    /** API key mode goes to the provider; the device side is Gemini Nano. */
    @Provides
    fun provideAIRouteProvider(repository: AIConnectionRepository): AIRouteProvider = repository

    @Provides
    fun provideAIJournalLookup(journals: JournalUseCase): AIJournalLookup = AIJournalLookup { ids -> journals.sources(ids) }

    @Provides
    fun provideHomeAIGenerator(
        route: AIRouteProvider,
        rejections: AIKeyRejections,
        lookup: AIJournalLookup,
        model: GenerativeModel,
    ): HomeAIGenerator =
        RoutedHomeAIGenerator(route, rejections, lookup, GeminiNanoHomeAIGenerator(lookup, model))
}
