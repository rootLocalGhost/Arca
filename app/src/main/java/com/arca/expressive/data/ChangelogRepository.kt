package com.arca.expressive.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ChangelogSection(
    val title: String,
    val items: List<ChangelogBullet>
)

data class ChangelogBullet(
    val title: String?,
    val body: String
)

data class ChangelogRelease(
    val version: String,
    val date: String,
    val sections: List<ChangelogSection>
)

object ChangelogParser {
    private val releaseHeaderRegex = Regex("""^##\s+\[([^\]]+)](?:\s*-\s*(.+))?$""")
    private val sectionHeaderRegex = Regex("""^###\s+(.+)$""")
    private val boldPrefixRegex = Regex("""^\*\*([^*]+)\*\*:\s*(.+)$""")

    suspend fun loadFromAssets(context: Context, assetName: String = "CHANGELOG.md"): List<ChangelogRelease> =
        withContext(Dispatchers.IO) {
            val raw = runCatching {
                context.assets.open(assetName).bufferedReader().use { it.readText() }
            }.getOrNull() ?: return@withContext emptyList()
            parse(raw)
        }

    fun parse(markdown: String): List<ChangelogRelease> {
        val releases = mutableListOf<ChangelogRelease>()
        var currentVersion: String? = null
        var currentDate = ""
        var currentSections = mutableListOf<ChangelogSection>()
        var currentSectionTitle: String? = null
        var currentBullets = mutableListOf<ChangelogBullet>()

        fun flushSection() {
            val title = currentSectionTitle
            if (title != null && currentBullets.isNotEmpty()) {
                currentSections.add(ChangelogSection(title, currentBullets.toList()))
            }
            currentSectionTitle = null
            currentBullets = mutableListOf()
        }

        fun flushRelease() {
            flushSection()
            val version = currentVersion
            if (version != null && currentSections.isNotEmpty()) {
                releases.add(ChangelogRelease(version, currentDate, currentSections.toList()))
            }
            currentVersion = null
            currentDate = ""
            currentSections = mutableListOf()
        }

        for (rawLine in markdown.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            val relMatch = releaseHeaderRegex.matchEntire(line)
            if (relMatch != null) {
                flushRelease()
                currentVersion = relMatch.groupValues[1].trim()
                currentDate = relMatch.groupValues.getOrNull(2)?.trim().orEmpty()
                continue
            }

            if (currentVersion == null) continue

            val secMatch = sectionHeaderRegex.matchEntire(line)
            if (secMatch != null) {
                flushSection()
                currentSectionTitle = secMatch.groupValues[1].trim()
                continue
            }

            if (line.startsWith("- ") || line.startsWith("* ")) {
                val content = line.substring(2).trim()
                val boldMatch = boldPrefixRegex.matchEntire(content)
                if (boldMatch != null) {
                    currentBullets.add(
                        ChangelogBullet(
                            title = stripInlineMarkdown(boldMatch.groupValues[1]),
                            body = stripInlineMarkdown(boldMatch.groupValues[2])
                        )
                    )
                } else {
                    currentBullets.add(
                        ChangelogBullet(
                            title = null,
                            body = stripInlineMarkdown(content)
                        )
                    )
                }
            }
        }

        flushRelease()
        return releases
    }

    private fun stripInlineMarkdown(text: String): String =
        text
            .replace("`", "")
            .replace("**", "")
            .replace(Regex("""\[([^\]]+)]\([^)]+\)"""), "$1")
            .trim()
}
