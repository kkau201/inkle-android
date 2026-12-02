package com.kaylakautai.inkle.network.dto

import kotlinx.serialization.Serializable

/**
 * Google Books API response for a search (`volumes?q=`).
 *
 * The API models here declare only the fields the app reads; the shared Json
 * (`network/BooksJson.kt`) skips everything else in the response. Every property is nullable with
 * a `null` default because the API leaves many of them out for some books, and kotlinx.serialization
 * throws on a missing property that has no default.
 */
@Serializable
data class Book(
    /** Missing when nothing matches. */
    val items: List<Item>? = null
)
