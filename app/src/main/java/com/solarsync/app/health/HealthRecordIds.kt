package com.solarsync.app.health

/**
 * Stable client record ids for Health Connect. Health Connect replaces a record that has the same
 * client record id, so a repeated sync updates records instead of adding copies.
 *
 * One id per stored row: a heart-rate point, one day of steps, one sleep session.
 */
object HealthRecordIds {

    private const val PREFIX = "solarsync"

    /** A heart-rate point is unique by its timestamp. */
    fun heartRate(timestampMs: Long): String = "$PREFIX-hr-$timestampMs"

    /** Steps are written once per local day. */
    fun steps(date: String): String = "$PREFIX-steps-$date"

    /** One sleep session, keyed by the moment it started. */
    fun sleep(startMs: Long): String = "$PREFIX-sleep-$startMs"
}
