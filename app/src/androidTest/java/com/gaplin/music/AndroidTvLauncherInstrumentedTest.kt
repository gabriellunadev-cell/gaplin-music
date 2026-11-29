package com.gaplin.music

import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidTvLauncherInstrumentedTest {
    @Test
    fun appIsDiscoverableFromLeanbackLauncherWithoutTouchscreenRequirement() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val packageManager = context.packageManager
        val leanbackIntent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
            .setPackage(context.packageName)

        val launchActivities = packageManager.queryIntentActivities(
            leanbackIntent,
            PackageManager.MATCH_DEFAULT_ONLY
        )
        assertTrue(
            "Gaplin Music must expose a Leanback launcher activity",
            launchActivities.any { it.activityInfo.name == MainActivity::class.java.name }
        )

        val applicationInfo = packageManager.getApplicationInfo(context.packageName, 0)
        assertTrue("Android TV launcher banner must be configured", applicationInfo.banner != 0)

        val declaredFeatures = packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_CONFIGURATIONS
        ).reqFeatures.orEmpty()
        assertTrue("Touchscreen must remain optional for Android TV", declaredFeatures.none {
            it.name == PackageManager.FEATURE_TOUCHSCREEN &&
                it.flags and android.content.pm.FeatureInfo.FLAG_REQUIRED != 0
        })
    }
}
