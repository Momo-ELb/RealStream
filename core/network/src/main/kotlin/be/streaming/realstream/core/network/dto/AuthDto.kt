package be.streaming.realstream.core.network.dto

import com.google.gson.annotations.SerializedName

data class DeviceCredentialsDto(
    @SerializedName("client_id") val clientId: String,
    @SerializedName("client_secret") val clientSecret: String
) {
    override fun toString(): String = "DeviceCredentialsDto(masqué)"
}

data class DeviceCodeDto(
    @SerializedName("device_code") val deviceCode: String,
    @SerializedName("user_code") val userCode: String,
    @SerializedName("verification_url") val verificationUrl: String,
    @SerializedName("expires_in") val expiresIn: Int,
    @SerializedName("interval") val interval: Int
)

data class TokenDto(
    @SerializedName("access_token") val accessToken: String,
    @SerializedName("expires_in") val expiresIn: Long,
    @SerializedName("refresh_token") val refreshToken: String?,
    @SerializedName("token_type") val tokenType: String
) {
    override fun toString(): String = "TokenDto(expiresIn=$expiresIn, tokenType=$tokenType, tokens masqués)"
}

data class UserDto(
    @SerializedName("id") val id: Long,
    @SerializedName("username") val username: String,
    @SerializedName("email") val email: String,
    @SerializedName("type") val type: String,
    @SerializedName("premium") val premium: Int,
    @SerializedName("expiration") val expiration: String,
    @SerializedName("avatar") val avatar: String?
)

data class UnrestrictedLinkDto(
    @SerializedName("id") val id: String,
    @SerializedName("filename") val filename: String,
    @SerializedName("mimeType") val mimeType: String,
    @SerializedName("filesize") val fileSize: Long,
    @SerializedName("link") val link: String,
    @SerializedName("host") val host: String,
    @SerializedName("download") val download: String
)

data class DownloadDto(
    @SerializedName("id") val id: String,
    @SerializedName("filename") val filename: String,
    @SerializedName("mimeType") val mimeType: String,
    @SerializedName("filesize") val fileSize: Long,
    @SerializedName("link") val link: String,
    @SerializedName("host") val host: String,
    @SerializedName("download") val download: String,
    @SerializedName("generated") val generated: String
)
