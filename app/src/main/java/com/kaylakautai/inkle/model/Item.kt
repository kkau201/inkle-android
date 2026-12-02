package com.kaylakautai.inkle.model

import kotlinx.serialization.Serializable

/** One Google Books volume (a search result, or `volumes/{id}`). See [Book]. */
@Serializable
data class Item(
    val id: String? = null,
    val volumeInfo: VolumeInfo? = null
)
