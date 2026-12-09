package com.solarsync.app.weather

import com.solarsync.app.ble.Ls05Protocol
import com.solarsync.app.ble.WeatherDay
import com.solarsync.app.ble.WeatherDay7
import com.solarsync.app.ble.WeatherForecast
import com.solarsync.app.ble.WeatherForecast7Day
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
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

/** Open-Meteo lookup via HttpURLConnection + org.json. Never throws: every failure is a null result. */
object WeatherClient {
    private const val TIMEOUT_MS = 10_000
    private const val MAX_RESPONSE_CHARS = 256 * 1024

    /** Null on any failure (offline, unknown city, non-200, malformed payload). */
    suspend fun fetch(city: String, http: (String) -> String = ::get): WeatherForecast? = withContext(Dispatchers.IO) {
        if (city.isBlank()) return@withContext null
        try {
            val geocoding = http("https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(city.trim(), "UTF-8")}&count=1")
            val (lat, lon) = parseLocation(geocoding) ?: return@withContext null
            parseForecast(
                http(
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                        "&current=temperature_2m,weather_code,is_day" +
                        "&daily=weather_code,temperature_2m_max,temperature_2m_min&forecast_days=4&timezone=auto"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // IOException (no network, timeout, HTTP error), SecurityException, anything unexpected
            null
        }
    }

    /** First match of a geocoding response as (latitude, longitude); null if there is none or it is malformed. */
    fun parseLocation(json: String): Pair<Double, Double>? = try {
        val place = JSONObject(json).optJSONArray("results")?.optJSONObject(0)
        if (place == null) null else place.getDouble("latitude") to place.getDouble("longitude")
    } catch (e: JSONException) {
        null
    }

    /** Today plus the next six days (LS05-1 7-day weather). pm25/air quality are not
     *  fetched (separate Open-Meteo API) and stay 0. Null on any failure. */
    suspend fun fetch7Day(city: String, http: (String) -> String = ::get): WeatherForecast7Day? =
        withContext(Dispatchers.IO) {
            if (city.isBlank()) return@withContext null
            try {
                val geocoding = http("https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(city.trim(), "UTF-8")}&count=1")
                val (lat, lon) = parseLocation(geocoding) ?: return@withContext null
                parseForecast7Day(
                    city.trim(),
                    http(
                        "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                            "&current=temperature_2m,weather_code,is_day" +
                            "&daily=weather_code,temperature_2m_max,temperature_2m_min&forecast_days=7&timezone=auto"
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }

    /** Today plus the next six days from a 7-day forecast response; null if malformed. */
    fun parseForecast7Day(city: String, json: String): WeatherForecast7Day? = try {
        val forecast = JSONObject(json)
        val current = forecast.getJSONObject("current")
        val daily = forecast.getJSONObject("daily")
        val codes = daily.getJSONArray("weather_code")
        val maxes = daily.getJSONArray("temperature_2m_max")
        val mins = daily.getJSONArray("temperature_2m_min")
        WeatherForecast7Day(
            type = Ls05Protocol.ls05WeatherType(current.getInt("weather_code")),
            currentTemp = current.getDouble("temperature_2m").roundToInt(),
            maxTemp = maxes.getDouble(0).roundToInt(),
            minTemp = mins.getDouble(0).roundToInt(),
            city = city,
            nextDays = (1..6).map {
                WeatherDay7(
                    Ls05Protocol.ls05WeatherType(codes.getInt(it)),
                    maxes.getDouble(it).roundToInt(),
                    mins.getDouble(it).roundToInt()
                )
            }
        )
    } catch (e: JSONException) {
        null
    }

    /** Today plus the next three days from a forecast response; null if anything is missing or malformed. */
    fun parseForecast(json: String): WeatherForecast? = try {
        val forecast = JSONObject(json)
        val current = forecast.getJSONObject("current")
        val daily = forecast.getJSONObject("daily")
        val codes = daily.getJSONArray("weather_code")
        val maxes = daily.getJSONArray("temperature_2m_max")
        val mins = daily.getJSONArray("temperature_2m_min")
        WeatherForecast(
            type = WmoMapping.toWatchType(current.getInt("weather_code"), current.optInt("is_day", 1) == 1),
            currentTemp = current.getDouble("temperature_2m").roundToInt(),
            maxTemp = maxes.getDouble(0).roundToInt(),
            minTemp = mins.getDouble(0).roundToInt(),
            nextDays = (1..3).map {
                WeatherDay(WmoMapping.toWatchType(codes.getInt(it)), maxes.getDouble(it).roundToInt(), mins.getDouble(it).roundToInt())
            }
        )
    } catch (e: JSONException) {
        null
    }

    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.useCaches = false
            conn.setRequestProperty("Accept", "application/json")
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("HTTP $code")
            return conn.inputStream.bufferedReader().use { reader ->
                val out = StringBuilder()
                val buffer = CharArray(4096)
                while (out.length < MAX_RESPONSE_CHARS) {
                    val n = reader.read(buffer)
                    if (n < 0) break
                    out.append(buffer, 0, n)
                }
                out.toString()
            }
        } finally {
            conn.disconnect()
        }
    }
}
