package com.sole.cinevault

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.sole.cinevault.mediainfo.MediaInfoDatabase
import com.sole.cinevault.mediainfo.MediaInfoEntity
import com.sole.cinevault.mediainfo.commitVisibleInfo
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class InfoVisibilityDeviceTest {
    @Test fun revokedWriteDoesNotSurviveRoomReopen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "cv-audit-${UUID.randomUUID()}.db"
        fun open() = Room.databaseBuilder(context, MediaInfoDatabase::class.java, name).build()
        try {
            val database = open()
            try {
                val dao = database.mediaInfoDao()
                runBlocking {
                    dao.upsert(MediaInfoEntity("visible", "{}"))
                    var approved = true
                    val committed = commitVisibleInfo(
                        allowed = { approved },
                        write = {
                            dao.upsert(MediaInfoEntity("hidden", "{}"))
                            approved = false
                        },
                        purge = { dao.delete("hidden") },
                        publish = { error("Revoked record published") },
                    )
                    assertFalse(committed)
                }
            } finally { database.close() }

            val again = open()
            try {
                val paths = runBlocking { again.mediaInfoDao().getAll().map { it.videoPath } }
                assertEquals(listOf("visible"), paths)
            } finally { again.close() }
        } finally { context.deleteDatabase(name) }
    }
}
