package com.example.expenses

import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.graphics.Bitmap
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChangedScreensTest {
    @Test fun captureActualScreens() {
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        kotlinx.coroutines.runBlocking {
            val dao=AppDb.get(ctx).dao();dao.deleteAll()
            val ts=System.currentTimeMillis()
            dao.insert(Tx(amount=1297.50,type="IN",party="SYNTHETIC TEST",sender="TEST",body="synthetic receipt",date=ts))
            dao.insert(Tx(amount=1297.50,type="IN",party="SYNTHETIC TEST",sender="TEST",body="synthetic receipt",date=ts+4000))
        }
        ActivityScenario.launch(UiSmokeActivity::class.java).use { activity ->
            val scenes=listOf("pairing" to 0,"duplicates" to 1,"numbers" to 2)
            for((name,index) in scenes) {
                activity.onActivity { a -> a.setContent { MaterialTheme { when(index) {
                    0 -> PairDialog {}
                    1 -> DupDialog {}
                    else -> NumbersDialog({}, {})
                } } } }
                inst.waitForIdleSync();Thread.sleep(1500)
                val screenshot=inst.uiAutomation.takeScreenshot()
                val folder=File(inst.targetContext.getExternalFilesDir(null),"ui-smoke").apply { mkdirs() }
                File(folder,"$name.png").outputStream().use { screenshot.compress(Bitmap.CompressFormat.PNG,100,it) }
                screenshot.recycle()
            }
        }
    }
}
