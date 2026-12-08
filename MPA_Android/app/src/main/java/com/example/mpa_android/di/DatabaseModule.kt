package com.example.mpa_android.di

import android.content.Context
import android.content.SharedPreferences
import androidx.room.Room
import com.example.mpa_android.data.HomeAITextStore
import com.example.mpa_android.data.JournalPreferences
import com.example.mpa_android.data.JournalRepository
import com.example.mpa_android.data.JournalRepositoryImpl
import com.example.mpa_android.data.SharedJournalPreferences
import com.example.mpa_android.data.PrincipleStorage
import com.example.mpa_android.data.RoomHomeAITextStore
import com.example.mpa_android.data.SharedPrincipleStorage
import com.example.mpa_android.data.local.HomeAITextDao
import com.example.mpa_android.data.local.JournalDao
import com.example.mpa_android.data.local.MPADatabase
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MPADatabase =
        Room.databaseBuilder(context, MPADatabase::class.java, "mpa.db")
            .addMigrations(MPADatabase.MIGRATION_1_2)
            .build()

    @Provides
    fun provideJournalDao(database: MPADatabase): JournalDao = database.journalDao()

    @Provides
    fun provideHomeAITextDao(database: MPADatabase): HomeAITextDao = database.homeAITextDao()

    @Provides
    @Singleton
    fun provideSharedPreferences(@ApplicationContext context: Context): SharedPreferences =
        context.getSharedPreferences("mpa.preferences", Context.MODE_PRIVATE)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindJournalRepository(impl: JournalRepositoryImpl): JournalRepository

    @Binds
    @Singleton
    abstract fun bindJournalPreferences(impl: SharedJournalPreferences): JournalPreferences

    @Binds
    @Singleton
    abstract fun bindPrincipleStorage(impl: SharedPrincipleStorage): PrincipleStorage

    @Binds
    @Singleton
    abstract fun bindHomeAITextStore(impl: RoomHomeAITextStore): HomeAITextStore
}
