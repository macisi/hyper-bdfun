package com.aritxonly.bdfun.core.domain.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePolicyTest {
    private fun release(version: String, apk: Boolean = true, prerelease: Boolean = false) = UpdateRelease(
        version = requireNotNull(AppVersion.parse(version)),
        notes = "- note",
        page = "https://github.com/macisi/hyper-bdfun/releases/tag/v$version",
        apk = if (apk) "https://github.com/macisi/hyper-bdfun/releases/download/v$version/app.apk" else null,
        prerelease = prerelease,
    )

    @Test fun multiVersionSkipForcesUpgradeWhenCurrentBelowMinimum() {
        val catalog = UpdateCatalog(
            releases = listOf(release("2.6.1"), release("2.6.0"), release("2.5.0")),
            policy = UpdatePolicy(minSupportedVersion = AppVersion.parse("2.6.0"), forceUpdateMessage = "请升级"),
        )
        val eval = evaluateUpdate(catalog, requireNotNull(AppVersion.parse("2.5.0")))
        assertTrue(eval.forced)
        assertEquals("2.6.1", eval.release?.version?.name)
        assertEquals("请升级", eval.forceMessage)
    }

    @Test fun versionAtOrAboveMinimumOnlyGetsOptionalUpdate() {
        val catalog = UpdateCatalog(
            releases = listOf(release("2.6.1"), release("2.6.0")),
            policy = UpdatePolicy(minSupportedVersion = AppVersion.parse("2.6.0")),
        )
        val eval = evaluateUpdate(catalog, requireNotNull(AppVersion.parse("2.6.0")))
        assertFalse(eval.forced)
        assertEquals("2.6.1", eval.release?.version?.name)
    }

    @Test fun misconfiguredMinimumAboveAllPublishedReleasesDoesNotSelfBrick() {
        val catalog = UpdateCatalog(
            releases = listOf(release("2.6.1")),
            policy = UpdatePolicy(minSupportedVersion = AppVersion.parse("3.0.0")),
        )
        val eval = evaluateUpdate(catalog, requireNotNull(AppVersion.parse("2.6.0")))
        assertFalse(eval.forced)
        assertNotNull(eval.release)
    }

    @Test fun previewBuildBelowStableMinimumIsForcedToStable() {
        val catalog = UpdateCatalog(
            releases = listOf(release("2.6.2"), release("preview-5.0", prerelease = true)),
            policy = UpdatePolicy(minSupportedVersion = AppVersion.parse("2.6.0")),
        )
        val eval = evaluateUpdate(catalog, requireNotNull(AppVersion.parse("preview-5.0")))
        assertTrue(eval.forced)
        assertEquals("2.6.2", eval.release?.version?.name)
        assertNull(evaluateUpdate(UpdateCatalog(emptyList()), requireNotNull(AppVersion.parse("2.6.2"))).release)
    }
}
