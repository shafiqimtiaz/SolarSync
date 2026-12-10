package com.solarsync.app.ble

/** Progress of an LS05-1 watch-face upload. */
sealed class WatchFaceUploadState {
    object Idle : WatchFaceUploadState()
    data class FileChosen(val name: String, val sizeBytes: Long) : WatchFaceUploadState()
    object Starting : WatchFaceUploadState()
    data class Sending(val sentChunks: Int, val totalChunks: Int) : WatchFaceUploadState()
    object Finishing : WatchFaceUploadState()
    /** The watch accepted the file; [replyHex] is its final reply. */
    data class Done(val replyHex: String) : WatchFaceUploadState()
    data class Failed(val reason: String) : WatchFaceUploadState()
}

/** The face file the app is holding for upload. */
data class FaceFile(val name: String, val sizeBytes: Long, val looksLikeFace: Boolean = true)
