package com.kaylakautai.inkle.network

import kotlinx.serialization.json.Json

/**
 * The one Json for Google Books responses, shared by the Retrofit converter (di/AppModule.kt) and
 * the parsing tests. Google adds fields over time, so unknown keys are skipped.
 */
internal val booksJson = Json { ignoreUnknownKeys = true }
