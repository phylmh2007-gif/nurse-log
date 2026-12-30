package com.park.nurselog

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.FileProvider
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewFeature
import java.io.File

/**
 * 「말로 양호일지」 안드로이드 앱 — 웹앱(assets/www, v1.0.3)을 WebView 안에 내장해 연다.
 *
 * - WebViewAssetLoader로 https://appassets.androidplatform.net/assets/www/index.html 에서 읽는다
 *   (https 컨텍스트라 저장소·IndexedDB·Tesseract.js가 웹과 똑같이 동작하고, 앱 안에 파일이 있어 오프라인도 된다).
 * - window.NurseNative 브리지로 .hwpx 공유·저장과 SpeechRecognizer 받아쓰기를 연결한다.
 * - <input type=file>은 처방전 사진(갤러리·카메라)과 명단·백업 JSON 고르기로 연다.
 * - 하드웨어/제스처 뒤로가기는 웹앱의 window.handleAndroidBack()이 먼저 닫고, 닫을 게 없을 때만 앱을 닫는다.
 * - 밝은 라이트 테마 고정(자동 다크모드 없음).
 */
class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var speech: SpeechBridge

    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var cameraUri: Uri? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val cb = filePathCallback
        filePathCallback = null
        val pendingCamera = cameraUri
        cameraUri = null
        if (cb == null) return@registerForActivityResult
        val data = res.data
        val uris: Array<Uri>? = when {
            res.resultCode != RESULT_OK -> null
            data?.clipData != null && data.clipData!!.itemCount > 0 ->
                Array(data.clipData!!.itemCount) { i -> data.clipData!!.getItemAt(i).uri }
            data?.data != null -> arrayOf(data.data!!)
            pendingCamera != null -> arrayOf(pendingCamera) // 카메라 촬영은 EXTRA_OUTPUT에 저장되고 data가 비어 온다
            else -> null
        }
        cb.onReceiveValue(uris)
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webView)
        speech = SpeechBridge(this)
        speech.attach(webView)

        setupWebView()
        setupBack()
        webView.loadUrl("https://$APP_DOMAIN/assets/www/index.html")
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        val assetLoader = WebViewAssetLoader.Builder()
            .setDomain(APP_DOMAIN)
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mediaPlaybackRequiresUserGesture = false
            builtInZoomControls = false
            displayZoomControls = false
            setSupportZoom(false)
            textZoom = 100
            loadWithOverviewMode = true
            useWideViewPort = true
            javaScriptCanOpenWindowsAutomatically = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
            setGeolocationEnabled(false)
            // 폰이 다크 모드여도 흰 화면 고정 — 웹앱 CSS와 같은 밝은 라이트
            try {
                if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                    WebSettingsCompat.setAlgorithmicDarkeningAllowed(this@MainActivity.webView.settings, false)
                } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
                    WebSettingsCompat.setForceDark(this@MainActivity.webView.settings, WebSettingsCompat.FORCE_DARK_OFF)
                }
            } catch (e: Exception) {
            }
        }
        webView.setBackgroundColor(0xFFF4F7FA.toInt())
        webView.overScrollMode = View.OVER_SCROLL_NEVER

        webView.addJavascriptInterface(NativeBridge(this, speech), "NurseNative")

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                return assetLoader.shouldInterceptRequest(request.url)
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url
                if (url.host == APP_DOMAIN) return false
                return openExternal(url)
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                // 새 선택 창을 열기 전에 이전 콜백이 있으면 비워 준다(안 그러면 WebView가 잠긴다)
                this@MainActivity.filePathCallback?.onReceiveValue(null)
                this@MainActivity.filePathCallback = filePathCallback ?: return false
                return launchFileChooser(fileChooserParams)
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                val wantsAudio = request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                if (wantsAudio && speech.hasMicPermission()) {
                    request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
                } else {
                    request.deny()
                }
            }
        }
    }

    private fun openExternal(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https" && scheme != "mailto" && scheme != "tel") return true
        return try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
            true
        } catch (e: Exception) {
            Toast.makeText(this, "열 수 있는 앱이 없어요.", Toast.LENGTH_SHORT).show()
            true
        }
    }

    /**
     * <input type=file> 처리.
     * - accept에 image/ 가 있으면(처방전 사진): 갤러리에서 고르기 + 카메라로 찍기(EXTRA_INITIAL_INTENTS)
     * - 그 밖(명단·백업 JSON): 파일 관리자에서 고르기(모든 파일) — .json이 application/octet-stream으로 보이는 기기도 있어 전체 허용
     */
    private fun launchFileChooser(params: WebChromeClient.FileChooserParams?): Boolean {
        val accepts = params?.acceptTypes?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
        val wantsImage = accepts.any { it.startsWith("image/", ignoreCase = true) }
        val intent: Intent = if (wantsImage) {
            val gallery = Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
            val camera = buildCameraIntent()
            if (camera != null) {
                Intent.createChooser(gallery, "처방전 사진 가져오기").apply {
                    putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(camera))
                }
            } else {
                gallery
            }
        } else {
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        return try {
            fileChooserLauncher.launch(intent)
            true
        } catch (e: ActivityNotFoundException) {
            filePathCallback?.onReceiveValue(null)
            filePathCallback = null
            Toast.makeText(this, "파일을 고를 수 있는 앱이 없어요.", Toast.LENGTH_SHORT).show()
            false
        } catch (e: Exception) {
            filePathCallback?.onReceiveValue(null)
            filePathCallback = null
            false
        }
    }

    private fun buildCameraIntent(): Intent? {
        return try {
            val dir = File(cacheDir, "camera")
            if (!dir.exists()) dir.mkdirs()
            // 하루 지난 촬영 임시 파일은 치운다
            val cutoff = System.currentTimeMillis() - 24L * 3600L * 1000L
            dir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
            val file = File(dir, "photo_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            cameraUri = uri
            Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, uri)
                clipData = ClipData.newRawUri("photo", uri)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (e: Exception) {
            cameraUri = null
            null
        }
    }

    private fun setupBack() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript(
                    "(function(){ try { return (typeof window.handleAndroidBack === 'function') ? (window.handleAndroidBack() === true) : false; } catch(e) { return false; } })()"
                ) { result ->
                    if (result != "true") {
                        // 웹앱에서 닫을 것이 없으면 앱을 닫는다
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        })
    }

    override fun onDestroy() {
        try {
            speech.release()
        } catch (e: Exception) {
        }
        try {
            filePathCallback?.onReceiveValue(null)
            filePathCallback = null
            webView.removeJavascriptInterface("NurseNative")
            webView.stopLoading()
            (webView.parent as? android.view.ViewGroup)?.removeView(webView)
            webView.destroy()
        } catch (e: Exception) {
        }
        super.onDestroy()
    }

    companion object {
        const val APP_DOMAIN = "appassets.androidplatform.net"
    }
}
