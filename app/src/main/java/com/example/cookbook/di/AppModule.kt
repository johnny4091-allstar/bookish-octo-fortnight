package com.example.cookbook.di

import android.content.Context
import androidx.room.Room
import com.example.cookbook.data.local.CookbookDatabase
import com.example.cookbook.data.prefs.KeystoreSecretCipher
import com.example.cookbook.data.prefs.SecretCipher
import com.example.cookbook.data.prefs.SettingsRepositoryImpl
import com.example.cookbook.data.remote.AndroidNetworkMonitor
import com.example.cookbook.data.remote.AnthropicApi
import com.example.cookbook.data.remote.KtorAnthropicApi
import com.example.cookbook.data.remote.NetworkMonitor
import com.example.cookbook.data.repository.AiRepositoryImpl
import com.example.cookbook.data.repository.MealPlanRepositoryImpl
import com.example.cookbook.data.repository.RecipeRepositoryImpl
import com.example.cookbook.data.repository.ShoppingRepositoryImpl
import com.example.cookbook.domain.repository.AiRepository
import com.example.cookbook.domain.repository.MealPlanRepository
import com.example.cookbook.domain.repository.RecipeRepository
import com.example.cookbook.domain.repository.SettingsRepository
import com.example.cookbook.domain.repository.ShoppingRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): CookbookDatabase =
        Room.databaseBuilder(context, CookbookDatabase::class.java, "cookbook.db").build()

    @Provides
    @Singleton
    fun provideHttpClient(): HttpClient = HttpClient(OkHttp) {
        expectSuccess = false
        install(ContentNegotiation) { json(KtorAnthropicApi.json) }
        install(HttpTimeout) {
            connectTimeoutMillis = 15_000
            // Structured generation of several recipes can take a while.
            requestTimeoutMillis = 180_000
            socketTimeoutMillis = 180_000
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds abstract fun recipeRepository(impl: RecipeRepositoryImpl): RecipeRepository
    @Binds abstract fun shoppingRepository(impl: ShoppingRepositoryImpl): ShoppingRepository
    @Binds abstract fun mealPlanRepository(impl: MealPlanRepositoryImpl): MealPlanRepository
    @Binds abstract fun settingsRepository(impl: SettingsRepositoryImpl): SettingsRepository
    @Binds abstract fun aiRepository(impl: AiRepositoryImpl): AiRepository
    @Binds abstract fun anthropicApi(impl: KtorAnthropicApi): AnthropicApi
    @Binds abstract fun networkMonitor(impl: AndroidNetworkMonitor): NetworkMonitor
    @Binds abstract fun secretCipher(impl: KeystoreSecretCipher): SecretCipher
}
