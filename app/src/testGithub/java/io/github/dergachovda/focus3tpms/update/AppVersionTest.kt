package io.github.dergachovda.focus3tpms.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {

    @Test
    fun parsesStableAndPreReleaseFormats() {
        val stable = AppVersion.parse("v1.2.3")
        assertNotNull(stable)
        assertEquals(1, stable!!.major)
        assertEquals(2, stable.minor)
        assertEquals(3, stable.patch)
        assertEquals(AppVersion.Stage.STABLE, stable.stage)
        assertFalse(stable.isPreRelease)

        val dev = AppVersion.parse("1.1.0dev4")
        assertNotNull(dev)
        assertEquals(AppVersion.Stage.DEV, dev!!.stage)
        assertEquals(4, dev.preReleaseNumber)
        assertTrue(dev.isPreRelease)

        val rc = AppVersion.parse("v1.1.0rc2")
        assertNotNull(rc)
        assertEquals(AppVersion.Stage.RC, rc!!.stage)
        assertEquals(2, rc.preReleaseNumber)
        assertTrue(rc.isPreRelease)

        val legacyBeta = AppVersion.parse("v0.1.0-beta.1")
        assertNotNull(legacyBeta)
        assertEquals(AppVersion.Stage.BETA, legacyBeta!!.stage)
        assertEquals(1, legacyBeta.preReleaseNumber)
    }

    @Test
    fun ordersPreReleasesAndStableVersionsCorrectly() {
        val ordered = listOf(
            "v1.0.0dev1",
            "v1.0.0dev2",
            "v1.0.0dev10",
            "v1.0.0rc1",
            "v1.0.0rc2",
            "v1.0.0",
            "v1.1.0dev1",
            "v1.1.0rc1",
            "v1.1.0",
        ).map { requireNotNull(AppVersion.parse(it)) }

        for (i in 0 until ordered.lastIndex) {
            assertTrue(
                "Expected ${ordered[i]} < ${ordered[i + 1]}",
                ordered[i] < ordered[i + 1],
            )
        }
    }

    @Test
    fun returnsNullForInvalidVersions() {
        assertNull(AppVersion.parse(""))
        assertNull(AppVersion.parse("v1.2"))
        assertNull(AppVersion.parse("latest"))
        assertNull(AppVersion.parse("v1.2.3dev"))
    }
}
