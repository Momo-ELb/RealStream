package be.streaming.realstream.core.data.repository

import be.streaming.realstream.core.domain.model.ApiException
import retrofit2.Response

/** Corps de la réponse, ou une [ApiException] que l'app sait expliquer à l'utilisateur. */
internal fun <T> Response<T>.bodyOrThrow(): T = body() ?: throw ApiException(code(), errorBody()?.string())
