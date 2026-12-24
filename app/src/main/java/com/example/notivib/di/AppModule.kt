package com.example.notivib.di

import android.content.Context
import com.example.notivib.data.local.RulesDataStore
import com.example.notivib.data.repository.RuleRepositoryImpl
import com.example.notivib.domain.repository.NotificationLogRepository
import com.example.notivib.domain.repository.RuleRepository
import com.example.notivib.domain.util.NowProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.LocalDateTime
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideRulesDataStore(@ApplicationContext context: Context): RulesDataStore {
        return RulesDataStore(context)
    }

    @Provides
    @Singleton
    fun provideRuleRepository(
        dataStore: RulesDataStore,
        logRepository: NotificationLogRepository
    ): RuleRepository {
        return RuleRepositoryImpl(dataStore, logRepository)
    }

    @Provides
    fun provideNowProvider(): NowProvider = NowProvider { LocalDateTime.now() }
}
