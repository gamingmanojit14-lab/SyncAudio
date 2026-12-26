package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.syncaudio.app.bluetooth.BluetoothCapabilityInspector
import com.syncaudio.app.core.PermissionHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches SyncAudio`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("SyncAudio", context.getString(R.string.app_name))
    }

    @Test
    fun `capability inspector runs safely and reports limitations`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val report = BluetoothCapabilityInspector(context).inspect()
        assertTrue(report.limitationSummary.isNotEmpty())
        assertEquals(36, report.androidApiLevel)
    }

    @Test
    fun `permission checklist populates for api 36`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val checklist = PermissionHelper.buildChecklist(context, sdkInt = 36)
        assertTrue(checklist.size >= 3)
    }
}
