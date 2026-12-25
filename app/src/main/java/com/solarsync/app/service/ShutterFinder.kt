package com.solarsync.app.service

/** What the shutter search needs to know about one view on the camera app's screen, in screen pixels. */
data class ScreenNode(
    val id: String?,
    val description: String?,
    val clickable: Boolean,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width get() = right - left
    val height get() = bottom - top
    val centerX get() = (left + right) / 2f
    val centerY get() = (top + bottom) / 2f
}

/** Exact view ids, best first: Samsung's while recording, Google's and most others', Samsung's otherwise. */
private val SHUTTER_IDS = listOf("stop_button", "shutter_button", "center_button_container")
private val SHUTTER_WORDS = listOf("shutter", "take photo", "take picture", "take a photo", "take a picture", "capture", "start recording", "stop recording")
private val NOT_SHUTTER = listOf("speed", "sound")

/**
 * The shutter button among [nodes], or null. Camera apps name it differently, so this goes from sure to likely:
 * a known view id, then any id or description that says shutter, then the biggest round-ish button in the
 * middle of the bottom of the screen (of the right side, in landscape), which also works in other languages.
 */
fun findShutter(nodes: List<ScreenNode>, screen: ScreenNode): ScreenNode? {
    val shortSide = minOf(screen.width, screen.height)
    val buttons = nodes.filter { it.width > 0 && it.height > 0 && maxOf(it.width, it.height) < shortSide * 0.45f }
    fun ScreenNode.named(): Boolean {
        val id = id?.substringAfterLast('/')?.lowercase().orEmpty()
        val text = description?.lowercase().orEmpty()
        return NOT_SHUTTER.none { it in id || it in text } && ("shutter" in id || SHUTTER_WORDS.any { it in text })
    }
    fun ScreenNode.placed(): Boolean {
        val x = (centerX - screen.left) / screen.width
        val y = (centerY - screen.top) / screen.height
        val (across, along) = if (screen.height >= screen.width) x to y else y to x
        return clickable && across in 0.42f..0.58f && along > 0.65f &&
            width < height * 1.3f && height < width * 1.3f && width > shortSide * 0.12f
    }
    return SHUTTER_IDS.firstNotNullOfOrNull { id -> nodes.firstOrNull { it.id?.endsWith(":id/$id") == true } }
        ?: buttons.filter { it.named() }.maxByOrNull { it.width * it.height }
        ?: buttons.filter { it.placed() }.maxByOrNull { it.width * it.height }
}
