package be.streaming.realstream.core.network.dto

import com.google.gson.annotations.SerializedName

/** `update.json`, écrit pour chaque release par `.github/scripts/update_info.py`. */
data class UpdateDto(
    @SerializedName("versionCode") val versionCode: Long?,
    @SerializedName("versionName") val versionName: String?,
    @SerializedName("size") val size: Long?,
    @SerializedName("sha256") val sha256: String?,
    @SerializedName("news") val news: Map<String, String>?
)
