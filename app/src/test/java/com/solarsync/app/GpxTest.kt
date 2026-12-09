package com.solarsync.app

import com.solarsync.app.domain.TrackPoint
import com.solarsync.app.domain.gpxFor
import com.solarsync.app.domain.haversineMeters
import com.solarsync.app.domain.trackDistanceMeters
import com.solarsync.app.domain.xmlEscape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxTest {

    @Test
    fun haversineMatchesOneDegreeOfLatitude() {
        val distance = haversineMeters(0.0, 0.0, 1.0, 0.0)
        // One degree of latitude is about 111.2 km.
        assertEquals(111_195.0, distance, 300.0)
    }

    @Test
    fun trackDistanceSkipsTinyJitter() {
        val points = listOf(
            TrackPoint(timestamp = 0, lat = 52.0, lon = 4.0),
            TrackPoint(timestamp = 1_000, lat = 52.000004, lon = 4.0), // about 0.4 m
            TrackPoint(timestamp = 2_000, lat = 52.001, lon = 4.0)     // about 111 m from the first
        )
        val distance = trackDistanceMeters(points)
        assertEquals(111.19, distance, 1.0)
    }

    @Test
    fun aSinglePointHasNoDistance() {
        assertEquals(0.0, trackDistanceMeters(emptyList()), 0.0)
        assertEquals(0.0, trackDistanceMeters(listOf(TrackPoint(0, 1.0, 2.0))), 0.0)
    }

    @Test
    fun gpxHasOnePointPerFix() {
        val points = listOf(
            TrackPoint(timestamp = 1_765_300_000_000, lat = 52.3702157, lon = 4.8951679, altitude = 12.3),
            TrackPoint(timestamp = 1_765_300_005_000, lat = 52.3704157, lon = 4.8954679)
        )
        val gpx = gpxFor("Outdoor & test <run>", points)
        assertEquals(2, Regex("<trkpt ").findAll(gpx).count())
        assertTrue(gpx.contains("lat=\"52.3702157\""))
        assertTrue(gpx.contains("<ele>12.3</ele>"))
        assertTrue(gpx.contains("<name>Outdoor &amp; test &lt;run&gt;</name>"))
        assertTrue(gpx.contains("2025-12-09T"))
        assertTrue(gpx.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"))
    }

    @Test
    fun xmlEscapeCoversAttributeCharacters() {
        assertEquals("a&amp;b&lt;c&gt;d&quot;e&apos;f", xmlEscape("a&b<c>d\"e'f"))
    }
}
