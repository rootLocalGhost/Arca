package com.arca.expressive.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzyMatcherTest {

    @Test
    fun `blank and whitespace queries match everything with baseline score`() {
        val emptyRes = FuzzyMatcher.scoreMatch("", "report.pdf", "/storage/emulated/0/Documents/report.pdf")
        val spaceRes = FuzzyMatcher.scoreMatch("   \t  ", "notes.txt", "/storage/emulated/0/notes.txt")

        assertTrue(emptyRes.matched)
        assertEquals(1, emptyRes.score)
        assertTrue(spaceRes.matched)
        assertEquals(1, spaceRes.score)
    }

    @Test
    fun `ranking orders exact name over stem over prefix over substring over typo over path match`() {
        val exactName = FuzzyMatcher.scoreMatch("report.pdf", "report.pdf", "/tmp/report.pdf")
        val exactStem = FuzzyMatcher.scoreMatch("report", "report.pdf", "/tmp/report.pdf")
        val prefix = FuzzyMatcher.scoreMatch("report", "report_2025.pdf", "/tmp/report_2025.pdf")
        val substring = FuzzyMatcher.scoreMatch("report", "annual_report_2025.pdf", "/tmp/annual_report_2025.pdf")
        val typo = FuzzyMatcher.scoreMatch("reprot", "report.pdf", "/tmp/report.pdf")
        val pathOnly = FuzzyMatcher.scoreMatch("report", "summary.pdf", "/storage/emulated/0/report/summary.pdf")

        assertTrue(exactName.matched)
        assertTrue(exactStem.matched)
        assertTrue(prefix.matched)
        assertTrue(substring.matched)
        assertTrue(typo.matched)
        assertTrue(pathOnly.matched)

        assertTrue("exactName (${exactName.score}) > exactStem (${exactStem.score})", exactName.score > exactStem.score)
        assertTrue("exactStem (${exactStem.score}) > prefix (${prefix.score})", exactStem.score > prefix.score)
        assertTrue("prefix (${prefix.score}) > substring (${substring.score})", prefix.score > substring.score)
        assertTrue("substring (${substring.score}) > typo (${typo.score})", substring.score > typo.score)
        assertTrue("typo (${typo.score}) > pathOnly (${pathOnly.score})", typo.score > pathOnly.score)
    }

    @Test
    fun `typo tolerance matches transpositions deletions insertions and sliding windows in filenames`() {
        val cases = listOf(
            Triple("reprot", "report.pdf", "/docs/report.pdf"),
            Triple("documnt", "document.docx", "/docs/document.docx"),
            Triple("invocie", "my_2025_invoice_final.pdf", "/docs/my_2025_invoice_final.pdf"),
            Triple("archvier", "archiver_backup.zip", "/downloads/archiver_backup.zip"),
            Triple("conifg", "app_config_prod.json", "/code/app_config_prod.json")
        )

        for ((query, name, path) in cases) {
            val res = FuzzyMatcher.scoreMatch(query, name, path)
            assertTrue("Expected '$query' to match '$name'", res.matched)
            assertTrue("Expected positive score for '$query' vs '$name'", res.score > 0)
        }
    }

    @Test
    fun `short tokens of two chars or fewer do not allow fuzzy edit typos`() {
        val mismatch = FuzzyMatcher.scoreMatch("az", "ab.txt", "/tmp/ab.txt")
        assertFalse(mismatch.matched)
        assertEquals(0, mismatch.score)

        val exactPrefix = FuzzyMatcher.scoreMatch("ab", "ab_notes.txt", "/tmp/ab_notes.txt")
        assertTrue(exactPrefix.matched)
    }

    @Test
    fun `full path and path segment queries match including typos and windows separators`() {
        val directSegment = FuzzyMatcher.scoreMatch(
            query = "proj/arca/readm",
            candidateName = "README.md",
            candidatePath = "/storage/emulated/0/Projects/Arca/README.md"
        )
        assertTrue(directSegment.matched)
        assertTrue(directSegment.score >= 1_000)

        val typoInPathSegment = FuzzyMatcher.scoreMatch(
            query = "projcts/arca/readm",
            candidateName = "README.md",
            candidatePath = "/storage/emulated/0/Projects/Arca/README.md"
        )
        assertTrue(typoInPathSegment.matched)
        assertTrue(typoInPathSegment.score >= 1_000)

        val windowsSlashes = FuzzyMatcher.scoreMatch(
            query = "proj\\arca\\readm",
            candidateName = "README.md",
            candidatePath = "C:\\Users\\GHOST\\Projects\\Arca\\README.md"
        )
        assertTrue(windowsSlashes.matched)

        val typoInFolderOnly = FuzzyMatcher.scoreMatch(
            query = "documnts",
            candidateName = "budget.xlsx",
            candidatePath = "/storage/emulated/0/Documents/budget.xlsx"
        )
        assertTrue(typoInFolderOnly.matched)
    }

    @Test
    fun `wildcard glob patterns match filenames and paths`() {
        val extGlob = FuzzyMatcher.scoreMatch("*.pdf", "tax_2025.pdf", "/docs/tax_2025.pdf")
        val singleCharGlob = FuzzyMatcher.scoreMatch("rep?rt.*", "report.docx", "/docs/report.docx")
        val pathGlob = FuzzyMatcher.scoreMatch("projects/*/readme.*", "README.md", "/storage/Projects/Arca/README.md")
        val suffixGlob = FuzzyMatcher.scoreMatch("arca/readme.*", "README.md", "/storage/Projects/Arca/README.md")
        val leadingWildcardGlob = FuzzyMatcher.scoreMatch("*/Projects/Arca/README.md", "README.md", "/storage/Projects/Arca/README.md")
        val nonMatchGlob = FuzzyMatcher.scoreMatch("*.png", "report.pdf", "/docs/report.pdf")

        assertTrue(extGlob.matched)
        assertTrue(singleCharGlob.matched)
        assertTrue(pathGlob.matched)
        assertTrue(suffixGlob.matched)
        assertTrue(leadingWildcardGlob.matched)
        assertFalse(nonMatchGlob.matched)
        assertTrue("Name wildcard should outscore path wildcard", extGlob.score > pathGlob.score)
    }

    @Test
    fun `wildcard path matching enforces segment boundaries`() {
        val partialSegmentPrefix = FuzzyMatcher.scoreMatch("foo/bar*", "bar.txt", "/xfoo/bar.txt")
        val wildcardExtPrefixMiss = FuzzyMatcher.scoreMatch("foo/*.txt", "bar.txt", "/xfoo/bar.txt")
        val exactSegmentGlob = FuzzyMatcher.scoreMatch("foo/bar*", "bar.txt", "/root/foo/bar.txt")
        val nonWildcardFuzzyPath = FuzzyMatcher.scoreMatch("my_proj/readm", "README.md", "/storage/my_projects/README.md")

        assertFalse("foo/bar* must NOT match /xfoo/bar.txt across partial segment boundary", partialSegmentPrefix.matched)
        assertEquals(0, partialSegmentPrefix.score)
        assertFalse("foo/*.txt must NOT match /xfoo/bar.txt across partial segment boundary", wildcardExtPrefixMiss.matched)
        assertTrue("foo/bar* must match /root/foo/bar.txt", exactSegmentGlob.matched)
        assertTrue("Non-wildcard partial path query my_proj/readm should still match /storage/my_projects/README.md", nonWildcardFuzzyPath.matched)
    }

    @Test
    fun `ordered subsequence matches camelCase abbreviations and scores below exact prefix`() {
        val subseq = FuzzyMatcher.scoreMatch("bvm", "BrowserViewModel.kt", "/app/ui/viewmodel/BrowserViewModel.kt")
        val prefix = FuzzyMatcher.scoreMatch("bro", "BrowserViewModel.kt", "/app/ui/viewmodel/BrowserViewModel.kt")

        assertTrue(subseq.matched)
        assertTrue(prefix.matched)
        assertTrue("Prefix (${prefix.score}) should outrank subsequence (${subseq.score})", prefix.score > subseq.score)
    }

    @Test
    fun `multi-token queries require every token to match across name or path`() {
        val bothMatch = FuzzyMatcher.scoreMatch(
            query = "arca readm",
            candidateName = "README.md",
            candidatePath = "/Projects/Arca/README.md"
        )
        val oneMissing = FuzzyMatcher.scoreMatch(
            query = "arca missingtoken",
            candidateName = "README.md",
            candidatePath = "/Projects/Arca/README.md"
        )

        assertTrue(bothMatch.matched)
        assertFalse(oneMissing.matched)
        assertEquals(0, oneMissing.score)
    }

    @Test
    fun `completely unrelated queries are rejected`() {
        val cases = listOf(
            Triple("zzzzqqqq", "report.pdf", "/storage/emulated/0/Documents/report.pdf"),
            Triple("kotlin", "photo_vacation.jpg", "/storage/emulated/0/DCIM/Camera/photo_vacation.jpg"),
            Triple("alpha/beta/gamma", "gamma.txt", "/storage/emulated/0/other/delta/gamma.txt")
        )

        for ((query, name, path) in cases) {
            val res = FuzzyMatcher.scoreMatch(query, name, path)
            assertFalse("Expected '$query' NOT to match '$path'", res.matched)
            assertEquals(0, res.score)
        }
    }
}
