package com.rslozano.ratewatch

import android.app.NotificationManager
import androidx.work.ListenableWorker.Result
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.rslozano.ratewatch.core.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.LocalDate
import java.util.concurrent.Executors

/** The real worker, storage and notifications, with only the network replaced. */
@RunWith(RobolectricTestRunner::class)
class BackgroundCheckTest {
    private val app get() = RuntimeEnvironment.getApplication() as RateWatchApp
    private val rates = FakeRates()
    private val phone get() = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val pair = CurrencyPair("SAR", "PHP")
    private val now = LocalDate.now().let { rates.rate("PHP", it) / 3.75 }

    @Before fun setUp() { app.http = rates }

    private fun add(kind: AlertKind, value: Double) =
        app.store.update { it.copy(rules = listOf(AlertRule("r", pair, kind, value))) }
    private fun runWorker() = TestWorkerBuilder.from(app, RateCheckWorker::class.java, Executors.newSingleThreadExecutor()).build().doWork()

    @Test fun `a fall alert reaches the phone and is only sent once`() {
        add(AlertKind.FALLS_TO, now + .01)
        assertEquals(Result.success(), runWorker())
        runWorker()
        val sent = phone.allNotifications.single()
        assertEquals(Notifications.FALLS, sent.channelId)
        assertEquals("SAR/PHP fell", sent.extras.getString("android.title"))
        assertTrue(sent.extras.getString("android.text")!!.contains(formatRate(now)))
        assertEquals(1, app.store.read().events.size)
    }

    @Test fun `with notifications off the alert stays due`() {
        add(AlertKind.RISES_TO, now - .01)
        phone.setNotificationsEnabled(false)
        runWorker()
        assertTrue(app.store.read().rules.single().enabled)
        phone.setNotificationsEnabled(true)
        runWorker()
        assertEquals(Notifications.RISES, phone.allNotifications.single().channelId)
    }

    @Test fun `with no connection it asks to be retried and keeps going`() {
        rates.down = true
        assertEquals(Result.retry(), runWorker())
        assertNotNull(app.store.read().lastError)
    }

    @Test fun `saved data survives a restart and damaged data does not crash`() {
        add(AlertKind.RISES_TO, 99.0)
        val file = app.filesDir.resolve("state.json")
        assertEquals(99.0, FileStateStore(file).read().rules.single().value, 0.0)
        file.writeText("{broken")
        assertTrue(FileStateStore(file).read().rules.isEmpty())
        assertEquals("{broken", app.filesDir.resolve("state.json.unreadable").readText())
    }

    @Test fun `one periodic check is scheduled, with the chosen interval`() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        RateCheckWorker.schedule(app, 3)
        RateCheckWorker.schedule(app, 6)
        val work = WorkManager.getInstance(app).getWorkInfosForUniqueWork(RateCheckWorker.NAME).get().single()
        assertEquals(WorkInfo.State.ENQUEUED, work.state)
        assertEquals(6 * 3600_000L, work.periodicityInfo!!.repeatIntervalMillis)
    }
}
