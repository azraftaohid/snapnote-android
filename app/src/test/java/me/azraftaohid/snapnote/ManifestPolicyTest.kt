package me.azraftaohid.snapnote

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ManifestPolicyTest {
    @Test
    fun manifestPermissions_allowOnlyCameraAndAppScopedDynamicReceiver() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val packageInfo =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
                )
            } else {
                @Suppress("DEPRECATION") // minSdk 29 supports API 29-32 where PackageInfoFlags is unavailable.
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_PERMISSIONS,
                )
            }
        val requested = packageInfo.requestedPermissions?.toSet().orEmpty()

        val androidPermissions = requested.filter { it.startsWith("android.permission.") }.toSet()
        assertEquals(setOf("android.permission.CAMERA"), androidPermissions)

        val allowedNonAndroid = setOf("${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
        val unexpectedNonAndroid = requested - androidPermissions - allowedNonAndroid
        assertTrue("Unexpected permissions: $unexpectedNonAndroid", unexpectedNonAndroid.isEmpty())

        val banned =
            setOf(
                "android.permission.INTERNET",
                "android.permission.ACCESS_NETWORK_STATE",
                "android.permission.VIBRATE",
                "android.permission.READ_EXTERNAL_STORAGE",
                "android.permission.WRITE_EXTERNAL_STORAGE",
                "android.permission.MANAGE_EXTERNAL_STORAGE",
            )
        banned.forEach { perm ->
            assertFalse("Banned permission present: $perm", perm in requested)
        }
        assertFalse(
            "Banned READ_MEDIA_* permission present",
            requested.any { it.startsWith("android.permission.READ_MEDIA_") },
        )
    }

    @Test
    fun manifest_declaresExactlyOneActivity_mainActivity() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val packageInfo =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES.toLong()),
                )
            } else {
                @Suppress("DEPRECATION") // minSdk 29 supports API 29-32 where PackageInfoFlags is unavailable.
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_ACTIVITIES,
                )
            }
        val namespace = requireNotNull(MainActivity::class.java.`package`?.name)
        val appActivities =
            packageInfo.activities
                .orEmpty()
                .map { it.name }
                .filter { it.startsWith(namespace) || it.startsWith(context.packageName) }

        assertEquals(listOf(MainActivity::class.java.name), appActivities)
    }
}
