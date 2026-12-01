package com.kaylakautai.inkle.network

import android.util.Log
import okhttp3.Interceptor
import okhttp3.logging.HttpLoggingInterceptor

private const val TAG = "InkleHttp"

/** Logcat drops anything over about 4,000 characters, and book responses are longer. */
private const val MAX_LOG_LENGTH = 3_500

private val ApiKeyParameter = Regex("([?&]key=)[^&\\s]+")

/** Hides the Books API key, which [BooksApiKeyInterceptor] adds to every request URL. */
internal fun String.redactApiKey(): String = replace(ApiKeyParameter, "$1***")

/**
 * Logs each request and response (URL, headers and body) to Logcat under the tag [TAG]. For debug
 * builds only. Add it after the interceptors that change the request, so it logs what is
 * actually sent, and before any that throw on error codes, so failed responses are logged too.
 */
internal fun httpLoggingInterceptor(): Interceptor =
    HttpLoggingInterceptor { message ->
        message.redactApiKey().chunked(MAX_LOG_LENGTH).forEach { Log.d(TAG, it) }
    }.apply { level = HttpLoggingInterceptor.Level.BODY }
