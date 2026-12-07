package com.muteify.app.data.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A published version of Muteify with its signed APK. */
data class Release(
    val version: String,
    val versionCode: Int,
    val notes: List<String>,
    val pageUrl: String,
    val apkUrl: String,
    val apkSize: Long,
    /** URL of the `.sha256` file published next to the APK, if any. */
    val checksumUrl: String?,
)

/** The fields of GitHub's `releases/latest` response that the updater reads. */
@Serializable
internal data class GitHubRelease(
    @SerialName("tag_name") val tagName: String,
    val body: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAsset> = emptyList(),
)

@Serializable
internal data class GitHubAsset(
    val name: String,
    @SerialName("browser_download_url") val downloadUrl: String,
    val size: Long = 0,
)

/**
 * The release as the app can use it, or null when it is a draft or pre-release, its tag
 * is not a version, or its APK is not attached yet (the build runs after the release is
 * created).
 */
internal fun GitHubRelease.toRelease(): Release? {
    if (draft || prerelease) return null
    val code = versionCodeOf(tagName) ?: return null
    val apk = assets.firstOrNull { it.name.endsWith(".apk") } ?: return null
    return Release(
        version = tagName.removePrefix("v"),
        versionCode = code,
        notes = releaseNotes(body.orEmpty()),
        pageUrl = htmlUrl,
        apkUrl = apk.downloadUrl,
        apkSize = apk.size,
        checksumUrl = assets.firstOrNull { it.name == apk.name + ".sha256" }?.downloadUrl,
    )
}

private val Version = Regex("""^v?(\d{1,2})\.(\d{1,2})\.(\d{1,2})$""")

/** "v1.2.3" becomes 10203, the versionCode the release workflow builds it with. */
internal fun versionCodeOf(tag: String): Int? {
    val (major, minor, patch) = Version.find(tag.trim())?.destructured ?: return null
    return major.toInt() * 10_000 + minor.toInt() * 100 + patch.toInt()
}

private val MarkdownLink = Regex("""\[([^\]]*)]\([^)]*\)""")
private val CommitRef = Regex("""\s*\(\s*[0-9a-f]{7,40}\s*\)""")

/**
 * The bullet points of a changelog written by Release Please, as plain text: links keep
 * their label, commit hashes go away.
 */
internal fun releaseNotes(markdown: String): List<String> =
    markdown.lineSequence()
        .map { it.trim() }
        .filter { it.startsWith("* ") || it.startsWith("- ") }
        .map { line ->
            line.drop(2)
                .replace(MarkdownLink, "$1")
                .replace(CommitRef, "")
                .replace("**", "")
                .trim()
        }
        .filter { it.isNotEmpty() }
        .toList()

/** Hex SHA-256 from a `sha256sum` line such as "ab12…  Muteify-1.2.3.apk". */
internal fun parseChecksum(text: String): String? =
    text.trim().split(Regex("""\s+""")).firstOrNull()?.lowercase()?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }
