package com.park.nurselog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 웹앱이 부르는 window.NurseNative 메서드 이름·인자·반환값이 그대로 있는지 지킨다. */
class BridgeContractTest {

    private val iface = NativeBridge::class.java.methods
        .filter { it.isAnnotationPresent(android.webkit.JavascriptInterface::class.java) }
        .associateBy { it.name }

    @Test
    fun exposesExpectedJavascriptInterfaceMethods() {
        assertEquals(
            setOf("startSpeech", "stopSpeech", "abortSpeech", "shareHwpx", "saveHwpx", "saveFile", "appVersion"),
            iface.keys
        )
    }

    @Test
    fun speechSignatures() {
        assertEquals(Boolean::class.javaPrimitiveType, iface["startSpeech"]!!.returnType)
        assertEquals(0, iface["startSpeech"]!!.parameterTypes.size)
        assertEquals(Void.TYPE, iface["stopSpeech"]!!.returnType)
        assertEquals(0, iface["stopSpeech"]!!.parameterTypes.size)
        assertEquals(Void.TYPE, iface["abortSpeech"]!!.returnType)
    }

    @Test
    fun fileSignatures() {
        assertEquals(String::class.java, iface["shareHwpx"]!!.returnType)
        assertEquals(listOf(String::class.java, String::class.java), iface["shareHwpx"]!!.parameterTypes.toList())
        assertEquals(String::class.java, iface["saveHwpx"]!!.returnType)
        assertEquals(listOf(String::class.java, String::class.java), iface["saveHwpx"]!!.parameterTypes.toList())
        assertEquals(String::class.java, iface["saveFile"]!!.returnType)
        assertEquals(listOf(String::class.java, String::class.java, String::class.java), iface["saveFile"]!!.parameterTypes.toList())
        assertTrue(iface.containsKey("appVersion"))
    }
}
