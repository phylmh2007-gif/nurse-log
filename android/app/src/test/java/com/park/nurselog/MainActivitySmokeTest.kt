package com.park.nurselog

import android.webkit.WebView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** MainActivity가 WebView 화면을 띄우고 내장 웹앱 주소를 부르며 NurseNative 브리지를 단다. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivitySmokeTest {

    @Test
    fun launchesWebViewWithBundledWebAppAndBridge() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val webView = activity.findViewById<WebView>(R.id.webView)
        assertNotNull(webView)
        val shadow = shadowOf(webView)
        assertEquals(
            "https://appassets.androidplatform.net/assets/www/index.html",
            shadow.lastLoadedUrl
        )
        val bridge = shadow.getJavascriptInterface("NurseNative")
        assertNotNull("window.NurseNative 브리지가 붙지 않음", bridge)
        assertEquals(NativeBridge::class.java, bridge.javaClass)
        controller.destroy()
    }
}
