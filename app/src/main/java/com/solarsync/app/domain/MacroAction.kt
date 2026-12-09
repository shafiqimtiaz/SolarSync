package com.solarsync.app.domain

/** What a watch button does in macro mode, when no media is playing. */
enum class MacroAction(val label: String, val shortLabel: String) {
    NONE("Nothing", "Nothing"),
    WEBHOOK("Call webhook", "Webhook"),
    CAMERA("Open camera", "Camera"),
    RING_PHONE("Ring this phone", "Ring phone"),
    DND_TOGGLE("Toggle Do Not Disturb", "DND");

    companion object {
        /** The action called [name], or [NONE] for anything unknown (e.g. stored by another version). */
        fun fromName(name: String?): MacroAction = entries.firstOrNull { it.name == name } ?: NONE
    }
}
