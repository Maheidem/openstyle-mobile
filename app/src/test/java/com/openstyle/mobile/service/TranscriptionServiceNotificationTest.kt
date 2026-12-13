package com.openstyle.mobile.service

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import com.openstyle.mobile.OpenstyleApp
import com.openstyle.mobile.audio.LiveFinishResult
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TranscriptionServiceNotificationTest {

    private lateinit var app: OpenstyleApp
    private lateinit var nm: NotificationManager

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication() as OpenstyleApp
        shadowOf(app).grantPermissions(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.POST_NOTIFICATIONS,
        )
        nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancelAll()
        app.container.foregroundOverrideForTest = null
    }

    @After
    fun tearDown() {
        app.container.foregroundOverrideForTest = null
        nm.cancelAll()
    }

    @Test
    fun buildNotificationOmitsActionButtonsAndShowsIndeterminateProgressWhileStopping() {
        val controller = Robolectric.buildService(TranscriptionService::class.java).create()
        val service = controller.get()

        val liveNotif = service.buildNotification(
            title = "Gravando ao vivo",
            text = "00:08 · Transcrição local ativa",
            transcriptionId = "tx-1",
            isLive = true,
            isPaused = false,
            isStopping = false,
        )
        assertEquals(2, liveNotif.actions?.size ?: 0)
        assertEquals("Pausar", liveNotif.actions[0].title.toString())
        assertEquals("Finalizar", liveNotif.actions[1].title.toString())

        val stoppingNotif = service.buildNotification(
            title = "Finalizando gravação",
            text = "Transcrevendo último trecho...",
            transcriptionId = "tx-1",
            isLive = true,
            isPaused = false,
            isStopping = true,
        )
        assertEquals(0, stoppingNotif.actions?.size ?: 0)
        assertTrue(stoppingNotif.extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false))
        assertEquals("Finalizando gravação", stoppingNotif.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())

        controller.destroy()
    }

    @Test
    fun handleLiveFinishedInBackgroundRemovesOngoingAndPostsDismissibleSavedNotification() {
        app.container.foregroundOverrideForTest = false
        val controller = Robolectric.buildService(TranscriptionService::class.java).create()
        val service = controller.get()

        // Post ongoing notification 2001 as if foreground recording were active
        nm.notify(
            TranscriptionService.NOTIFICATION_ID,
            service.buildNotification(
                title = "Finalizando gravação",
                text = "Transcrevendo último trecho...",
                transcriptionId = "tx-bg-1",
                isLive = true,
                isStopping = true,
            ),
        )
        assertNotNull(shadowOf(nm).getNotification(TranscriptionService.NOTIFICATION_ID))

        service.handleLiveFinished(
            LiveFinishResult(
                transcriptionId = "tx-bg-1",
                completedOk = true,
                title = "Gravação · 13 dez. · 09:33",
                durationMs = 9_020L,
            ),
        )

        assertNull(
            "Ongoing notification 2001 must be removed immediately when live recording finishes",
            shadowOf(nm).getNotification(TranscriptionService.NOTIFICATION_ID),
        )
        assertTrue("Service must stop itself when idle", shadowOf(service).isStoppedBySelf)

        val doneId = TranscriptionService.completionNotificationId("tx-bg-1")
        val savedNotif = shadowOf(nm).getNotification(doneId)
        assertNotNull("Background finish must post dismissible 'Gravação salva' notification", savedNotif)
        assertEquals("Gravação salva", savedNotif.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals(0, savedNotif.flags and Notification.FLAG_ONGOING_EVENT)
        assertTrue((savedNotif.flags and Notification.FLAG_AUTO_CANCEL) != 0)

        controller.destroy()
    }

    @Test
    fun handleLiveFinishedInForegroundRemovesOngoingSilentlyAndLatePauseIsNoOp() {
        app.container.foregroundOverrideForTest = true
        val controller = Robolectric.buildService(TranscriptionService::class.java).create()
        val service = controller.get()

        nm.notify(
            TranscriptionService.NOTIFICATION_ID,
            service.buildNotification(
                title = "Finalizando gravação",
                text = "Transcrevendo último trecho...",
                transcriptionId = "tx-fg-1",
                isLive = true,
                isStopping = true,
            ),
        )

        service.handleLiveFinished(
            LiveFinishResult(
                transcriptionId = "tx-fg-1",
                completedOk = true,
                title = "Gravação · 13 dez. · 09:33",
                durationMs = 9_020L,
            ),
        )

        assertNull(shadowOf(nm).getNotification(TranscriptionService.NOTIFICATION_ID))
        assertNull(
            "Foreground finish must not post extra 'Gravação salva' notification",
            shadowOf(nm).getNotification(TranscriptionService.completionNotificationId("tx-fg-1")),
        )
        assertTrue(shadowOf(service).isStoppedBySelf)

        // Late stale PAUSE_LIVE tap after finish must NOT mutate LiveRecorder state or re-post 2001
        val latePause = Intent(app, TranscriptionService::class.java).apply {
            action = "com.openstyle.mobile.action.PAUSE_LIVE"
        }
        service.onStartCommand(latePause, 0, 2)
        assertFalse(app.container.liveRecorder.state.value.isPaused)
        assertNull(shadowOf(nm).getNotification(TranscriptionService.NOTIFICATION_ID))

        controller.destroy()
    }
}
