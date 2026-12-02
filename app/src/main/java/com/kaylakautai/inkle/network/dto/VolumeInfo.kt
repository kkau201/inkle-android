package com.kaylakautai.inkle.network.dto

import kotlinx.serialization.Serializable

/** A volume's details from Google Books. See [Book]. */
@Serializable
data class VolumeInfo(
    val title: String? = null,
    val authors: List<String>? = null,
    val description: String? = null,
    val imageLinks: ImageLinks? = null,
    val publishedDate: String? = null,
    val pageCount: Int? = null,
    val categories: List<String>? = null
)
