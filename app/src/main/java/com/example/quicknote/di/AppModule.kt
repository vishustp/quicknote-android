package com.example.quicknote.di

import android.content.Context
import androidx.room.Room
import com.example.quicknote.ai.ProxyTaskExtractor
import com.example.quicknote.ai.TaskExtractor
import com.example.quicknote.data.local.AppDatabase
import com.example.quicknote.data.local.NoteDao
import com.example.quicknote.data.local.TodoDao
import com.example.quicknote.data.preferences.AiPreferences
import com.example.quicknote.data.preferences.DictationPreferences
import com.example.quicknote.data.preferences.SharedPreferencesAiPreferences
import com.example.quicknote.data.preferences.SharedPreferencesDictationPreferences
import com.example.quicknote.data.repository.NoteRepository
import com.example.quicknote.data.repository.RoomNoteRepository
import com.example.quicknote.update.AppUpdateChecker
import com.example.quicknote.update.GitHubAppUpdateChecker
import com.example.quicknote.voice.AndroidVoiceTranscriber
import com.example.quicknote.voice.VoiceTranscriber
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
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "quicknote.db"
        )
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .build()

    @Provides
    fun provideNoteDao(database: AppDatabase): NoteDao = database.noteDao()

    @Provides
    fun provideTodoDao(database: AppDatabase): TodoDao = database.todoDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindNoteRepository(impl: RoomNoteRepository): NoteRepository

    @Binds
    @Singleton
    abstract fun bindVoiceTranscriber(impl: AndroidVoiceTranscriber): VoiceTranscriber

    @Binds
    @Singleton
    abstract fun bindDictationPreferences(
        impl: SharedPreferencesDictationPreferences
    ): DictationPreferences

    @Binds
    @Singleton
    abstract fun bindAiPreferences(
        impl: SharedPreferencesAiPreferences
    ): AiPreferences

    @Binds
    @Singleton
    abstract fun bindTaskExtractor(
        impl: ProxyTaskExtractor
    ): TaskExtractor

    @Binds
    @Singleton
    abstract fun bindAppUpdateChecker(
        impl: GitHubAppUpdateChecker
    ): AppUpdateChecker
}
