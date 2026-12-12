package com.example.m3etvlauncher.data

import com.example.m3etvlauncher.core.Http
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder

data class Weather(val tempC: Double, val code: Int, val max: Double, val min: Double) {
    val emoji: String get() = when (code) {
        0 -> "☀️"; 1, 2 -> "🌤️"; 3 -> "☁️"; 45, 48 -> "🌫️"
        in 51..67, in 80..82 -> "🌧️"; in 71..77, 85, 86 -> "❄️"; in 95..99 -> "⛈️"; else -> "🌡️"
    }
    val label: String get() = when (code) {
        0 -> "快晴"; 1, 2 -> "晴れ"; 3 -> "くもり"; 45, 48 -> "霧"
        in 51..67, in 80..82 -> "雨"; in 71..77, 85, 86 -> "雪"; in 95..99 -> "雷雨"; else -> ""
    }
}

data class City(val name: String, val admin: String, val lat: Double, val lon: Double)

/** Open-Meteo: free, no API key. */
class WeatherRepository {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun current(lat: Double, lon: Double): Weather {
        val body = Http.get(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
        )
        val o = json.parseToJsonElement(body).jsonObject
        val cur = o["current"]!!.jsonObject
        val daily = o["daily"]!!.jsonObject
        return Weather(
            cur["temperature_2m"]!!.jsonPrimitive.double,
            cur["weather_code"]!!.jsonPrimitive.int,
            daily["temperature_2m_max"]!!.jsonArray[0].jsonPrimitive.double,
            daily["temperature_2m_min"]!!.jsonArray[0].jsonPrimitive.double,
        )
    }

    suspend fun searchCity(q: String): List<City> {
        val body = Http.get(
            "https://geocoding-api.open-meteo.com/v1/search?count=8&language=ja&name=" + URLEncoder.encode(q, "UTF-8")
        )
        val arr = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: return emptyList()
        return arr.map {
            val o = it.jsonObject
            City(
                o["name"]!!.jsonPrimitive.content,
                o["admin1"]?.jsonPrimitive?.content.orEmpty(),
                o["latitude"]!!.jsonPrimitive.double,
                o["longitude"]!!.jsonPrimitive.double,
            )
        }
    }
}
