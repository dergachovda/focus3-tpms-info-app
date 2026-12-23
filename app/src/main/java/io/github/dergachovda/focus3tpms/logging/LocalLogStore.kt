package io.github.dergachovda.focus3tpms.logging

import io.github.dergachovda.focus3tpms.config.AppConfig
import io.github.dergachovda.focus3tpms.domain.ObdLogEntry
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class LogStoreStats(
    val fileCount: Int = 0,
    val totalBytes: Long = 0L,
)

interface LocalLogStore {
    fun write(entry: ObdLogEntry, includeRawTraffic: Boolean)
    fun pruneExpired(retentionDays: Int)
    fun stats(): LogStoreStats
    fun clear()
    fun exportZip(maskMacAddresses: Boolean): File?
}

object NoOpLocalLogStore : LocalLogStore {
    override fun write(entry: ObdLogEntry, includeRawTraffic: Boolean) = Unit
    override fun pruneExpired(retentionDays: Int) = Unit
    override fun stats(): LogStoreStats = LogStoreStats()
    override fun clear() = Unit
    override fun exportZip(maskMacAddresses: Boolean): File? = null
}

class RotatingFileLogStore(
    private val logDir: File,
    private val exportDir: File,
    private val clock: () -> Long = System::currentTimeMillis,
    private val maxFileBytes: Long = DEFAULT_MAX_FILE_BYTES,
    private val maxTotalBytes: Long = DEFAULT_MAX_TOTAL_BYTES,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) : LocalLogStore {

    private val lock = Any()
    private val lineTimestampFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSXXX").withZone(zoneId)
    private val exportTimestampFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(zoneId)

    override fun write(entry: ObdLogEntry, includeRawTraffic: Boolean) {
        if (!includeRawTraffic &&
            entry.direction != ObdLogEntry.Direction.INFO &&
            entry.direction != ObdLogEntry.Direction.ERROR
        ) {
            return
        }

        val instant = Instant.ofEpochMilli(entry.timestampMillis)
        val date = LocalDate.ofInstant(instant, zoneId)
        val sanitizedPayload = entry.payload
            .replace('\r', ' ')
            .replace('\n', ' ')
            .trimEnd()
        val line = "${lineTimestampFormatter.format(instant)} ${entry.direction.name.padEnd(5)} $sanitizedPayload\n"
        val lineBytes = line.toByteArray(Charsets.UTF_8)

        synchronized(lock) {
            if (!logDir.exists()) {
                logDir.mkdirs()
            }
            val targetFile = resolveTargetFile(date, lineBytes.size.toLong())
            FileOutputStream(targetFile, true).use { fos ->
                fos.write(lineBytes)
            }
            enforceTotalSizeCap()
        }
    }

    override fun pruneExpired(retentionDays: Int) {
        val safeDays = retentionDays.coerceAtLeast(1)
        val cutoffDate = LocalDate.ofInstant(Instant.ofEpochMilli(clock()), zoneId)
            .minusDays(safeDays.toLong())

        synchronized(lock) {
            listLogFiles().forEach { parsed ->
                if (parsed.date.isBefore(cutoffDate)) {
                    parsed.file.delete()
                }
            }
        }
    }

    override fun stats(): LogStoreStats {
        synchronized(lock) {
            val files = listLogFiles()
            val totalBytes = files.sumOf { it.file.length() }
            return LogStoreStats(
                fileCount = files.size,
                totalBytes = totalBytes,
            )
        }
    }

    override fun clear() {
        synchronized(lock) {
            listLogFiles().forEach { it.file.delete() }
            exportDir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".zip") }
                ?.forEach { it.delete() }
        }
    }

    override fun exportZip(maskMacAddresses: Boolean): File? {
        synchronized(lock) {
            val files = listLogFiles()
            if (files.isEmpty()) return null

            if (!exportDir.exists()) {
                exportDir.mkdirs()
            }
            exportDir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".zip") }
                ?.forEach { it.delete() }

            val stamp = exportTimestampFormatter.format(Instant.ofEpochMilli(clock()))
            val zipFile = File(exportDir, "focus3-tpms-logs-$stamp.zip")

            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                files.forEach { parsed ->
                    zos.putNextEntry(ZipEntry(parsed.file.name))
                    if (maskMacAddresses) {
                        val masked = MAC_ADDRESS_REGEX.replace(
                            parsed.file.readText(Charsets.UTF_8),
                            MASKED_MAC,
                        )
                        zos.write(masked.toByteArray(Charsets.UTF_8))
                    } else {
                        parsed.file.inputStream().use { input ->
                            input.copyTo(zos)
                        }
                    }
                    zos.closeEntry()
                }
            }
            return zipFile
        }
    }

    private fun resolveTargetFile(date: LocalDate, incomingBytes: Long): File {
        val dateStr = date.toString()
        val sameDayFiles = listLogFiles()
            .filter { it.date == date }
            .sortedBy { it.sequence }

        if (sameDayFiles.isEmpty()) {
            return File(logDir, "obd-$dateStr.log")
        }

        val latest = sameDayFiles.last()
        return if (latest.file.length() > 0L && latest.file.length() + incomingBytes > maxFileBytes) {
            val nextSeq = latest.sequence + 1
            File(logDir, "obd-$dateStr.$nextSeq.log")
        } else {
            latest.file
        }
    }

    private fun enforceTotalSizeCap() {
        val files = listLogFiles().toMutableList()
        var totalBytes = files.sumOf { it.file.length() }
        while (totalBytes > maxTotalBytes && files.size > 1) {
            val oldest = files.removeAt(0)
            val len = oldest.file.length()
            if (oldest.file.delete()) {
                totalBytes -= len
            }
        }
    }

    private fun listLogFiles(): List<ParsedLogFile> {
        val rawFiles = logDir.listFiles() ?: return emptyList()
        return rawFiles
            .asSequence()
            .filter { it.isFile }
            .mapNotNull { file ->
                val match = LOG_FILE_REGEX.matchEntire(file.name) ?: return@mapNotNull null
                val date = runCatching { LocalDate.parse(match.groupValues[1]) }.getOrNull()
                    ?: return@mapNotNull null
                val sequence = match.groupValues[2].toIntOrNull() ?: 0
                ParsedLogFile(file = file, date = date, sequence = sequence)
            }
            .sortedWith(compareBy<ParsedLogFile> { it.date }.thenBy { it.sequence })
            .toList()
    }

    private data class ParsedLogFile(
        val file: File,
        val date: LocalDate,
        val sequence: Int,
    )

    companion object {
        val DEFAULT_MAX_FILE_BYTES: Long get() = AppConfig.logging.maxFileBytes
        val DEFAULT_MAX_TOTAL_BYTES: Long get() = AppConfig.logging.maxTotalBytes

        private val LOG_FILE_REGEX = Regex("""^obd-(\d{4}-\d{2}-\d{2})(?:\.(\d+))?\.log$""")
        private val MAC_ADDRESS_REGEX = Regex("""([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}""")
        private const val MASKED_MAC = "XX:XX:XX:XX:XX:XX"
    }
}
