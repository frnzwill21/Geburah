package com.example.geburah.data.api

import kotlinx.serialization.Serializable

@Serializable
data class CobaltRequest(
    val url: String,
    val videoQuality: String? = "1080",
    val audioFormat: String? = "mp3",
    val downloadMode: String? = "auto",
    val filenameStyle: String? = "basic",
    val disableMetadata: Boolean? = false,
    val alwaysProxy: Boolean? = false
)

@Serializable
data class CobaltResponse(
    val status: String,
    val url: String? = null,
    val text: String? = null,
    val pickerType: String? = null,
    val picker: List<CobaltPickerItem>? = null,
    val audio: String? = null
)

@Serializable
data class CobaltPickerItem(
    val type: String? = null, // "video", "photo"
    val url: String,
    val thumb: String? = null
)
