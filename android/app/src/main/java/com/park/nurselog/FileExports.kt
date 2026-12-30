package com.park.nurselog

import android.content.ClipData
import android.content.ContentValues
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import androidx.core.content.FileProvider
import java.io.File

/**
 * 웹앱이 만든 .hwpx(또는 백업 .json)를 기기 파일로 내보내는 일.
 *
 * - shareHwpx: 캐시 폴더에 잠깐 저장 → FileProvider content:// 주소 → Intent.ACTION_SEND(공유 창).
 *   Android WebView는 blob: 내려받기가 막혀 있어서, .hwpx 파일 자체를 카톡·문자 공유 창에 올리는 건 여기서 한다.
 * - saveHwpx/saveFile: MediaStore Downloads(내 파일 → 다운로드)에 바로 저장한다. Android 8·9는 앱 전용 다운로드 폴더.
 *
 * 반환값은 빈 문자열이면 성공, 아니면 화면에 띄울 한국어 오류 문구다.
 */
class FileExports(private val activity: MainActivity) {

    fun shareHwpx(filename: String?, base64: String?): String {
        return try {
            val name = safeFileName(filename, DEFAULT_HWPX)
            val bytes = decode(base64) ?: return "한글 파일 내용이 비어 있어요."
            val dir = File(activity.cacheDir, "share")
            if (!dir.exists()) dir.mkdirs()
            dir.listFiles()?.forEach { it.delete() }
            val file = File(dir, name)
            file.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(activity, authority(), file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = MIME_HWPX
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(activity.contentResolver, name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.runOnUiThread {
                try {
                    val chooser = Intent.createChooser(send, "보낼 곳을 골라 주세요").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    activity.startActivity(chooser)
                } catch (e: Exception) {
                    // 공유 창을 띄우지 못하면 조용히 넘어가지 않고 알려 준다
                    android.widget.Toast.makeText(activity, "공유 창을 열지 못했어요. 다시 해 보세요.", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            ""
        } catch (e: Exception) {
            "한글 파일을 공유 창으로 넘기지 못했어요. 잠시 뒤 다시 해 보세요."
        }
    }

    fun saveHwpx(filename: String?, base64: String?): String =
        saveFile(filename ?: DEFAULT_HWPX, base64, MIME_HWPX)

    fun saveFile(filename: String?, base64: String?, mime: String?): String {
        return try {
            val name = safeFileName(filename, DEFAULT_HWPX)
            val type = if (mime.isNullOrBlank()) "application/octet-stream" else mime
            val bytes = decode(base64) ?: return "저장할 내용이 비어 있어요."
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = activity.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, type)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return "저장 위치를 만들지 못했어요. 잠시 뒤 다시 해 보세요."
                val ok = try {
                    resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: false
                    true
                } catch (e: Exception) {
                    false
                }
                if (ok) {
                    val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                    resolver.update(uri, done, null, null)
                    ""
                } else {
                    try { resolver.delete(uri, null, null) } catch (e: Exception) {}
                    "저장하지 못했어요. 저장 공간을 확인해 주세요."
                }
            } else {
                // Android 8·9: 공용 다운로드 폴더에 쓰려면 저장소 권한이 필요해, 권한 없는 앱 전용 다운로드 폴더에 저장한다
                val dir = activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: File(activity.filesDir, "Downloads").apply { if (!exists()) mkdirs() }
                val out = uniqueFile(dir, name)
                out.writeBytes(bytes)
                ""
            }
        } catch (e: Exception) {
            "저장하지 못했어요. 저장 공간을 확인해 주세요."
        }
    }

    private fun decode(base64: String?): ByteArray? {
        val s = base64 ?: return null
        if (s.isEmpty()) return ByteArray(0)
        return Base64.decode(s, Base64.DEFAULT)
    }

    private fun authority(): String = "${activity.packageName}.fileprovider"

    companion object {
        const val MIME_HWPX = "application/hwp+zip"
        const val DEFAULT_HWPX = "양호일지.hwpx"

        /** 파일 이름에 경로 구분자·제어문자를 넣지 못하게 다듬는다. 한글 이름은 그대로 둔다. */
        fun safeFileName(raw: String?, fallback: String): String {
            var s = (raw ?: "").trim()
            s = s.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), " ")
            s = s.replace(Regex("\\s+"), " ").trim('.', ' ')
            if (s.isEmpty()) return fallback
            if (s.length > 100) {
                val dot = s.lastIndexOf('.')
                s = if (dot > 0 && s.length - dot <= 12) s.substring(0, 100 - (s.length - dot)) + s.substring(dot)
                else s.substring(0, 100)
            }
            return s
        }

        private fun uniqueFile(dir: File, name: String): File {
            var out = File(dir, name)
            if (!out.exists()) return out
            val dot = name.lastIndexOf('.')
            val base = if (dot > 0) name.substring(0, dot) else name
            val ext = if (dot > 0) name.substring(dot) else ""
            var n = 1
            while (out.exists()) {
                out = File(dir, "$base ($n)$ext")
                n += 1
            }
            return out
        }
    }
}
