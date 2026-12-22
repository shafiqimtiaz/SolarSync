package com.solarsync.app.domain

import java.time.Instant
import java.util.Locale

/** A track point as stored for a phone-recorded workout. Altitude and accuracy may be missing. */
data class TrackPoint(
    val timestamp: Long,
    val lat: Double,
    val lon: Double,
    val altitude: Double? = null,
    val accuracy: Float? = null
)

private const val EARTH_RADIUS_M = 6_371_000.0

/** Great-circle distance in metres between two points. */
fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
        Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
        Math.sin(dLon / 2) * Math.sin(dLon / 2)
    return EARTH_RADIUS_M * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
}

/** Points closer than this are treated as jitter. */
internal const val MIN_SEGMENT_M = 1.0

/** Total length of a track in metres. */
fun trackDistanceMeters(points: List<TrackPoint>): Double {
    if (points.size < 2) return 0.0
    var total = 0.0
    for (i in 1 until points.size) {
        val a = points[i - 1]
        val b = points[i]
        val d = haversineMeters(a.lat, a.lon, b.lat, b.lon)
        if (d >= MIN_SEGMENT_M) total += d
    }
    return total
}

/**
 * GPX 1.1 for one workout. Times are UTC, as the format requires. Coordinates keep 7 decimals (about 1 cm).
 * The XML text is escaped, so a watch name with "&" or "<" cannot break the file.
 */
fun gpxFor(name: String, points: List<TrackPoint>): String = buildString {
    append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
    append("<gpx version=\"1.1\" creator=\"SolarSync\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
    append("  <trk>\n")
    append("    <name>").append(xmlEscape(name)).append("</name>\n")
    append("    <trkseg>\n")
    points.forEach { p ->
        append("      <trkpt lat=\"").append(coordinate(p.lat)).append("\" lon=\"").append(coordinate(p.lon)).append("\">")
        p.altitude?.let { append("<ele>").append(String.format(Locale.US, "%.1f", it)).append("</ele>") }
        append("<time>").append(Instant.ofEpochMilli(p.timestamp).toString()).append("</time>")
        append("</trkpt>\n")
    }
    append("    </trkseg>\n")
    append("  </trk>\n")
    append("</gpx>\n")
}

private fun coordinate(value: Double): String = String.format(Locale.US, "%.7f", value)

fun xmlEscape(value: String): String = buildString {
    value.forEach { c ->
        when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&apos;")
            else -> append(c)
        }
    }
}
