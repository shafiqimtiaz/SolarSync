package com.solarsync.app.domain

/** Sport kind for a workout recorded on the phone. The watch uses its own small values, starting at 0x01. */
const val OUTDOOR_SPORT_KIND = 0x80

const val OUTDOOR_SPORT_NAME = "Outdoor workout"

/** A walk saved from an hour with many steps; the times come from the hourly history. */
const val WALK_SPORT_KIND = 0x81

const val WALK_SPORT_NAME = "Walk"
