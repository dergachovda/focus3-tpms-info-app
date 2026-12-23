package io.github.dergachovda.focus3tpms.update

import java.io.File
import java.security.MessageDigest
import java.util.Locale

object Sha256Verifier {
    private val SHA256_LINE_REGEX = Regex("""^([0-9a-fA-F]{64})\s+[*]?(.+)$""")

    fun parseSha256Sums(content: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val match = SHA256_LINE_REGEX.matchEntire(line) ?: continue
            val hash = match.groupValues[1].lowercase(Locale.US)
            val fileName = match.groupValues[2].trim().substringAfterLast('/')
            if (fileName.isNotEmpty()) {
                result[fileName] = hash
            }
        }
        return result
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString(separator = "") { byte ->
            "%02x".format(Locale.US, byte.toInt() and 0xFF)
        }
    }

    fun verifyFile(
        file: File,
        sha256SumsContent: String,
        expectedFileName: String,
    ): Boolean {
        if (!file.isFile) return false
        val sums = parseSha256Sums(sha256SumsContent)
        val expectedHash = sums[expectedFileName] ?: return false
        val actualHash = computeSha256(file)
        return actualHash.equals(expectedHash, ignoreCase = true)
    }
}
