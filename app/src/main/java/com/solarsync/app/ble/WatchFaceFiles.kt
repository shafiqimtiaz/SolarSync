package com.solarsync.app.ble

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Size limits for a file picked for a watch-face upload, so a huge pick or a .zip that
 * unpacks to gigabytes is refused instead of being read into memory whole.
 */
internal object WatchFaceFiles {
    /** LS05 faces are a few hundred KB; a picked file or .zip entry over this is never a face. */
    const val MAX_PICK_BYTES = 8 * 1024 * 1024

    /**
     * Reads at most [limit] + 1 bytes of [input], so a result longer than [limit]
     * means the input was too large and the rest was not read.
     */
    fun readAtMost(input: InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var left = limit + 1
        while (left > 0) {
            val n = input.read(buf, 0, minOf(buf.size, left))
            if (n < 0) break
            out.write(buf, 0, n)
            left -= n
        }
        return out.toByteArray()
    }

    /**
     * The largest LS05 face file in [zip], by entry name without folders, or null if it holds none.
     * Entries over [maxEntryBytes] are skipped after reading at most one byte past the limit.
     * Throws [java.io.IOException] for a damaged .zip.
     */
    fun largestFaceInZip(zip: ByteArray, maxEntryBytes: Int = MAX_PICK_BYTES): Pair<String, ByteArray>? {
        var best: Pair<String, ByteArray>? = null
        ZipInputStream(zip.inputStream()).use { zin ->
            while (true) {
                val entry = zin.nextEntry ?: break
                if (entry.isDirectory) continue
                val data = readAtMost(zin, maxEntryBytes)
                if (data.size > maxEntryBytes) continue
                if (Ls05Protocol.isWatchFaceFile(data) && data.size > (best?.second?.size ?: -1)) {
                    best = entry.name.substringAfterLast('/') to data
                }
            }
        }
        return best
    }
}
