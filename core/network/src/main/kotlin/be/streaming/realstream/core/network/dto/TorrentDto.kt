package be.streaming.realstream.core.network.dto

import com.google.gson.annotations.SerializedName

data class TorrentDto(
    @SerializedName("id") val id: String,
    @SerializedName("hash") val hash: String,
    @SerializedName("filename") val filename: String,
    @SerializedName("bytes") val bytes: Long,
    @SerializedName("status") val status: String,
    @SerializedName("progress") val progress: Int,
    @SerializedName("seeders") val seeders: Int,
    @SerializedName("speed") val speed: Long,
    @SerializedName("added") val added: String,
    @SerializedName("links") val links: List<String>
)

data class TorrentInfoDto(
    @SerializedName("id") val id: String,
    @SerializedName("hash") val hash: String,
    @SerializedName("filename") val filename: String,
    @SerializedName("bytes") val bytes: Long,
    @SerializedName("status") val status: String,
    @SerializedName("progress") val progress: Int,
    @SerializedName("seeders") val seeders: Int,
    @SerializedName("speed") val speed: Long,
    @SerializedName("added") val added: String,
    @SerializedName("links") val links: List<String>,
    @SerializedName("files") val files: List<FileDto>
)

data class FileDto(
    @SerializedName("id") val id: Int,
    @SerializedName("path") val path: String,
    @SerializedName("bytes") val bytes: Long,
    @SerializedName("selected") val selected: Int
)
