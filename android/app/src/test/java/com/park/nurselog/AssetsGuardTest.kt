package com.park.nurselog

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 앱 안에 내장된 웹 자산(www)이 v1.0.3 브리지 규약과 같은지, 명단 같은 개인 자료가 없는지 지킨다. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AssetsGuardTest {

    private val app: Application get() = ApplicationProvider.getApplicationContext()

    @Test
    fun webAssetsBundled() {
        val list = app.assets.list("www")?.toSet() ?: emptySet()
        for (name in listOf("index.html", "hwpx.js", "manifest.json", "sw.js", "icon-192.png", "icon-512.png", "icon-maskable-512.png")) {
            assertTrue("assets/www/$name 없음", list.contains(name))
        }
        val fonts = app.assets.list("www/fonts")?.toSet() ?: emptySet()
        assertEquals(setOf("Pretendard-Regular.woff2", "Pretendard-Medium.woff2", "Pretendard-SemiBold.woff2", "Pretendard-Bold.woff2"), fonts)
    }

    @Test
    fun indexHtmlHasBridgeHooksAndVersion103() {
        val html = app.assets.open("www/index.html").bufferedReader(Charsets.UTF_8).use { it.readText() }
        assertEquals("1.0.3", Regex("<meta name=\"app-version\" content=\"([^\"]+)\">").find(html)?.groupValues?.get(1))
        assertTrue(html.contains("var APP_VERSION = '1.0.3';"))
        for (hook in listOf(
            "window.NurseNative && typeof window.NurseNative.startSpeech === 'function'",
            "NurseNative.saveHwpx",
            "NurseNative.shareHwpx",
            "NurseNative.saveFile",
            "NurseNative.startSpeech",
            "NurseNative.stopSpeech",
            "NurseNative.abortSpeech",
            "window.__nurseSpeechEvent",
            "window.handleAndroidBack",
            "한글 파일(.hwpx) 카톡으로 보내기",
            "저장 완료 (내 파일 → 다운로드)"
        )) {
            assertTrue("index.html에 $hook 없음", html.contains(hook))
        }
    }

    @Test
    fun swCacheVersionMatchesApp() {
        val sw = app.assets.open("www/sw.js").bufferedReader(Charsets.UTF_8).use { it.readText() }
        assertTrue(sw.contains("nurse-log-v1.0.3"))
    }

    @Test
    fun noRosterOrBackupDataInAssets() {
        val outer = app.assets.list("www")?.toList() ?: emptyList()
        assertEquals("assets/www 에는 manifest.json 말고 다른 json 금지", listOf("manifest.json"), outer.filter { it.endsWith(".json") })
        val all = outer + (app.assets.list("www/fonts")?.map { "fonts/$it" } ?: emptyList())
        assertFalse(all.any { it.contains("명단") || it.contains("roster") || it.contains("백업") || it.contains("backup") })
    }
}
