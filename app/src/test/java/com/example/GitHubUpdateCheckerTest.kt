package com.example

import com.example.data.GitHubUpdateChecker
import com.example.model.UpdateCheckState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GitHubUpdateCheckerTest {

    @Test
    fun `normalizeRepositorySlug accepts valid slugs and GitHub URLs and rejects invalid input`() {
        assertEquals("octocat/guided-frame", GitHubUpdateChecker.normalizeRepositorySlug("octocat/guided-frame"))
        assertEquals(
            "octocat/guided-frame",
            GitHubUpdateChecker.normalizeRepositorySlug("https://github.com/octocat/guided-frame.git"),
        )
        assertNull(GitHubUpdateChecker.normalizeRepositorySlug(""))
        assertNull(GitHubUpdateChecker.normalizeRepositorySlug("not-a-repo"))
        assertNull(GitHubUpdateChecker.normalizeRepositorySlug("../evil/repo"))
        assertNull(GitHubUpdateChecker.normalizeRepositorySlug("owner/repo/extra"))
    }

    @Test
    fun `isNewerVersion compares semantic version tags accurately`() {
        assertTrue(GitHubUpdateChecker.isNewerVersion("v1.1.0", "1.0"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("v2.0", "1.9.9"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("1.0.1", "1.0"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("v1.0.0", "1.0"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("v0.9.5", "1.0"))
    }

    @Test
    fun `parseReleaseResponse detects newer release and rejects non-GitHub URLs`() {
        val validJson = """
            {
              "tag_name": "v1.2.0",
              "name": "Guided Frame 1.2.0",
              "body": "Added video mode and zoom slider.",
              "html_url": "https://github.com/octocat/guided-frame/releases/tag/v1.2.0",
              "published_at": "2026-12-24T00:00:00Z",
              "assets": [
                { "name": "guided-frame-v1.2.0.apk" }
              ]
            }
        """.trimIndent()

        val result = GitHubUpdateChecker.parseReleaseResponse(validJson, currentVersion = "1.0")
        assertTrue(result is UpdateCheckState.UpdateAvailable)
        val available = result as UpdateCheckState.UpdateAvailable
        assertEquals("v1.2.0", available.release.tagName)
        assertEquals("guided-frame-v1.2.0.apk", available.release.apkAssetName)

        val upToDate = GitHubUpdateChecker.parseReleaseResponse(validJson, currentVersion = "1.2.0")
        assertTrue(upToDate is UpdateCheckState.UpToDate)

        val spoofedJson = """
            {
              "tag_name": "v2.0.0",
              "html_url": "https://evil.example.com/fake.apk"
            }
        """.trimIndent()
        val rejected = GitHubUpdateChecker.parseReleaseResponse(spoofedJson, currentVersion = "1.0")
        assertTrue(rejected is UpdateCheckState.Error)
    }
}
