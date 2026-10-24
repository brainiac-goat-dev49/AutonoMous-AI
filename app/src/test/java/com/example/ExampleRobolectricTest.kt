package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.AutonomousLog
import com.example.data.PreferencesManager
import com.example.data.ScheduledTask
import com.example.device.DeviceActionManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var prefs: PreferencesManager
    private lateinit var deviceActions: DeviceActionManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = PreferencesManager(context)
        deviceActions = DeviceActionManager(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testAppNameResource() {
        val appName = context.getString(R.string.app_name)
        assertEquals("AutonoMous AI", appName)
    }

    @Test
    fun testScheduledTaskDaoOperations() = runBlocking {
        val taskDao = db.taskDao()

        val newTask = ScheduledTask(
            title = "Morning Executive Brief",
            prompt = "Summarize top world headlines and verify system battery",
            scheduledTimeMillis = System.currentTimeMillis() + 3600000L,
            repeatInterval = ScheduledTask.REPEAT_DAILY,
            actionType = ScheduledTask.ACTION_SPEAK_NOTIFY,
            isEnabled = true
        )

        val id = taskDao.insertTask(newTask)
        assertTrue(id > 0)

        val retrieved = taskDao.getTaskById(id)
        assertNotNull(retrieved)
        assertEquals("Morning Executive Brief", retrieved?.title)
        assertEquals(ScheduledTask.REPEAT_DAILY, retrieved?.repeatInterval)

        val all = taskDao.getAllTasks().first()
        assertEquals(1, all.size)

        // Test update
        val updated = retrieved!!.copy(title = "Updated Morning Brief", isEnabled = false)
        taskDao.updateTask(updated)

        val enabledList = taskDao.getEnabledTasks().first()
        assertEquals(0, enabledList.size)

        // Test delete
        taskDao.deleteTask(updated)
        val afterDelete = taskDao.getAllTasks().first()
        assertEquals(0, afterDelete.size)
    }

    @Test
    fun testAutonomousLogDaoOperations() = runBlocking {
        val logDao = db.logDao()

        val log1 = AutonomousLog(
            source = AutonomousLog.SOURCE_VOICE,
            prompt = "Hey Autonomous, turn on flashlight",
            aiResponse = "Flashlight engaged.",
            actionsExecuted = "FLASHLIGHT -> ON (true)"
        )

        val logId = logDao.insertLog(log1)
        assertTrue(logId > 0)

        val logs = logDao.getAllLogs().first()
        assertEquals(1, logs.size)
        assertEquals(AutonomousLog.SOURCE_VOICE, logs[0].source)
        assertEquals("FLASHLIGHT -> ON (true)", logs[0].actionsExecuted)

        logDao.clearAllLogs()
        val emptyLogs = logDao.getAllLogs().first()
        assertEquals(0, emptyLogs.size)
    }

    @Test
    fun testPreferencesManager() {
        prefs.wakeWord = "Jarvis"
        assertEquals("Jarvis", prefs.wakeWord)

        prefs.aiName = "AutonoMous AI Core"
        assertEquals("AutonoMous AI Core", prefs.aiName)

        prefs.isThinkingModeEnabled = true
        assertTrue(prefs.isThinkingModeEnabled)

        prefs.ttsPitch = 1.2f
        assertEquals(1.2f, prefs.ttsPitch, 0.01f)
    }

    @Test
    fun testDeviceTelemetryExtraction() {
        val telemetry = deviceActions.getTelemetry()
        assertNotNull(telemetry)
        assertTrue(telemetry.batteryPercent >= 0)
        assertNotNull(telemetry.networkType)
        assertNotNull(telemetry.formattedTime)
    }
}
