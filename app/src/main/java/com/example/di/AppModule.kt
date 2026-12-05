package com.example.di

import android.content.Context
import androidx.room.Room
import com.example.core.crypto.AndroidKeystoreKeyProvider
import com.example.core.crypto.SecretKeyProvider
import com.example.data.local.ChatsDao
import com.example.data.local.MessagesDao
import com.example.data.local.ModelsDao
import com.example.data.local.OpenHarnexDatabase
import com.example.data.local.PingsDao
import com.example.data.local.ProvidersDao
import com.example.data.local.RoutersDao
import com.example.data.local.SecretsDao
import com.example.data.local.UsageDao
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
            redactHeader("Authorization")
            redactHeader("x-api-key")
            redactHeader("x-goog-api-key")
        }
        return OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): OpenHarnexDatabase {
        return Room.databaseBuilder(
            context,
            OpenHarnexDatabase::class.java,
            "openharnex.db"
        ).fallbackToDestructiveMigration(false).build()
    }

    @Provides fun provideProvidersDao(db: OpenHarnexDatabase): ProvidersDao = db.providersDao()
    @Provides fun provideModelsDao(db: OpenHarnexDatabase): ModelsDao = db.modelsDao()
    @Provides fun provideSecretsDao(db: OpenHarnexDatabase): SecretsDao = db.secretsDao()
    @Provides fun provideChatsDao(db: OpenHarnexDatabase): ChatsDao = db.chatsDao()
    @Provides fun provideMessagesDao(db: OpenHarnexDatabase): MessagesDao = db.messagesDao()
    @Provides fun providePingsDao(db: OpenHarnexDatabase): PingsDao = db.pingsDao()
    @Provides fun provideUsageDao(db: OpenHarnexDatabase): UsageDao = db.usageDao()
    @Provides fun provideRoutersDao(db: OpenHarnexDatabase): RoutersDao = db.routersDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class CryptoModule {
    @Binds
    @Singleton
    abstract fun bindSecretKeyProvider(impl: AndroidKeystoreKeyProvider): SecretKeyProvider
}
