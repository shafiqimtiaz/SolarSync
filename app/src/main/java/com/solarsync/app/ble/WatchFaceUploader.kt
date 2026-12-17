package com.solarsync.app.ble

import android.bluetooth.BluetoothGattCharacteristic
import com.solarsync.app.ble.HaylouConnectionManager.Companion.CHAR_DATA_NOTIFY
import com.solarsync.app.ble.HaylouConnectionManager.Companion.CHAR_FACE_NOTIFY
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/** LS05-1 watch-face upload: 1a 02, then 1b-indexed packets on 6101 with 4 KiB block acks, then 1a 03 00. */
class WatchFaceUploader internal constructor(
    private val link: HaylouConnectionManager,
    private val scope: CoroutineScope
) {
    private val _uploadState = MutableStateFlow<WatchFaceUploadState>(WatchFaceUploadState.Idle)
    val uploadState: StateFlow<WatchFaceUploadState> = _uploadState.asStateFlow()

    private val _uploadFrames = MutableStateFlow<List<String>>(emptyList())
    /** The last few frames the watch sent on 6002/6102 during the upload. */
    val uploadFrames: StateFlow<List<String>> = _uploadFrames.asStateFlow()

    private val _chosenFace = MutableStateFlow<FaceFile?>(null)
    /** Name and size of the file held for upload; stays after an upload so it can be sent again. */
    val chosenFace: StateFlow<FaceFile?> = _chosenFace.asStateFlow()

    @Volatile private var pendingFace: ByteArray? = null
    @Volatile private var uploadJob: Job? = null
    /** The 6002 frame the upload is waiting for: (matches, reply). */
    @Volatile private var uploadReplyWait: Pair<(ByteArray) -> Boolean, CompletableDeferred<ByteArray>>? = null

    /**
     * Accepts [rawBytes] for upload if they fit the watch's limit. A .zip is opened and its
     * largest "HSWT" entry is used; other files are sent as they are (flagged if they do not look like a face).
     * Unzipping can take a while, so call it off the main thread.
     */
    fun chooseWatchFaceFile(rawName: String, rawBytes: ByteArray) {
        if (uploadJob?.isActive == true) return
        var name = rawName
        var bytes = rawBytes
        var noFaceInZip = false
        val tooLarge = bytes.size > WatchFaceFiles.MAX_PICK_BYTES
        if (!tooLarge && bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() &&
            bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()
        ) {
            val entry = extractFaceFromZip(bytes)
            if (entry != null) {
                name = entry.first
                bytes = entry.second
            } else {
                noFaceInZip = true
            }
        }
        val max = link.watchFaceInfo.value?.maxSizeBytes
        pendingFace = null
        _chosenFace.value = null
        _uploadFrames.value = emptyList()
        _uploadState.value = when {
            tooLarge -> WatchFaceUploadState.Failed("The file is too large to be a watch face.")
            noFaceInZip -> WatchFaceUploadState.Failed("This .zip has no LS05 face file inside.")
            bytes.isEmpty() -> WatchFaceUploadState.Failed("The file is empty.")
            max != null && bytes.size > max ->
                WatchFaceUploadState.Failed("The file is ${bytes.size} bytes; the watch accepts at most $max.")
            else -> {
                pendingFace = bytes
                _chosenFace.value = FaceFile(name, bytes.size.toLong(), Ls05Protocol.isWatchFaceFile(bytes))
                WatchFaceUploadState.FileChosen(name, bytes.size.toLong())
            }
        }
    }

    private fun extractFaceFromZip(zip: ByteArray): Pair<String, ByteArray>? =
        try {
            WatchFaceFiles.largestFaceInZip(zip)
        } catch (e: java.io.IOException) {
            link.debugLog.info("Could not read the .zip: ${e.message}")
            null
        }

    fun clearWatchFaceUpload() {
        if (uploadJob?.isActive == true) return
        pendingFace = null
        _chosenFace.value = null
        _uploadState.value = WatchFaceUploadState.Idle
    }

    fun cancelWatchFaceUpload() {
        if (uploadJob?.isActive != true) return
        link.debugLog.info("Watch-face upload cancelled by the user")
        uploadJob?.cancel()
    }

    fun startWatchFaceUpload() {
        val file = pendingFace ?: return
        if (uploadJob?.isActive == true) return
        uploadJob = scope.launch {
            try {
                _uploadFrames.value = emptyList()
                _uploadState.value = runWatchFaceUpload(file)
            } catch (e: CancellationException) {
                _uploadState.value = WatchFaceUploadState.Failed("Cancelled. No further data was sent.")
                throw e
            } finally {
                uploadReplyWait = null
            }
        }
    }

    private fun expectUploadReply(matches: (ByteArray) -> Boolean): CompletableDeferred<ByteArray> {
        val reply = CompletableDeferred<ByteArray>()
        uploadReplyWait = matches to reply
        return reply
    }

    private suspend fun awaitUploadReply(reply: CompletableDeferred<ByteArray>, timeoutMs: Long): ByteArray? =
        withTimeoutOrNull(timeoutMs) { reply.await() }.also { uploadReplyWait = null }

    private enum class FaceSendOutcome { DONE, RETRY, DROPPED }

    private suspend fun runWatchFaceUpload(file: ByteArray): WatchFaceUploadState {
        fun fail(reason: String): WatchFaceUploadState {
            link.debugLog.info("Watch-face upload failed: $reason")
            return WatchFaceUploadState.Failed(reason)
        }
        if (link.watchModel.value != WatchModel.LS05_1) return fail("Only the Haylou Solar LS05 is supported.")
        if (!link.isLinkUp()) return fail("The watch is not connected.")
        val writer = link.faceWriter ?: return fail("The watch has no face upload channel (6101).")
        _uploadState.value = WatchFaceUploadState.Starting

        if (link.watchFaceInfo.value == null) {
            link.queryWatchFace()
            withTimeoutOrNull(5_000) { link.watchFaceInfo.filterNotNull().first() }
        }
        val max = link.watchFaceInfo.value?.maxSizeBytes ?: return fail("The watch did not report its face size limit.")
        if (file.size > max) return fail("The file is ${file.size} bytes; the watch accepts at most $max.")

        val reported = link.readCharacteristic(writer)
        val want = if (reported != null && reported.size >= 2) {
            ((reported[0].toInt() and 0xFF) shl 8) or (reported[1].toInt() and 0xFF)
        } else null
        val wanted = want?.takeIf { it > 0 } ?: Ls05Protocol.DEFAULT_FACE_PACKET_SIZE
        if (link.linkMtu < wanted) link.requestMtuAndWait(minOf(wanted, 517))
        val payload = Ls05Protocol.watchFacePacketSize(want, link.linkMtu)
        link.debugLog.info("Watch-face packet size: watch wants $wanted, link MTU ${link.linkMtu}, payload $payload B")
        if (payload < 17) return fail("The Bluetooth packet size is too small (${link.linkMtu}).")

        val packets = Ls05Protocol.splitWatchFace(file, payload)
        link.debugLog.info("Watch-face upload: ${file.size} bytes, ${packets.size} packets")
        if (packets.size > 0xFFFF) return fail("The file needs more packets than the 2-byte index can count.")

        val pacing = listOf(10 to 30L, 5 to 30L, 2 to 20L)
        var lastReason = "no answer"
        for ((attempt, pace) in pacing.withIndex()) {
            if (attempt > 0) {
                link.debugLog.info("Watch-face upload interrupted ($lastReason), retrying (${attempt + 1}/${pacing.size})")
                _uploadState.value = WatchFaceUploadState.Starting
                delay(3_000)
            }
            if (!link.isLinkUp()) return fail("The connection dropped before the transfer started.")
            val ready = expectUploadReply { Ls05Protocol.isWatchFaceReply(it) && it[1] == 0x02.toByte() }
            link.writeCommand(Ls05Protocol.buildWatchFaceUploadStart(), "watch-face upload start")
            val startReply = awaitUploadReply(ready, 10_000) ?: return fail("The watch did not get ready for the upload.")
            link.debugLog.info("Watch-face upload start reply: ${startReply.toSpacedHex()}")

            var reason = "no answer"
            val outcome = sendFacePackets(writer, packets, pace.first, pace.second) { reason = it }
            when (outcome) {
                FaceSendOutcome.DONE -> break
                FaceSendOutcome.DROPPED -> return fail("The connection dropped during the transfer.")
                FaceSendOutcome.RETRY -> {
                    lastReason = reason
                    if (attempt == pacing.lastIndex) {
                        return fail("The transfer was interrupted ${pacing.size} times (last: $lastReason). Keep the watch close to the phone and try again.")
                    }
                }
            }
        }
        if (!link.isLinkUp()) return fail("The connection dropped before the last step.")

        _uploadState.value = WatchFaceUploadState.Finishing
        delay(1_000)
        val result = expectUploadReply {
            Ls05Protocol.isWatchFaceReply(it) && it.size >= 3 && it[1] == 0x03.toByte() && (it[2].toInt() and 0xFF) in 0..2
        }
        link.writeCommand(Ls05Protocol.buildWatchFaceUploadEnd(), "watch-face upload end")
        val endReply = awaitUploadReply(result, 20_000) ?: return fail("The watch did not report the result.")
        link.debugLog.info("Watch-face upload result: ${endReply.toSpacedHex()}")
        return when (endReply[2].toInt() and 0xFF) {
            0 -> {
                link.queryWatchFace()
                WatchFaceUploadState.Done(endReply.toSpacedHex())
            }
            1 -> fail("The watch rejected the file: checksum (file check) failed.")
            else -> fail("The watch rejected the file: it is too big.")
        }
    }

    private suspend fun sendFacePackets(
        writer: BluetoothGattCharacteristic,
        packets: List<ByteArray>,
        every: Int,
        pauseMs: Long,
        onReason: (String) -> Unit
    ): FaceSendOutcome {
        val n = packets.size
        var idx = 0
        var inBlock = 0
        while (idx < n) {
            if (!link.isLinkUp()) return FaceSendOutcome.DROPPED
            _uploadState.value = WatchFaceUploadState.Sending(idx, n)
            val data = packets[idx]
            val blockEnd = inBlock + data.size >= Ls05Protocol.FACE_BLOCK_BYTES && idx + 1 < n
            val reply = if (blockEnd) expectUploadReply { Ls05Protocol.isWatchFaceReply(it) } else null
            link.writeFacePacket(writer, Ls05Protocol.buildWatchFacePacket(idx, data), "watch-face packet ${idx + 1}/$n")
            link.awaitQueueIdle()
            inBlock += data.size
            if (idx % every == every - 1) delay(pauseMs)
            if (reply == null) {
                idx++
                continue
            }
            val ack = awaitUploadReply(reply, 12_000)
            if (ack != null && ack.size >= 3 && ack[1] == 0x03.toByte() && ack[2] == 0x04.toByte()) {
                inBlock = 0
                idx++
            } else if (ack != null && ack.size >= 5 && ack[1] == 0x03.toByte() && ack[2] == 0x03.toByte()) {
                val resend = ((ack[3].toInt() and 0xFF) shl 8) or (ack[4].toInt() and 0xFF)
                if (resend >= n) {
                    onReason(ack.toSpacedHex())
                    return FaceSendOutcome.RETRY
                }
                idx = resend
                inBlock = 0
            } else {
                onReason(ack?.toSpacedHex() ?: "no answer")
                return FaceSendOutcome.RETRY
            }
        }
        return FaceSendOutcome.DONE
    }

    val isActive: Boolean get() = uploadJob?.isActive == true

    /** A frame from the watch: kept for the upload screen, and handed to the step waiting for it. */
    internal fun onFrame(charUuid: UUID, data: ByteArray) {
        if (!isActive || (charUuid != CHAR_DATA_NOTIFY && charUuid != CHAR_FACE_NOTIFY)) return
        _uploadFrames.value = (_uploadFrames.value + "${shortUuid(charUuid)}: ${data.toSpacedHex()}").takeLast(5)
        val wait = uploadReplyWait
        if (wait != null && charUuid == CHAR_DATA_NOTIFY && wait.first(data)) wait.second.complete(data)
    }
}
