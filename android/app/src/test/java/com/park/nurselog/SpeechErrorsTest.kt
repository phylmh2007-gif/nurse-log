package com.park.nurselog

import android.speech.SpeechRecognizer
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechErrorsTest {

    @Test
    fun silenceErrorsRestartQuietly() {
        assertEquals(SpeechErrors.SILENT, SpeechErrors.codeFor(SpeechRecognizer.ERROR_NO_MATCH))
        assertEquals(SpeechErrors.SILENT, SpeechErrors.codeFor(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
    }

    @Test
    fun fatalErrorsMapToWebSpeechNames() {
        assertEquals("not-allowed", SpeechErrors.codeFor(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))
        assertEquals("network", SpeechErrors.codeFor(SpeechRecognizer.ERROR_NETWORK))
        assertEquals("network", SpeechErrors.codeFor(SpeechRecognizer.ERROR_NETWORK_TIMEOUT))
        assertEquals("audio-capture", SpeechErrors.codeFor(SpeechRecognizer.ERROR_AUDIO))
    }

    @Test
    fun otherErrorsAreCountedByWebSession() {
        assertEquals("unknown", SpeechErrors.codeFor(SpeechRecognizer.ERROR_CLIENT))
        assertEquals("unknown", SpeechErrors.codeFor(SpeechRecognizer.ERROR_RECOGNIZER_BUSY))
        assertEquals("unknown", SpeechErrors.codeFor(SpeechRecognizer.ERROR_SERVER))
        assertEquals("unknown", SpeechErrors.codeFor(9999))
    }
}
