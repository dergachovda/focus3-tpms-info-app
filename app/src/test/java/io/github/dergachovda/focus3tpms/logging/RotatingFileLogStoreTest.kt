package io.github.dergachovda.focus3tpms.logging

import io.github.dergachovda.focus3tpms.domain.ObdLogEntry
import io.github.dergachovda.focus3tpms.domain.ObdLogEntry.Direction
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RotatingFileLogStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun millisForDate(year: Int, month: Int, day: Int, hour: Int = 12): Long =
        LocalDate.of(year, month, day)
            .atTime(hour, 0, 0)
            .toInstant(ZoneOffset.UTC)
            .toEpochMilli()

    private fun createStore(
        clockMillis: () -> Long = { millisForDate(2026, 12, 21) },
        maxFileBytes: Long = RotatingFileLogStore.DEFAULT_MAX_FILE_BYTES,
        maxTotalBytes: Long = RotatingFileLogStore.DEFAULT_MAX_TOTAL_BYTES,
    ): RotatingFileLogStore {
        val logDir = File(tempFolder.root, "obd_logs")
        val exportDir = File(tempFolder.root, "shared_logs")
        return RotatingFileLogStore(
            logDir = logDir,
            exportDir = exportDir,
            clock = clockMillis,
            maxFileBytes = maxFileBytes,
            maxTotalBytes = maxTotalBytes,
            zoneId = ZoneOffset.UTC,
        )
    }

    @Test
    fun `regular mode persists INFO and ERROR only while debug mode persists TX and RX too`() {
        val ts = millisForDate(2026, 12, 21)
        val store = createStore(clockMillis = { ts })

        store.write(ObdLogEntry(ts, Direction.TX, "ATZ"), includeRawTraffic = false)
        store.write(ObdLogEntry(ts, Direction.RX, "ELM327 v1.5"), includeRawTraffic = false)
        store.write(ObdLogEntry(ts, Direction.INFO, "Connected"), includeRawTraffic = false)
        store.write(ObdLogEntry(ts, Direction.ERROR, "Timeout"), includeRawTraffic = false)

        val logFile = File(tempFolder.root, "obd_logs/obd-2026-12-21.log")
        assertTrue(logFile.exists())
        val regularLines = logFile.readLines()
        assertEquals(2, regularLines.size)
        assertTrue(regularLines[0].contains("INFO"))
        assertTrue(regularLines[0].contains("Connected"))
        assertTrue(regularLines[1].contains("ERROR"))
        assertTrue(regularLines[1].contains("Timeout"))

        store.write(ObdLogEntry(ts, Direction.TX, "222813"), includeRawTraffic = true)
        store.write(ObdLogEntry(ts, Direction.RX, "6228130294"), includeRawTraffic = true)

        val debugLines = logFile.readLines()
        assertEquals(4, debugLines.size)
        assertTrue(debugLines[2].contains("TX"))
        assertTrue(debugLines[2].contains("222813"))
        assertTrue(debugLines[3].contains("RX"))
        assertTrue(debugLines[3].contains("6228130294"))
    }

    @Test
    fun `rotates daily file when maxFileBytes is exceeded`() {
        val ts = millisForDate(2026, 12, 21)
        val store = createStore(
            clockMillis = { ts },
            maxFileBytes = 120L,
            maxTotalBytes = 10_000L,
        )

        repeat(6) { idx ->
            store.write(
                ObdLogEntry(ts, Direction.INFO, "Event payload number $idx for rotation test"),
                includeRawTraffic = false,
            )
        }

        val logDir = File(tempFolder.root, "obd_logs")
        val names = logDir.listFiles()?.map { it.name }?.sorted() ?: emptyList()
        assertTrue(names.contains("obd-2026-12-21.log"))
        assertTrue(names.contains("obd-2026-12-21.1.log"))
        assertTrue(names.size >= 2)
    }

    @Test
    fun `enforces total disk size cap by deleting oldest files`() {
        val ts = millisForDate(2026, 12, 21)
        val store = createStore(
            clockMillis = { ts },
            maxFileBytes = 100L,
            maxTotalBytes = 250L,
        )

        repeat(10) { idx ->
            store.write(
                ObdLogEntry(ts, Direction.INFO, "Payload $idx with enough characters to fill file"),
                includeRawTraffic = false,
            )
        }

        val stats = store.stats()
        assertTrue("Expected totalBytes <= 250, got ${stats.totalBytes}", stats.totalBytes <= 250L)
        assertTrue(stats.fileCount >= 1)
    }

    @Test
    fun `pruneExpired deletes files strictly older than retentionDays`() {
        var now = millisForDate(2026, 12, 21)
        val store = createStore(clockMillis = { now })

        val oldDay = millisForDate(2026, 12, 10)
        val boundaryDay = millisForDate(2026, 12, 14)
        val recentDay = millisForDate(2026, 12, 20)

        store.write(ObdLogEntry(oldDay, Direction.INFO, "Old"), includeRawTraffic = false)
        store.write(ObdLogEntry(boundaryDay, Direction.INFO, "Boundary"), includeRawTraffic = false)
        store.write(ObdLogEntry(recentDay, Direction.INFO, "Recent"), includeRawTraffic = false)

        store.pruneExpired(retentionDays = 7)

        val logDir = File(tempFolder.root, "obd_logs")
        assertFalse(File(logDir, "obd-2026-12-10.log").exists())
        assertTrue(File(logDir, "obd-2026-12-14.log").exists())
        assertTrue(File(logDir, "obd-2026-12-20.log").exists())
    }

    @Test
    fun `exportZip masks MAC addresses when requested and leaves original files intact`() {
        val ts = millisForDate(2026, 12, 21)
        val store = createStore(clockMillis = { ts })

        assertNull(store.exportZip(maskMacAddresses = true))

        store.write(
            ObdLogEntry(ts, Direction.INFO, "Connecting to vLinker (AA:BB:CC:11:22:33)"),
            includeRawTraffic = false,
        )

        val maskedZip = store.exportZip(maskMacAddresses = true)
        assertNotNull(maskedZip)
        ZipFile(maskedZip!!).use { zip ->
            val entry = zip.getEntry("obd-2026-12-21.log")
            assertNotNull(entry)
            val content = zip.getInputStream(entry).bufferedReader().readText()
            assertFalse(content.contains("AA:BB:CC:11:22:33"))
            assertTrue(content.contains("XX:XX:XX:XX:XX:XX"))
        }

        val unmaskedZip = store.exportZip(maskMacAddresses = false)
        assertNotNull(unmaskedZip)
        ZipFile(unmaskedZip!!).use { zip ->
            val entry = zip.getEntry("obd-2026-12-21.log")
            assertNotNull(entry)
            val content = zip.getInputStream(entry).bufferedReader().readText()
            assertTrue(content.contains("AA:BB:CC:11:22:33"))
        }
    }

    @Test
    fun `clear removes all log files and resets stats`() {
        val ts = millisForDate(2026, 12, 21)
        val store = createStore(clockMillis = { ts })

        store.write(ObdLogEntry(ts, Direction.INFO, "Session started"), includeRawTraffic = false)
        assertEquals(1, store.stats().fileCount)
        assertTrue(store.stats().totalBytes > 0L)

        store.clear()

        assertEquals(LogStoreStats(fileCount = 0, totalBytes = 0L), store.stats())
        assertNull(store.exportZip(maskMacAddresses = true))
    }
}
