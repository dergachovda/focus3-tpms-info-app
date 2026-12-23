package io.github.dergachovda.focus3tpms.update

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Sha256VerifierTest {

    @Test
    fun parsesStandardAndBinarySha256SumsFormats() {
        val content = """
            e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855  focus3-tpms-v1.0.0-release.apk
            a591a6d40bf420404a011733cfb7b190d62c65bf0bcda32b57b277d9ad9f146e *./focus3-tpms-v1.0.0-debug.apk
        """.trimIndent()

        val parsed = Sha256Verifier.parseSha256Sums(content)

        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            parsed["focus3-tpms-v1.0.0-release.apk"],
        )
        assertEquals(
            "a591a6d40bf420404a011733cfb7b190d62c65bf0bcda32b57b277d9ad9f146e",
            parsed["focus3-tpms-v1.0.0-debug.apk"],
        )
    }

    @Test
    fun verifiesMatchingAndRejectsMismatchedFile() {
        val tempFile = Files.createTempFile("apk-test", ".apk").toFile()
        try {
            tempFile.writeText("hello focus3 tpms")
            val expectedHash = Sha256Verifier.computeSha256(tempFile)
            val sums = "$expectedHash  focus3-tpms-v1.1.0-release.apk\n"

            assertTrue(
                Sha256Verifier.verifyFile(
                    file = tempFile,
                    sha256SumsContent = sums,
                    expectedFileName = "focus3-tpms-v1.1.0-release.apk",
                ),
            )
            assertFalse(
                Sha256Verifier.verifyFile(
                    file = tempFile,
                    sha256SumsContent = sums,
                    expectedFileName = "other.apk",
                ),
            )
            assertFalse(
                Sha256Verifier.verifyFile(
                    file = tempFile,
                    sha256SumsContent = "${"0".repeat(64)}  focus3-tpms-v1.1.0-release.apk",
                    expectedFileName = "focus3-tpms-v1.1.0-release.apk",
                ),
            )
        } finally {
            tempFile.delete()
        }
    }
}
