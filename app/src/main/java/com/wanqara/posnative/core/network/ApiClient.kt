package com.wanqara.posnative.core.network

import com.wanqara.posnative.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Single HTTP client for the app.
 *
 * Web: `src/api/axios.ts` (axios instance + `apiV2` adapter):
 * - base URL `https://<host>/api/v1`, `apiV2` swaps the version to v2
 * - request interceptor adds `Authorization: Bearer <token>` and `X-tenant`
 * - response interceptor: 401 -> logout + "Sesión expirada...", 402 -> subscription error
 *
 * Credentials are held in memory (set once at login / app start), so no
 * storage read happens per request.
 */
class ApiClient(
    @Volatile var apiHost: String = BuildConfig.DEFAULT_API_HOST,
) {
    @Volatile var token: String? = null
    @Volatile var tenant: String? = null

    sealed interface SessionEvent {
        data object Expired : SessionEvent
        data object SubscriptionError : SessionEvent
    }

    private val _events = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<SessionEvent> = _events

    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        isLenient = true
    }

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val builder = chain.request().newBuilder().header("Accept", "application/json")
            token?.takeIf { it.isNotBlank() }?.let { builder.header("Authorization", "Bearer $it") }
            tenant?.takeIf { it.isNotBlank() }?.let { builder.header("X-tenant", it) }
            chain.proceed(builder.build())
        }
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
            }
        }
        .build()

    fun baseUrl(version: String = "v1"): HttpUrl = "https://$apiHost/api/$version/".toHttpUrl()

    /** Builds a URL with axios-style bracket params, see [QueryParams]. */
    fun url(path: String, params: QueryParams? = null, version: String = "v1"): HttpUrl {
        val builder = baseUrl(version).newBuilder().addEncodedPathSegments(path.trimStart('/'))
        params?.entries?.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        return builder.build()
    }

    suspend fun get(path: String, params: QueryParams? = null, version: String = "v1"): JsonObject =
        execute(Request.Builder().url(url(path, params, version)).get().build())

    suspend fun post(path: String, body: JsonElement, version: String = "v1"): JsonObject =
        execute(
            Request.Builder()
                .url(url(path, null, version))
                .post(json.encodeToString(JsonElement.serializer(), body).toRequestBody(jsonMedia))
                .build(),
        )

    suspend fun patch(path: String, body: JsonElement, version: String = "v1"): JsonObject =
        execute(
            Request.Builder()
                .url(url(path, null, version))
                .patch(json.encodeToString(JsonElement.serializer(), body).toRequestBody(jsonMedia))
                .build(),
        )

    suspend fun delete(path: String, version: String = "v1"): JsonObject =
        execute(Request.Builder().url(url(path, null, version)).delete().build())

    @OptIn(ExperimentalSerializationApi::class)
    private fun decode(stream: java.io.InputStream): JsonObject =
        json.decodeFromStream(JsonElement.serializer(), stream).jsonObject

    private suspend fun execute(request: Request): JsonObject = withContext(Dispatchers.IO) {
        val response = try {
            http.newCall(request).execute()
        } catch (e: IOException) {
            throw ApiException.Network(e)
        }
        response.use { res ->
            // Decode straight from the socket stream: no full-response String copy,
            // which matters for 100-product pages on 4 GB devices.
            val parsed: JsonObject? = res.body?.byteStream()?.let { stream ->
                runCatching { decode(stream) }.getOrNull()
            }
            if (!res.isSuccessful) {
                when (res.code) {
                    401 -> if (!token.isNullOrBlank()) _events.tryEmit(SessionEvent.Expired)
                    402 -> _events.tryEmit(SessionEvent.SubscriptionError)
                }
                throw ApiException.Http(res.code, parsed)
            }
            parsed ?: JsonObject(emptyMap())
        }
    }
}
