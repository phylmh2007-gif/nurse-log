package com.park.nurselog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileExportsTest {

    @Test
    fun keepsKoreanHwpxName() {
        assertEquals("12월30일 양호일지.hwpx", FileExports.safeFileName("12월30일 양호일지.hwpx", FileExports.DEFAULT_HWPX))
        assertEquals("12월30일 양호일지(치과).hwpx", FileExports.safeFileName("12월30일 양호일지(치과).hwpx", FileExports.DEFAULT_HWPX))
        assertEquals("말로양호일지-백업-20261230.json", FileExports.safeFileName("말로양호일지-백업-20261230.json", "백업.json"))
    }

    @Test
    fun stripsPathTraversalAndSeparators() {
        val out = FileExports.safeFileName("../../etc/passwd", "양호일지.hwpx")
        assertFalse(out.contains("/"))
        assertFalse(out.contains("\\"))
        assertFalse(out.startsWith("."))
        val out2 = FileExports.safeFileName("a:b*c?\"d<e>f|g.hwpx", FileExports.DEFAULT_HWPX)
        for (ch in listOf(':', '*', '?', '"', '<', '>', '|')) assertFalse(out2.contains(ch))
    }

    @Test
    fun emptyOrBlankUsesFallback() {
        assertEquals(FileExports.DEFAULT_HWPX, FileExports.safeFileName(null, FileExports.DEFAULT_HWPX))
        assertEquals(FileExports.DEFAULT_HWPX, FileExports.safeFileName("", FileExports.DEFAULT_HWPX))
        assertEquals(FileExports.DEFAULT_HWPX, FileExports.safeFileName("   ..  ", FileExports.DEFAULT_HWPX))
    }

    @Test
    fun longNameKeepsExtensionWithin100() {
        val long = "가".repeat(200) + ".hwpx"
        val out = FileExports.safeFileName(long, FileExports.DEFAULT_HWPX)
        assertTrue(out.length <= 100)
        assertTrue(out.endsWith(".hwpx"))
    }
}
