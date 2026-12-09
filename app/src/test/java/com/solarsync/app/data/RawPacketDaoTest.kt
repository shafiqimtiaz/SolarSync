package com.solarsync.app.data

import android.content.Context
import androidx.room.Room
import com.solarsync.app.data.dao.RawPacketDao
import com.solarsync.app.data.entity.RawPacketEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * TDD tests for the raw_packets storage cap (Auto Bluetooth Dump, 1.4.0):
 * count + trim-to-newest so the packet table cannot grow without bound.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RawPacketDaoTest {

    private lateinit var db: SolarSyncDatabase
    private lateinit var dao: RawPacketDao

    @Before
    fun setUp() {
        val context: Context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, SolarSyncDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.rawPacketDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test fun countAllReflectsInserts() = runBlocking {
        assertEquals(0, dao.countAll())
        dao.insertAll(
            listOf(
                RawPacketEntity(timestamp = 1000, characteristic = "33f2", hex = "A2 64", decoded = true),
                RawPacketEntity(timestamp = 2000, characteristic = "33f2", hex = "A2 65", decoded = false)
            )
        )
        assertEquals(2, dao.countAll())
    }

    @Test fun trimToNewestKeepsNewestRows() = runBlocking {
        dao.insertAll((1..5).map {
            RawPacketEntity(timestamp = it * 1000L, characteristic = "33f2", hex = "A2 0$it", decoded = true)
        })
        assertEquals(5, dao.countAll())
        dao.trimToNewest(3)
        assertEquals(3, dao.countAll())
        val kept = dao.getSince(0)
        assertEquals(listOf(3000L, 4000L, 5000L), kept.map { it.timestamp })
    }

    @Test fun trimToNewestWithKeepAboveCountIsNoop() = runBlocking {
        dao.insert(RawPacketEntity(timestamp = 1000, characteristic = "33f2", hex = "A2 64", decoded = true))
        dao.trimToNewest(100)
        assertEquals(1, dao.countAll())
    }
}
