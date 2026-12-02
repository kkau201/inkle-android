package com.kaylakautai.inkle.model

import kotlinx.serialization.Serializable

/** Cover image links for a volume. See [Book]. */
@Serializable
data class ImageLinks(
    val thumbnail: String? = null
)
