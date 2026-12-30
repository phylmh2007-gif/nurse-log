package com.park.nurselog

import android.app.Application
import android.content.ComponentName
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 앱 이름·패키지·권한·FileProvider·활동 설정이 약속과 같은지 지킨다. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ManifestGuardTest {

    private val app: Application get() = ApplicationProvider.getApplicationContext()

    @Test
    fun packageAndVersion() {
        val info = app.packageManager.getPackageInfo(app.packageName, 0)
        assertEquals("com.park.nurselog", info.packageName)
        assertEquals("1.0", info.versionName)
    }

    @Test
    fun appLabelIsKoreanName() {
        val label = app.applicationInfo.loadLabel(app.packageManager).toString()
        assertEquals("말로 양호일지", label)
    }

    @Test
    fun permissionsAreInternetAndMicOnly() {
        val info = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        val perms = info.requestedPermissions?.toSet() ?: emptySet()
        assertTrue("INTERNET", perms.contains("android.permission.INTERNET"))
        assertTrue("RECORD_AUDIO", perms.contains("android.permission.RECORD_AUDIO"))
        assertFalse("저장소 권한 없음", perms.any { it.contains("EXTERNAL_STORAGE") })
        assertFalse("연락처 권한 없음", perms.any { it.contains("CONTACTS") || it.contains("LOCATION") || it.contains("CAMERA") })
    }

    @Test
    fun fileProviderForHwpxShare() {
        val info = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PROVIDERS)
        val provider = info.providers?.firstOrNull { it.authority == "com.park.nurselog.fileprovider" }
        assertNotNull("FileProvider $app.packageName.fileprovider 없음", provider)
        assertEquals("androidx.core.content.FileProvider", provider!!.name)
        assertTrue(provider.grantUriPermissions)
        assertFalse(provider.exported)
    }

    @Test
    fun backupDisabledAndLauncherActivityPresent() {
        assertTrue(
            "allowBackup=false 여야 한다(기록은 폰에만)",
            app.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP == 0
        )
        val act = app.packageManager.getActivityInfo(ComponentName(app, MainActivity::class.java), 0)
        assertNotNull(act)
        assertTrue(act.exported)
        assertEquals("com.park.nurselog.MainActivity", act.name)
    }

    @Test
    fun minSdkAndTargetSdk() {
        assertEquals(26, app.applicationInfo.minSdkVersion)
        assertEquals(34, app.applicationInfo.targetSdkVersion)
    }
}
