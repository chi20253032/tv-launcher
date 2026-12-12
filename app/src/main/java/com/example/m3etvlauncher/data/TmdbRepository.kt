package com.example.m3etvlauncher.data

import com.example.m3etvlauncher.core.Http
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLEncoder

@Serializable
data class TmdbItem(
    val id: Int,
    @SerialName("media_type") val mediaType: String? = null,
    val title: String? = null,
    val name: String? = null,
    val overview: String = "",
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("vote_average") val vote: Double = 0.0,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    val runtime: Int? = null,
    val genres: List<Genre> = emptyList(),
) {
    val displayTitle get() = title ?: name ?: ""
    val year get() = (releaseDate ?: firstAirDate)?.take(4).orEmpty()
    val poster get() = posterPath?.let { "https://image.tmdb.org/t/p/w342$it" }
    val backdrop get() = backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" }
}

@Serializable data class Genre(val name: String)
@Serializable data class Page(val results: List<TmdbItem> = emptyList())
@Serializable data class Provider(@SerialName("provider_name") val name: String, @SerialName("logo_path") val logo: String? = null)
@Serializable data class CountryProviders(val flatrate: List<Provider> = emptyList(), val rent: List<Provider> = emptyList(), val buy: List<Provider> = emptyList())
@Serializable data class ProvidersResp(val results: Map<String, CountryProviders> = emptyMap())

class TmdbRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private val base = "https://api.themoviedb.org/3"

    /** Accepts either a v3 API key or a v4 read access token. */
    private suspend fun call(key: String, path: String, query: String = ""): String {
        require(key.isNotBlank()) { "TMDB の API キーが未設定です" }
        val bearer = key.length > 40
        val url = "$base$path?language=ja-JP$query" + if (bearer) "" else "&api_key=$key"
        return Http.get(url, if (bearer) mapOf("Authorization" to "Bearer $key") else emptyMap())
    }

    suspend fun trending(key: String): List<TmdbItem> =
        json.decodeFromString<Page>(call(key, "/trending/all/week")).results.filter { it.mediaType != "person" }

    suspend fun search(key: String, q: String): List<TmdbItem> =
        json.decodeFromString<Page>(call(key, "/search/multi", "&query=" + URLEncoder.encode(q, "UTF-8")))
            .results.filter { it.mediaType == "movie" || it.mediaType == "tv" }

    suspend fun details(key: String, type: String, id: Int): TmdbItem =
        json.decodeFromString<TmdbItem>(call(key, "/$type/$id")).copy(mediaType = type)

    suspend fun providers(key: String, type: String, id: Int): CountryProviders =
        json.decodeFromString<ProvidersResp>(call(key, "/$type/$id/watch/providers")).results["JP"] ?: CountryProviders()

    companion object {
        /** Streaming service name → TV app package, for "watch on" buttons. */
        val PROVIDER_PACKAGES = mapOf(
            "Netflix" to "com.netflix.ninja",
            "Amazon Prime Video" to "com.amazon.amazonvideo.livingroom",
            "Disney Plus" to "com.disney.disneyplus",
            "U-NEXT" to "jp.unext.mediaplayer",
            "Hulu" to "jp.happyon.android",
            "ABEMA" to "tv.abema",
            "YouTube" to "com.google.android.youtube.tv",
            "Apple TV Plus" to "com.apple.atve.androidtv.appletv",
            "dTV" to "jp.co.nttdocomo.dtv",
            "Lemino" to "jp.co.nttdocomo.lemino",
        )
    }
}
