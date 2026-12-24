package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.model.GitHubRelease
import com.example.model.UpdateCheckState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks the GitHub Releases REST API for newer versions of the app and opens
 * verified GitHub release URLs in the user's browser via zero-permission ACTION_VIEW.
 */
object GitHubUpdateChecker {

    private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 8_000

    /**
     * Normalizes either "owner/repo" or "https://github.com/owner/repo" into a validated
     * "owner/repo" slug, or returns null if the input is not a valid GitHub repository slug.
     */
    fun normalizeRepositorySlug(rawInput: String): String? {
        val trimmed = rawInput.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .removeSuffix(".git")
            .trim('/')

        if (!REPO_SLUG_REGEX.matches(trimmed)) return null
        val parts = trimmed.split('/')
        if (parts.size != 2) return null
        if (parts[0] == "." || parts[0] == ".." || parts[1] == "." || parts[1] == "..") {
            return null
        }
        return trimmed
    }

    /**
     * Compares a remote release tag (e.g. "v1.2.0", "1.2.1-beta") against the installed
     * app versionName (e.g. "1.0", "1.2.0"). Returns true only when remote is strictly newer.
     */
    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = parseNumericVersionParts(remoteTag)
        val currentParts = parseNumericVersionParts(currentVersion)
        if (remoteParts.isEmpty() || currentParts.isEmpty()) return false

        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val remoteVal = remoteParts.getOrElse(i) { 0 }
            val currentVal = currentParts.getOrElse(i) { 0 }
            if (remoteVal != currentVal) {
                return remoteVal > currentVal
            }
        }
        return false
    }

    private fun parseNumericVersionParts(version: String): List<Int> {
        val cleaned = version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        if (cleaned.isBlank()) return emptyList()
        return cleaned.split('.').mapNotNull { segment ->
            segment.takeWhile { it.isDigit() }.toIntOrNull()
        }
    }

    suspend fun fetchLatestRelease(
        repositoryInput: String,
        currentVersion: String,
    ): UpdateCheckState = withContext(Dispatchers.IO) {
        val repoSlug = normalizeRepositorySlug(repositoryInput)
            ?: return@withContext if (repositoryInput.isBlank()) {
                UpdateCheckState.NotConfigured
            } else {
                UpdateCheckState.Error("Invalid repository format. Use owner/repo.")
            }

        val apiUrl = URL("https://api.github.com/repos/$repoSlug/releases/latest")
        var connection: HttpURLConnection? = null
        try {
            connection = (apiUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "GuidedFrame-Android/$currentVersion")
            }

            val code = connection.responseCode
            when {
                code == HttpURLConnection.HTTP_OK -> {
                    val body = BufferedReader(InputStreamReader(connection.inputStream)).use {
                        it.readText()
                    }
                    parseReleaseResponse(body, currentVersion)
                }
                code == HttpURLConnection.HTTP_NOT_FOUND -> {
                    UpdateCheckState.Error("No published releases found for $repoSlug.")
                }
                code == 403 || code == 429 -> {
                    UpdateCheckState.Error("GitHub rate limit reached. Try again shortly.")
                }
                else -> {
                    UpdateCheckState.Error("GitHub returned HTTP $code.")
                }
            }
        } catch (e: Exception) {
            UpdateCheckState.Error(e.localizedMessage ?: "Unable to reach GitHub.")
        } finally {
            connection?.disconnect()
        }
    }

    internal fun parseReleaseResponse(
        jsonBody: String,
        currentVersion: String,
    ): UpdateCheckState {
        return runCatching {
            val json = JSONObject(jsonBody)
            val tagName = json.optString("tag_name").trim()
            val htmlUrl = json.optString("html_url").trim()
            if (tagName.isBlank() || !isVerifiedGitHubReleaseUrl(htmlUrl)) {
                return UpdateCheckState.Error("Invalid release metadata returned by GitHub.")
            }

            val title = json.optString("name").trim().ifBlank { tagName }
            val notes = json.optString("body").trim()
            val publishedAt = json.optString("published_at").trim()

            var apkName: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkName = name
                        break
                    }
                }
            }

            if (isNewerVersion(remoteTag = tagName, currentVersion = currentVersion)) {
                UpdateCheckState.UpdateAvailable(
                    release = GitHubRelease(
                        tagName = tagName,
                        title = title,
                        releaseNotes = notes,
                        htmlUrl = htmlUrl,
                        publishedAt = publishedAt,
                        apkAssetName = apkName,
                    ),
                    currentVersion = currentVersion,
                )
            } else {
                UpdateCheckState.UpToDate(currentVersion = currentVersion)
            }
        }.getOrElse {
            UpdateCheckState.Error("Unable to parse GitHub release response.")
        }
    }

    fun isVerifiedGitHubReleaseUrl(url: String): Boolean {
        val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        return parsed.scheme.equals("https", ignoreCase = true) &&
            parsed.host.equals("github.com", ignoreCase = true)
    }

    /**
     * Opens the verified GitHub release page in the user's default browser using
     * a zero-permission ACTION_VIEW intent.
     */
    fun openReleaseInBrowser(context: Context, release: GitHubRelease): Boolean {
        if (!isVerifiedGitHubReleaseUrl(release.htmlUrl)) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
