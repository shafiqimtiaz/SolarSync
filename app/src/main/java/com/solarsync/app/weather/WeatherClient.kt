package com.solarsync.app.weather

import com.solarsync.app.ble.WeatherDay
import com.solarsync.app.ble.WeatherForecast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

/** Maps WMO weather codes (Open-Meteo) to the watch's weather types (RE.md). */
object WmoMapping {
    private const val SUNNY = 0x01
    private const val PARTLY_CLOUDY = 0x02
    private const val SUNNY_RAINY = 0x03
    private const val STORMY = 0x04
    private const val RAINY = 0x05
    private const val LIGHT_RAIN = 0x06
    private const val HEAVY_RAIN = 0x07
    private const val SNOWY = 0x08
    private const val FOGGY = 0x0A
    private const val NIGHT_CLEAR = 0x0C
    private const val NIGHT_CLOUDY = 0x0D
    private const val NIGHT_RAINY = 0x0E

    fun toWatchType(wmoCode: Int, isDay: Boolean = true): Int {
        val day = when (wmoCode) {
            0, 1 -> SUNNY
            2, 3 -> PARTLY_CLOUDY
            45, 48 -> FOGGY
            51, 53, 55, 56, 57, 61 -> LIGHT_RAIN
            63, 66, 81 -> RAINY
            65, 67, 82 -> HEAVY_RAIN
            80 -> SUNNY_RAINY
            71, 73, 75, 77, 85, 86 -> SNOWY
            95, 96, 99 -> STORMY
            else -> return 0
        }
        if (isDay) return day
        return when (day) {
            SUNNY -> NIGHT_CLEAR
            PARTLY_CLOUDY -> NIGHT_CLOUDY
            SUNNY_RAINY, RAINY, LIGHT_RAIN, HEAVY_RAIN -> NIGHT_RAINY
            else -> day
        }
    }
}

/** Open-Meteo lookup via HttpURLConnection + org.json. */
object WeatherClient {
    private const val TIMEOUT_MS = 10_000

    /** Null on any failure (offline, unknown city, bad payload). */
    suspend fun fetch(city: String): WeatherForecast? = withContext(Dispatchers.IO) {
        try {
            val geo = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(city.trim(), "UTF-8")}&count=1"))
            val place = geo.optJSONArray("results")?.optJSONObject(0) ?: return@withContext null
            val lat = place.getDouble("latitude")
            val lon = place.getDouble("longitude")
            val forecast = JSONObject(
                get(
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                        "&current=temperature_2m,weather_code,is_day" +
                        "&daily=weather_code,temperature_2m_max,temperature_2m_min&forecast_days=4&timezone=auto"
                )
            )
            val current = forecast.getJSONObject("current")
            val daily = forecast.getJSONObject("daily")
            val codes = daily.getJSONArray("weather_code")
            val maxes = daily.getJSONArray("temperature_2m_max")
            val mins = daily.getJSONArray("temperature_2m_min")
            WeatherForecast(
                type = WmoMapping.toWatchType(current.getInt("weather_code"), current.getInt("is_day") == 1),
                currentTemp = current.getDouble("temperature_2m").roundToInt(),
                maxTemp = maxes.getDouble(0).roundToInt(),
                minTemp = mins.getDouble(0).roundToInt(),
                nextDays = (1..3).map {
                    WeatherDay(WmoMapping.toWatchType(codes.getInt(it)), maxes.getDouble(it).roundToInt(), mins.getDouble(it).roundToInt())
                }
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw java.io.IOException("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
