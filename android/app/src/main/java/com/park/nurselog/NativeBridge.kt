package com.park.nurselog

import android.webkit.JavascriptInterface

/**
 * 웹앱이 `window.NurseNative`로 부르는 다리.
 * 웹앱 스크립트(맨 위 `NurseNative` 분기)와 메서드 이름·반환값 규약이 같아야 한다.
 *
 * - startSpeech(): Boolean — true면 듣기 시작(또는 마이크 권한 요청) 접수, false면 인식 서비스 없음
 * - stopSpeech() / abortSpeech() — 듣기 멈춤(마지막 문장 처리) / 바로 끊기
 * - shareHwpx(filename, base64): String — .hwpx 파일을 공유 창(카톡·문자 등)에 첨부. "" 성공, 아니면 오류 문구
 * - saveHwpx(filename, base64): String — .hwpx를 다운로드 폴더에 저장. "" 성공, 아니면 오류 문구
 * - saveFile(filename, base64, mime): String — 백업 .json 등 다른 파일을 다운로드 폴더에 저장
 */
class NativeBridge(
    private val activity: MainActivity,
    private val speech: SpeechBridge
) {
    private val exports = FileExports(activity)

    @JavascriptInterface
    fun startSpeech(): Boolean = speech.start()

    @JavascriptInterface
    fun stopSpeech() {
        speech.stop()
    }

    @JavascriptInterface
    fun abortSpeech() {
        speech.abort()
    }

    @JavascriptInterface
    fun shareHwpx(filename: String?, base64: String?): String = exports.shareHwpx(filename, base64)

    @JavascriptInterface
    fun saveHwpx(filename: String?, base64: String?): String = exports.saveHwpx(filename, base64)

    @JavascriptInterface
    fun saveFile(filename: String?, base64: String?, mime: String?): String = exports.saveFile(filename, base64, mime)

    @JavascriptInterface
    fun appVersion(): String = BuildConfig.VERSION_NAME
}
