package com.openstyle.mobile.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.service.quicksettings.TileService
import com.openstyle.mobile.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecordLaunchContractTest {

    @Test
    fun buildIntentTargetsMainActivityWithForegroundFlagsAndAutoStartExtra() {
        val context = RuntimeEnvironment.getApplication()
        val intent = RecordLaunchContract.buildIntent(context)

        assertEquals(RecordLaunchContract.ACTION_RECORD_LIVE, intent.action)
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertTrue(intent.getBooleanExtra(RecordLaunchContract.EXTRA_AUTO_START_RECORDING, false))
        assertEquals(RecordLaunchContract.LAUNCH_FLAGS, intent.flags and RecordLaunchContract.LAUNCH_FLAGS)
        assertTrue((intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
        assertTrue((intent.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP) != 0)
        assertTrue((intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP) != 0)
    }

    @Test
    fun buildPendingIntentTargetsActivityNeverService() {
        val context = RuntimeEnvironment.getApplication()
        val pending = RecordLaunchContract.buildPendingIntent(
            context = context,
            requestCode = RecordLaunchContract.REQUEST_CODE_WIDGET,
        )
        val shadow = shadowOf(pending)

        assertTrue("Widget/tile PendingIntent must launch an Activity", shadow.isActivity)
        assertFalse("Widget/tile PendingIntent must not directly launch a Service", shadow.isService)
        assertFalse("Widget/tile PendingIntent must not directly send a Broadcast", shadow.isBroadcast)
        assertEquals(RecordLaunchContract.REQUEST_CODE_WIDGET, shadow.requestCode)
        assertEquals(RecordLaunchContract.ACTION_RECORD_LIVE, shadow.savedIntent.action)
        assertEquals(MainActivity::class.java.name, shadow.savedIntent.component?.className)
        assertTrue(shadow.savedIntent.getBooleanExtra(RecordLaunchContract.EXTRA_AUTO_START_RECORDING, false))
    }

    @Test
    fun isAutoStartRecordIntentMatchesActionOrExtraOnly() {
        assertFalse(RecordLaunchContract.isAutoStartRecordIntent(null))
        assertFalse(RecordLaunchContract.isAutoStartRecordIntent(Intent(Intent.ACTION_MAIN)))
        assertTrue(
            RecordLaunchContract.isAutoStartRecordIntent(
                Intent(RecordLaunchContract.ACTION_RECORD_LIVE),
            ),
        )
        assertTrue(
            RecordLaunchContract.isAutoStartRecordIntent(
                Intent(Intent.ACTION_MAIN).putExtra(RecordLaunchContract.EXTRA_AUTO_START_RECORDING, true),
            ),
        )
    }

    @Test
    fun widgetProviderBuildsRemoteViewsSuccessfully() {
        val context = RuntimeEnvironment.getApplication()
        val remoteViews = RecordWidgetProvider.buildRemoteViews(context)
        assertNotNull(remoteViews)
    }

    @Test
    fun manifestDeclaresWidgetAndQuickTileWithNoNewPermissions() {
        val context = RuntimeEnvironment.getApplication()
        val pm = context.packageManager

        // Verify widget receiver in merged package metadata
        val widgetReceiver = pm.getReceiverInfo(
            ComponentName(context, RecordWidgetProvider::class.java),
            PackageManager.GET_META_DATA,
        )
        assertTrue("RecordWidgetProvider must be exported", widgetReceiver.exported)
        assertNotNull(
            "RecordWidgetProvider must declare android.appwidget.provider metadata",
            widgetReceiver.metaData?.getInt(AppWidgetManager.META_DATA_APPWIDGET_PROVIDER),
        )

        // Verify Quick Settings tile service in merged package metadata
        val tileService = pm.getServiceInfo(
            ComponentName(context, RecordQuickTileService::class.java),
            0,
        )
        assertTrue("RecordQuickTileService must be exported", tileService.exported)
        assertEquals(
            "android.permission.BIND_QUICK_SETTINGS_TILE",
            tileService.permission,
        )

        // Verify exact <uses-permission> list in source AndroidManifest.xml (AC9 / TR tr_fcdec21e)
        val manifestFile = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
        ).firstOrNull { it.exists() }
        assertNotNull("AndroidManifest.xml must be readable from unit test working dir", manifestFile)

        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder().parse(manifestFile!!)

        val androidNs = "http://schemas.android.com/apk/res/android"
        val permNodes = doc.getElementsByTagName("uses-permission")
        val declaredPermissions = (0 until permNodes.length).map { i ->
            permNodes.item(i).attributes.getNamedItemNS(androidNs, "name").nodeValue
        }.toSet()

        val expectedPermissions = setOf(
            "android.permission.INTERNET",
            "android.permission.RECORD_AUDIO",
            "android.permission.MODIFY_AUDIO_SETTINGS",
            "android.permission.BLUETOOTH_CONNECT",
            "android.permission.WAKE_LOCK",
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
            "android.permission.FOREGROUND_SERVICE_MICROPHONE",
            "android.permission.POST_NOTIFICATIONS",
        )
        assertEquals(
            "No new <uses-permission> entries may be added to AndroidManifest.xml",
            expectedPermissions,
            declaredPermissions,
        )

        // Verify intent-filter actions in source AndroidManifest.xml
        val actionNodes = doc.getElementsByTagName("action")
        val declaredActions = (0 until actionNodes.length).map { i ->
            actionNodes.item(i).attributes.getNamedItemNS(androidNs, "name").nodeValue
        }.toSet()
        assertTrue(AppWidgetManager.ACTION_APPWIDGET_UPDATE in declaredActions)
        assertTrue(TileService.ACTION_QS_TILE in declaredActions)
    }
}
