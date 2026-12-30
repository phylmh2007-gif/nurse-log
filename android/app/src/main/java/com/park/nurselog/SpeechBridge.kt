package com.park.nurselog

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import org.json.JSONObject

/**
 * 안드로이드 SpeechRecognizer → 웹 SpeechRecognition 브리지.
 *
 * 웹앱의 아동별 마이크 버튼이 쓰는 `window.SpeechRecognition`은 Android WebView에 없어서,
 * 같은 모양(start/stop/abort + onstart/onresult/onerror/onend)을 Kotlin으로 흉내 낸다.
 * 한 번 startSpeech()를 받으면 stopSpeech()/abortSpeech()를 받을 때까지 끊기지 않고 이어 듣는다.
 * 결과는 webView.evaluateJavascript로 `window.__nurseSpeechEvent(type, text, isFinal)`를 부른다.
 *
 * JS의 `@JavascriptInterface` 메서드는 JavaBridge 스레드에서 불리므로 여기서는 전부 main 스레드로 옮겨 처리한다.
 */
class SpeechBridge(private val activity: ComponentActivity) : RecognitionListener {

    private val main = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var recognizer: SpeechRecognizer? = null
    private var active = false
    private var stopping = false
    private var wantStart = false

    private val permLauncher = activity.registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!wantStart) return@registerForActivityResult
        wantStart = false
        if (granted) {
            beginListening()
        } else {
            emit("error", SpeechErrors.PERMISSION, false)
            emit("end", "", false)
        }
    }

    fun attach(webView: WebView) {
        this.webView = webView
    }

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(activity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** JS startSpeech() — true면 듣기 시작(또는 마이크 권한 요청)을 받아들였다. false면 이 기기에 인식 서비스가 없다. */
    fun start(): Boolean {
        val available = try {
            SpeechRecognizer.isRecognitionAvailable(activity)
        } catch (e: Exception) {
            false
        }
        if (!available) return false
        main.post {
            if (!hasMicPermission()) {
                wantStart = true
                permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                return@post
            }
            beginListening()
        }
        return true
    }

    /** JS stopSpeech() — 지금까지 들은 마지막 문장까지 결과로 넘기고 end를 보낸다. */
    fun stop() {
        main.post {
            if (!active) {
                emit("end", "", false)
                return@post
            }
            stopping = true
            try {
                recognizer?.stopListening()
            } catch (e: Exception) {
                finish("end")
                return@post
            }
            main.postDelayed({
                if (stopping && active) finish("end")
            }, STOP_WAIT_MS)
        }
    }

    /** JS abortSpeech() — 결과를 버리고 바로 끊는다. */
    fun abort() {
        main.post {
            wantStart = false
            stopping = false
            active = false
            val r = recognizer
            recognizer = null
            try {
                r?.setRecognitionListener(null)
                r?.cancel()
                r?.destroy()
            } catch (e: Exception) {
            }
        }
    }

    fun release() = abort()

    private fun beginListening() {
        val r = recognizer ?: try {
            SpeechRecognizer.createSpeechRecognizer(activity).also { recognizer = it }
        } catch (e: Exception) {
            emit("error", SpeechErrors.UNKNOWN, false)
            emit("end", "", false)
            return
        }
        r.setRecognitionListener(this)
        active = true
        stopping = false
        try {
            r.startListening(buildIntent())
            emit("start", "", false)
        } catch (e: Exception) {
            finishWithError(SpeechErrors.UNKNOWN)
        }
    }

    private fun buildIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ko-KR")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, activity.packageName)
    }

    private fun firstText(bundle: Bundle?): String? {
        val list = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return null
        return list.firstOrNull { it != null && it.isNotBlank() }?.trim()
    }

    /** 결과를 받은 뒤 끊기지 않고 다시 듣는다(새로 start를 보내지 않는다). */
    private fun restartQuietly() {
        if (!active || stopping) return
        val r = recognizer ?: run {
            beginListening()
            return
        }
        try {
            r.startListening(buildIntent())
        } catch (e: Exception) {
            finishWithError(SpeechErrors.UNKNOWN)
        }
    }

    private fun finishWithError(code: String) {
        emit("error", code, false)
        finish("end")
    }

    private fun finish(type: String) {
        wantStart = false
        stopping = false
        active = false
        val r = recognizer
        recognizer = null
        try {
            r?.setRecognitionListener(null)
            r?.cancel()
            r?.destroy()
        } catch (e: Exception) {
        }
        emit(type, "", false)
    }

    private fun emit(type: String, text: String, isFinal: Boolean) {
        val wv = webView ?: return
        val js = "window.__nurseSpeechEvent && window.__nurseSpeechEvent(" +
            JSONObject.quote(type) + "," + JSONObject.quote(text) + "," + (if (isFinal) "true" else "false") + ")"
        main.post {
            try {
                wv.evaluateJavascript(js, null)
            } catch (e: Exception) {
            }
        }
    }

    /* ── RecognitionListener ── */

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

    override fun onPartialResults(partialResults: Bundle?) {
        if (!active || stopping) return
        val text = firstText(partialResults) ?: return
        emit("result", text, false)
    }

    override fun onResults(results: Bundle?) {
        if (!active) return
        val text = firstText(results)
        val wasStopping = stopping
        if (!text.isNullOrEmpty()) emit("result", text, true)
        if (wasStopping) {
            finish("end")
            return
        }
        stopping = false
        main.postDelayed({ if (active && !stopping) restartQuietly() }, RESTART_GAP_MS)
    }

    override fun onError(error: Int) {
        if (!active) return
        val wasStopping = stopping
        val code = SpeechErrors.codeFor(error)
        when {
            code == SpeechErrors.SILENT -> {
                // 무음(no-speech)은 오류로 세지 않는다 — 끊기지 않게 다시 듣는다
                if (wasStopping) {
                    finish("end")
                    return
                }
                main.postDelayed({ if (active && !stopping) restartQuietly() }, RESTART_GAP_MS)
            }
            wasStopping && code == SpeechErrors.UNKNOWN -> finish("end")
            else -> finishWithError(code)
        }
    }

    companion object {
        private const val STOP_WAIT_MS = 1200L
        private const val RESTART_GAP_MS = 120L
    }
}

/** SpeechRecognizer 오류 코드 → 웹 SpeechRecognition의 error 이름(문자열)으로 옮긴다. */
object SpeechErrors {
    const val SILENT = "no-speech"       // 무음·시간 초과: 웹에서는 오류로 세지 않고 다시 시작
    const val PERMISSION = "not-allowed"
    const val NETWORK = "network"
    const val AUDIO = "audio-capture"
    const val UNKNOWN = "unknown"

    fun codeFor(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SILENT
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> PERMISSION
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> NETWORK
        SpeechRecognizer.ERROR_AUDIO -> AUDIO
        else -> UNKNOWN
    }
}
