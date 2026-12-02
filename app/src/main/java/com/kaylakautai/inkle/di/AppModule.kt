package com.kaylakautai.inkle.di

import android.content.Context
import com.kaylakautai.inkle.BuildConfig
import com.kaylakautai.inkle.ReadingActivityLifecycleCallbacks
import com.kaylakautai.inkle.auth.AuthRepository
import com.kaylakautai.inkle.common.ActivityProvider
import com.kaylakautai.inkle.network.BookApi
import com.kaylakautai.inkle.network.BooksApiKeyInterceptor
import com.kaylakautai.inkle.network.CacheForOfflineInterceptor
import com.kaylakautai.inkle.network.booksJson
import com.kaylakautai.inkle.repo.BookRepository
import com.kaylakautai.inkle.config.Constants
import com.kaylakautai.inkle.network.AndroidConnectivityObserver
import com.kaylakautai.inkle.network.ConnectivityObserver
import com.kaylakautai.inkle.network.NetworkInterceptor
import com.kaylakautai.inkle.network.httpLoggingInterceptor
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.ui.login.DevLogin
import com.kaylakautai.inkle.repo.FireRepository.Companion.BOOKS_COLLECTION
import com.kaylakautai.inkle.repo.FireRepository.Companion.SESSIONS_COLLECTION
import com.kaylakautai.inkle.repo.FireRepository.Companion.USERS_COLLECTION
import com.kaylakautai.inkle.utils.hasInternet
import com.google.firebase.firestore.FirebaseFirestore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.Cache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create
import java.io.File
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    private const val BOOKS_CACHE_BYTES = 10L * 1024 * 1024

    @Provides
    fun provideActivityProvider(
        callbacks: ReadingActivityLifecycleCallbacks
    ): ActivityProvider = callbacks

    @Singleton
    @Provides
    fun provideBookApi(
        @ApplicationContext context: Context,
        booksApiKeyInterceptor: BooksApiKeyInterceptor,
        networkInterceptor: NetworkInterceptor
    ): BookApi {
        val client = OkHttpClient.Builder()
            // Keeps Google Books responses so books seen before still show in full offline.
            .cache(Cache(File(context.cacheDir, "google_books"), BOOKS_CACHE_BYTES))
            .addInterceptor(booksApiKeyInterceptor)
            .addInterceptor(networkInterceptor)
            .apply { if (BuildConfig.DEBUG) addInterceptor(httpLoggingInterceptor()) }
            .addNetworkInterceptor(CacheForOfflineInterceptor())
            .build()

        return Retrofit.Builder()
            .baseUrl(Constants.BASE_URL)
            .addConverterFactory(booksJson.asConverterFactory("application/json".toMediaType()))
            .client(client)
            .build()
            .create()
    }

    @Singleton
    @Provides
    fun provideConnectivityObserver(
        @ApplicationContext context: Context
    ): ConnectivityObserver = AndroidConnectivityObserver(context)

    @Singleton
    @Provides
    fun providesBookRepo(bookApi: BookApi): BookRepository {
        return BookRepository(bookApi)
    }

    @Provides
    fun provideClock(): Clock = Clock.systemDefaultZone()

    /** Empty outside debug builds (their build config values are empty too). */
    @Provides
    fun provideDevLogin(): DevLogin =
        if (BuildConfig.DEBUG) {
            DevLogin(BuildConfig.DEV_LOGIN_EMAIL, BuildConfig.DEV_LOGIN_PASSWORD)
        } else {
            DevLogin()
        }

    @Singleton
    @Provides
    fun provideFirestore(): FirebaseFirestore = FirebaseFirestore.getInstance()

    @Singleton
    @Provides
    fun providesFireBookRepo(
        firestore: FirebaseFirestore,
        authRepository: AuthRepository,
        @ApplicationContext context: Context
    ): FireRepository {
        return FireRepository(
            queryBook = firestore.collection(BOOKS_COLLECTION),
            queryUser = firestore.collection(USERS_COLLECTION),
            querySession = firestore.collection(SESSIONS_COLLECTION),
            currentUserId = { authRepository.currentUserId },
            hasConnection = { context.hasInternet() }
        )
    }
}