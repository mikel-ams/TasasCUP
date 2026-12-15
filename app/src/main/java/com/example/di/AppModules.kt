package com.example.di

import android.content.Context
import androidx.room.Room
import com.example.data.local.db.TasasDao
import com.example.data.local.db.TasasDatabase
import com.example.data.local.prefs.AndroidKeyStoreTokenCipher
import com.example.data.local.prefs.TokenCipher
import com.example.data.repository.WidgetUpdater
import com.example.notifications.AndroidRateAlertNotifier
import com.example.notifications.RateAlertNotifier
import com.example.widget.GlanceWidgetUpdater
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppProvidersModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(@ApplicationContext context: Context): OkHttpClient {
        val cacheDir = File(context.cacheDir, "http_cache")
        val cache = Cache(cacheDir, 5L * 1024L * 1024L)
        return OkHttpClient.Builder()
            .cache(cache)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): TasasDatabase =
        Room.databaseBuilder(
            context,
            TasasDatabase::class.java,
            "tasascup_db"
        )
            .addMigrations(TasasDatabase.MIGRATION_1_2)
            .build()

    @Provides
    fun provideTasasDao(db: TasasDatabase): TasasDao = db.tasasDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AppBindingsModule {
    @Binds
    @Singleton
    abstract fun bindWidgetUpdater(impl: GlanceWidgetUpdater): WidgetUpdater

    @Binds
    @Singleton
    abstract fun bindTokenCipher(impl: AndroidKeyStoreTokenCipher): TokenCipher

    @Binds
    @Singleton
    abstract fun bindRateAlertNotifier(impl: AndroidRateAlertNotifier): RateAlertNotifier
}
