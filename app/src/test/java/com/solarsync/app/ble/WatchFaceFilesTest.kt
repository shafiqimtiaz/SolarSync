package com.solarsync.app.ble

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class WatchFaceFilesTest {

    private fun face(size: Int) = ByteArray(size).also {
        it[0] = 'H'.code.toByte(); it[1] = 'S'.code.toByte(); it[2] = 'W'.code.toByte(); it[3] = 'T'.code.toByte()
    }

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zout ->
            for ((name, data) in entries) {
                zout.putNextEntry(ZipEntry(name))
                zout.write(data)
                zout.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun readAtMostReadsSmallInputWhole() {
        val data = ByteArray(100) { it.toByte() }
        assertArrayEquals(data, WatchFaceFiles.readAtMost(data.inputStream(), 100))
    }

    @Test
    fun readAtMostStopsOneBytePastTheLimit() {
        val data = ByteArray(100_000)
        assertEquals(1001, WatchFaceFiles.readAtMost(data.inputStream(), 1000).size)
    }

    @Test
    fun largestFaceInZipPicksTheBiggestFace() {
        val zip = zipOf("readme.txt" to ByteArray(5000), "faces/small.bin" to face(100), "faces/big.bin" to face(300))
        val found = WatchFaceFiles.largestFaceInZip(zip)!!
        assertEquals("big.bin", found.first)
        assertEquals(300, found.second.size)
    }

    @Test
    fun largestFaceInZipSkipsEntriesOverTheLimit() {
        val zip = zipOf("huge.bin" to face(5000), "ok.bin" to face(200))
        val found = WatchFaceFiles.largestFaceInZip(zip, maxEntryBytes = 1000)!!
        assertEquals("ok.bin", found.first)
    }

    @Test
    fun largestFaceInZipIsNullWithoutAFace() {
        assertNull(WatchFaceFiles.largestFaceInZip(zipOf("a.txt" to ByteArray(10))))
    }
}
