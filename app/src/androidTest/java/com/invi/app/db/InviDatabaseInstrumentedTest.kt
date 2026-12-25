package com.invi.app.db

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.invi.app.data.local.InviDatabase
import com.invi.app.data.local.ScannedInvitationEntity
import com.invi.app.data.local.SyncStatus
import com.invi.app.data.parser.InvitationParser
import com.invi.app.data.repository.ScanPipeline
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class InviDatabaseInstrumentedTest {

    private lateinit var db: InviDatabase

    @Before
    fun createDb() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, InviDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun closeDb() {
        db.close()
    }

    @Test
    fun insertAndMarkSyncedSupportsDuplicateLookup() = runTest {
        val parsed = InvitationParser().parseText(
            "Annual Tech Fest 2027\nSaturday, 16 January 2027\n6 PM\nVenue: Ramdeobaba University, Nagpur",
            LocalDate.of(2026, 12, 25)
        )
        val fp = ScanPipeline.computeEventFingerprint(parsed)
        val entity = ScannedInvitationEntity.fromParsed(
            parsed = parsed,
            imagePath = "/tmp/test.png",
            imageHash = "hash123",
            eventFingerprint = fp
        )
        val dao = db.scannedInvitationDao()
        val id = dao.insert(entity)

        dao.markSynced(
            id = id,
            googleEventId = "gcal_abc",
            googleCalendarId = "primary",
            htmlLink = "https://www.google.com/calendar/event?eid=gcal_abc",
            syncStatus = SyncStatus.SYNCED.name,
            reminderVerified = true,
            syncedAtEpochMs = System.currentTimeMillis()
        )

        val dup = dao.findSyncedByFingerprint(fp)
        assertNotNull(dup)
        assertEquals("gcal_abc", dup!!.googleEventId)
        assertTrue(dup.reminderVerified)
    }
}
