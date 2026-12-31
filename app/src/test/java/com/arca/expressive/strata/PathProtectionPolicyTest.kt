package com.arca.expressive.strata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PathProtectionPolicyTest {

    @Test
    fun `critical folders and their descendants are protected`() {
        val primaryRoot = "/storage/emulated/0"
        for (folder in PathProtectionPolicy.CRITICAL_FOLDER_NAMES) {
            val folderPath = "$primaryRoot/$folder"
            val childPath = "$folderPath/nested/item.bin"
            assertTrue("Expected $folderPath to be protected", PathProtectionPolicy.isProtected(folderPath, primaryRoot = primaryRoot))
            assertTrue("Expected $childPath to be protected", PathProtectionPolicy.isProtected(childPath, primaryRoot = primaryRoot))
        }

        // Also protected via standard Android /storage/emulated/0 detection even when primaryRoot is omitted
        assertTrue(PathProtectionPolicy.isProtected("/storage/emulated/0/DCIM/Camera/IMG_001.jpg"))
        assertTrue(PathProtectionPolicy.isProtected("/storage/ABCD-1234/Documents/tax.pdf"))
        assertTrue(PathProtectionPolicy.isProtected("/data/local/tmp/.arca_trash/123_old.txt"))
    }

    @Test
    fun `system roots and primaryRoot itself are protected`() {
        val roots = listOf("/", "/system", "/vendor", "/data", "/storage", "/storage/emulated", "/storage/emulated/0")
        for (root in roots) {
            assertTrue("Expected system root $root to be protected", PathProtectionPolicy.isProtected(root))
        }
        assertTrue(PathProtectionPolicy.isProtected("/custom/root", primaryRoot = "/custom/root"))
    }

    @Test
    fun `prefix boundary safety prevents sibling directories from matching protected or excluded paths`() {
        assertFalse(
            "DCIM_Backup must NOT be treated as inside DCIM",
            PathProtectionPolicy.isOrDescendantOf("/storage/emulated/0/DCIM_Backup/a.jpg", "/storage/emulated/0/DCIM")
        )
        assertFalse(
            "DCIM_Backup must NOT be protected under primaryRoot",
            PathProtectionPolicy.isProtected("/storage/emulated/0/DCIM_Backup/a.jpg", primaryRoot = "/storage/emulated/0")
        )
        assertFalse(
            "User protected path must respect segment boundaries",
            PathProtectionPolicy.isProtected(
                path = "/storage/emulated/0/WorkArchive/old.zip",
                userProtectedPaths = setOf("/storage/emulated/0/Work")
            )
        )
        assertFalse(
            "User excluded path must respect segment boundaries",
            PathProtectionPolicy.isExcluded(
                path = "/storage/emulated/0/CacheBackup/file.tmp",
                excludedScanPaths = setOf("/storage/emulated/0/Cache")
            )
        )
    }

    @Test
    fun `windows backslashes and duplicate trailing slashes are normalized`() {
        assertEquals(
            "/storage/emulated/0/DCIM/Camera",
            PathProtectionPolicy.normalizePath("\\storage\\emulated\\\\0\\DCIM\\Camera\\")
        )
        assertTrue(
            PathProtectionPolicy.isProtected(
                path = "\\storage\\emulated\\0\\Documents\\contract.pdf",
                primaryRoot = "/storage/emulated/0"
            )
        )
        assertTrue(
            PathProtectionPolicy.isProtected(
                path = "C:\\Users\\GHOST\\KeepMe\\notes.txt",
                userProtectedPaths = setOf("C:/Users/GHOST/KeepMe")
            )
        )
        assertTrue(
            PathProtectionPolicy.isExcluded(
                path = "C:\\Temp\\SkipMe\\sub\\a.log",
                excludedScanPaths = setOf("C:/Temp/SkipMe")
            )
        )
    }

    @Test
    fun `personal documents and media extensions are recognized case-insensitively`() {
        val personal = listOf(
            "tax_return.PDF",
            "/Downloads/resume.docx",
            "budget.xlsx",
            "slides.pptx",
            "book.epub",
            "notes.md",
            "photo.jpg",
            "portrait.HEIC",
            "sensor.dng",
            "clip.mp4",
            "song.flac",
            "voice.m4a"
        )
        for (item in personal) {
            assertTrue("Expected $item to be recognized as personal", PathProtectionPolicy.isPersonalMediaOrDocument(item))
        }

        val nonPersonal = listOf(
            "debug.log",
            "temp.tmp",
            "installer.apk",
            "archive.zip",
            "README",
            ""
        )
        for (item in nonPersonal) {
            assertFalse("Expected $item NOT to be recognized as personal", PathProtectionPolicy.isPersonalMediaOrDocument(item))
        }
    }

    @Test
    fun `excluded paths always include arca trash and user excluded roots`() {
        assertTrue(PathProtectionPolicy.isExcluded("/tmp/storage/.arca_trash/item.tmp"))
        assertTrue(
            PathProtectionPolicy.isExcluded(
                path = "/storage/emulated/0/Games/assets/pack.pak",
                excludedScanPaths = setOf("/storage/emulated/0/Games")
            )
        )
        assertFalse(
            PathProtectionPolicy.isExcluded(
                path = "/storage/emulated/0/Download/installer.apk",
                excludedScanPaths = setOf("/storage/emulated/0/Games")
            )
        )
    }
}
