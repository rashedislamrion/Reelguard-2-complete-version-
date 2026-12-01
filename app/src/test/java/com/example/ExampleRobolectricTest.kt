package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.domain.AppConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `main activity launches onboarding without crashing`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_skip_btn").assertExists()
    }

    @Test
    fun `app name and offline manifest guarantees hold`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("ReelGuard", appName)

        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
        )
        val permissions = pkgInfo.requestedPermissions?.toSet() ?: emptySet()
        assertFalse("App must remain strictly offline with no INTERNET permission", Manifest.permission.INTERNET in permissions)
        assertTrue(Manifest.permission.SYSTEM_ALERT_WINDOW in permissions)
        assertTrue(Manifest.permission.FOREGROUND_SERVICE in permissions)
        assertTrue(Manifest.permission.FOREGROUND_SERVICE_SPECIAL_USE in permissions)
    }

    @Test
    fun `bengali and english resources resolve properly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val enConfig = Configuration(context.resources.configuration).apply {
            setLocale(Locale.ENGLISH)
        }
        val enContext = context.createConfigurationContext(enConfig)
        assertEquals("Control your reels, control your life", enContext.getString(R.string.app_tagline))

        val bnConfig = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("bn"))
        }
        val bnContext = context.createConfigurationContext(bnConfig)
        assertEquals("রিলস নিয়ন্ত্রণে, জীবন নিয়ন্ত্রণে", bnContext.getString(R.string.app_tagline))
    }

    @Test
    fun `monitored apps default excludes youtube shorts`() {
        assertFalse("com.google.android.youtube" in AppConfig.defaultEnabledPackages)
        assertTrue("com.instagram.android" in AppConfig.defaultEnabledPackages)
        assertTrue("com.facebook.katana" in AppConfig.defaultEnabledPackages)
        assertTrue("com.zhiliaoapp.musically" in AppConfig.defaultEnabledPackages)
    }
}
