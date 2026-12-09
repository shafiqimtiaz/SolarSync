package com.solarsync.app.weather

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** Robolectric supplies the real org.json implementation. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WeatherClientTest {

    private val geocoding = """{"results":[{"name":"Lisbon","latitude":38.72,"longitude":-9.14}]}"""
    private val forecast = """
        {"current":{"temperature_2m":14.4,"weather_code":3,"is_day":1},
         "daily":{"weather_code":[3,61,0,1],"temperature_2m_max":[16.2,15.0,17.5,18.0],"temperature_2m_min":[9.1,8.0,7.5,9.9]}}
    """.trimIndent()

    private fun fakeHttp(vararg responses: String): (String) -> String {
        var i = 0
        return { responses[i++] }
    }

    @Test
    fun parsesLocation() {
        assertEquals(38.72 to -9.14, WeatherClient.parseLocation(geocoding))
    }

    @Test
    fun unknownCityHasNoResults() {
        assertNull(WeatherClient.parseLocation("""{"generationtime_ms":0.5}"""))
        assertNull(WeatherClient.parseLocation("""{"results":[]}"""))
    }

    @Test
    fun malformedJsonIsNullNotACrash() {
        assertNull(WeatherClient.parseLocation("<html>502 Bad Gateway</html>"))
        assertNull(WeatherClient.parseForecast("not json"))
        assertNull(WeatherClient.parseForecast("{}"))
        assertNull(WeatherClient.parseForecast("""{"current":{"temperature_2m":1.0,"weather_code":1},"daily":{"weather_code":[1],"temperature_2m_max":[1],"temperature_2m_min":[1]}}"""))
        assertNull(WeatherClient.parseLocation("""{"results":[{"name":"x"}]}"""))
    }

    @Test
    fun parsesSevenDayForecastForLs05() = runBlocking {
        val forecast7 = """
            {"current":{"temperature_2m":14.4,"weather_code":3,"is_day":1},
             "daily":{"weather_code":[3,61,0,1,71,95,2],
             "temperature_2m_max":[16.2,15.0,17.5,18.0,5.0,20.0,12.0],
             "temperature_2m_min":[9.1,8.0,7.5,9.9,-2.0,10.0,3.0]}}
        """.trimIndent()
        val result = WeatherClient.fetch7Day("Lisbon", fakeHttp(geocoding, forecast7))!!
        // WMO 3 -> LS05 cloudy (3); snow (71) -> sleet (6); thunderstorm (95) -> 5.
        assertEquals(3, result.type)
        assertEquals(14, result.currentTemp)
        assertEquals(16, result.maxTemp)
        assertEquals(9, result.minTemp)
        assertEquals("Lisbon", result.city)
        assertEquals(6, result.nextDays.size)
        assertEquals(7, result.nextDays[0].type) // WMO 61 rain
        assertEquals(1, result.nextDays[1].type) // WMO 0 sun
        assertEquals(6, result.nextDays[3].type) // WMO 71 snow as sleet
        assertEquals(5, result.nextDays[4].type) // WMO 95 thunderstorm
        assertEquals(2, result.nextDays[5].type) // WMO 2 partly cloudy
        assertNull(WeatherClient.parseForecast7Day("Lisbon", "not json"))
    }
    @Test
    fun parsesForecast() {
        val result = WeatherClient.parseForecast(forecast)!!
        assertEquals(14, result.currentTemp)
        assertEquals(16, result.maxTemp)
        assertEquals(9, result.minTemp)
        assertEquals(3, result.nextDays.size)
        assertEquals(18, result.nextDays.last().maxTemp)
    }

    @Test
    fun fetchReturnsForecast() = runBlocking {
        assertNotNull(WeatherClient.fetch("Lisbon", fakeHttp(geocoding, forecast)))
    }

    @Test
    fun noNetworkOrHttpErrorIsNull() = runBlocking {
        assertNull(WeatherClient.fetch("Lisbon") { throw IOException("Unable to resolve host") })
        assertNull(WeatherClient.fetch("Lisbon") { throw IOException("HTTP 500") })
        assertNull(WeatherClient.fetch("Lisbon") { throw SecurityException("no INTERNET") })
    }

    @Test
    fun malformedResponseAndBlankCityAreNull() = runBlocking {
        assertNull(WeatherClient.fetch("Lisbon", fakeHttp("garbage")))
        assertNull(WeatherClient.fetch("Lisbon", fakeHttp(geocoding, "garbage")))
        assertNull(WeatherClient.fetch("   ") { fail("must not call the network"); "" })
    }

    @Test
    fun cancellationIsNotSwallowed() {
        try {
            runBlocking { WeatherClient.fetch("Lisbon") { throw CancellationException("stop") } }
            fail("expected cancellation")
        } catch (expected: CancellationException) {
            // propagated
        }
    }
}
