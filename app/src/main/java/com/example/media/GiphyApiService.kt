package com.example.media

import com.example.BuildConfig
import com.example.data.model.MediaType
import com.example.data.model.ProcessedMedia
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GiphySearchResponse(
    val data: List<GiphyGifObject> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GiphyGifObject(
    val id: String = "",
    val title: String = "",
    val images: GiphyImages? = null
)

@JsonClass(generateAdapter = true)
data class GiphyImages(
    val original: GiphyImageVariant? = null,
    @Json(name = "fixed_width") val fixedWidth: GiphyImageVariant? = null,
    @Json(name = "fixed_width_downsampled") val fixedWidthDownsampled: GiphyImageVariant? = null,
    val downsized: GiphyImageVariant? = null,
    @Json(name = "downsized_medium") val downsizedMedium: GiphyImageVariant? = null
)

@JsonClass(generateAdapter = true)
data class GiphyImageVariant(
    val url: String = "",
    val width: String = "0",
    val height: String = "0",
    val size: String = "0"
)

data class GiphyGifItem(
    val id: String,
    val title: String,
    val previewUrl: String,
    val originalUrl: String,
    val width: Int,
    val height: Int,
    val sizeLabel: String
) {
    fun toProcessedMedia(): ProcessedMedia = ProcessedMedia(
        mediaType = MediaType.GIF,
        payloadBase64 = "",
        width = width.coerceIn(1, 4096),
        height = height.coerceIn(1, 4096),
        durationMs = 0L,
        sizeLabel = sizeLabel.take(80),
        localMediaUri = null,
        fileName = title.trim().ifBlank { "صورة متحركة GIF" }.take(120),
        mimeType = "image/gif",
        remoteMediaUrl = originalUrl
    )
}

sealed interface GiphySearchResult {
    data class Success(val items: List<GiphyGifItem>) : GiphySearchResult
    data object MissingApiKey : GiphySearchResult
    data class Failure(val message: String) : GiphySearchResult
}

private interface GiphyRetrofitApi {
    @GET("v1/gifs/trending")
    suspend fun getTrendingGifs(
        @Query("api_key") apiKey: String,
        @Query("limit") limit: Int = 28,
        @Query("rating") rating: String = "g"
    ): GiphySearchResponse

    @GET("v1/gifs/search")
    suspend fun searchGifs(
        @Query("api_key") apiKey: String,
        @Query("q") query: String,
        @Query("limit") limit: Int = 28,
        @Query("rating") rating: String = "g",
        @Query("lang") lang: String = "ar"
    ): GiphySearchResponse
}

object GiphyApiClient {
    private const val BASE_URL = "https://api.giphy.com/"
    private const val PLACEHOLDER_KEY = "MY_GIPHY_API_KEY"

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            // Prefer IPv4 addresses to avoid slow IPv6 fallback stalls on some mobile/emulator networks
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    val all = Dns.SYSTEM.lookup(hostname)
                    val ipv4 = all.filterIsInstance<Inet4Address>()
                    return ipv4.ifEmpty { all }
                }
            })
            .build()
    }

    private val api: GiphyRetrofitApi by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GiphyRetrofitApi::class.java)
    }

    fun isApiKeyConfigured(): Boolean {
        val key = BuildConfig.GIPHY_API_KEY.trim()
        return key.isNotEmpty() && !key.equals(PLACEHOLDER_KEY, ignoreCase = true)
    }

    suspend fun fetchTrending(limit: Int = 28): GiphySearchResult = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GIPHY_API_KEY.trim()
        if (apiKey.isEmpty() || apiKey.equals(PLACEHOLDER_KEY, ignoreCase = true)) {
            return@withContext GiphySearchResult.MissingApiKey
        }
        executeCall {
            api.getTrendingGifs(apiKey = apiKey, limit = limit)
        }
    }

    suspend fun search(query: String, limit: Int = 28): GiphySearchResult = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return@withContext fetchTrending(limit)
        }
        val apiKey = BuildConfig.GIPHY_API_KEY.trim()
        if (apiKey.isEmpty() || apiKey.equals(PLACEHOLDER_KEY, ignoreCase = true)) {
            return@withContext GiphySearchResult.MissingApiKey
        }
        executeCall {
            api.searchGifs(apiKey = apiKey, query = trimmed, limit = limit)
        }
    }

    private suspend fun executeCall(block: suspend () -> GiphySearchResponse): GiphySearchResult {
        return try {
            val response = block()
            val mapped = response.data.mapNotNull { it.toDomainOrNull() }
            GiphySearchResult.Success(mapped)
        } catch (e: HttpException) {
            when (e.code()) {
                401, 403 -> GiphySearchResult.Failure(
                    "مفتاح Giphy API غير صالح أو منتهي الصلاحية (${e.code()}). تحقق من قيمة GIPHY_API_KEY في لوحة الأسرار."
                )
                429 -> GiphySearchResult.Failure(
                    "تم تجاوز حد طلبات Giphy مؤقتاً. يرجى المحاولة بعد قليل."
                )
                else -> GiphySearchResult.Failure(
                    "تعذر تحميل الصور المتحركة من Giphy (${e.code()})."
                )
            }
        } catch (e: IOException) {
            GiphySearchResult.Failure(
                "تعذر الاتصال بخدمة Giphy. تحقق من اتصال الإنترنت وأعد المحاولة."
            )
        } catch (e: Exception) {
            GiphySearchResult.Failure(
                e.localizedMessage ?: "حدث خطأ غير متوقع أثناء البحث عن GIF."
            )
        }
    }

    private fun GiphyGifObject.toDomainOrNull(): GiphyGifItem? {
        val imgs = images ?: return null
        val previewCandidate = imgs.fixedWidthDownsampled
            ?: imgs.fixedWidth
            ?: imgs.downsized
            ?: imgs.original
            ?: return null
        val sendCandidate = imgs.downsizedMedium
            ?: imgs.downsized
            ?: imgs.fixedWidth
            ?: imgs.original
            ?: previewCandidate

        val previewHttps = ensureHttps(previewCandidate.url)
        val originalHttps = ensureHttps(sendCandidate.url).ifBlank { previewHttps }
        if (id.isBlank() || originalHttps.isBlank()) return null

        val width = (sendCandidate.width.toIntOrNull()
            ?: previewCandidate.width.toIntOrNull()
            ?: 360).coerceIn(80, 4096)
        val height = (sendCandidate.height.toIntOrNull()
            ?: previewCandidate.height.toIntOrNull()
            ?: 240).coerceIn(80, 4096)
        val bytes = sendCandidate.size.toLongOrNull() ?: 0L
        val sizeText = buildString {
            append("GIF • ${width}×${height}")
            if (bytes > 0L) {
                val kb = (bytes / 1024L).coerceAtLeast(1L)
                if (kb >= 1024L) {
                    append(" • ${"%.1f".format(kb / 1024f)} MB")
                } else {
                    append(" • $kb KB")
                }
            }
        }

        return GiphyGifItem(
            id = id,
            title = title.trim().ifBlank { "Giphy GIF" },
            previewUrl = previewHttps.ifBlank { originalHttps },
            originalUrl = originalHttps,
            width = width,
            height = height,
            sizeLabel = sizeText
        )
    }

    private fun ensureHttps(url: String): String {
        val trimmed = url.trim()
        return when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.removePrefix("http://")
            else -> ""
        }
    }
}
