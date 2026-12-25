package com.example

import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.example.core.BackupManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Test Yourself", appName)
  }

  @Test
  fun `backup parser handles valid JSON and skips incomplete entries`() {
    val sample = """
        {
          "format": "test_yourself_backup",
          "version": 1,
          "questions": [
            {
              "questionText": "What is the SI unit of force?",
              "optionA": "Newton",
              "optionB": "Joule",
              "optionC": "Watt",
              "optionD": "Pascal",
              "correctOption": "A",
              "subject": "Physics"
            },
            {
              "questionText": "Broken entry missing options"
            }
          ]
        }
    """.trimIndent()
    val parsed = BackupManager.parseQuestionsFromJsonString(sample)
    assertEquals(1, parsed.size)
    assertEquals("Newton", parsed.first().optionA)
    assertFalse(parsed.first().contentHash.isBlank())
  }

  @Test
  fun `dynamic launcher icon aliases are declared in manifest`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pm = context.packageManager
    val pkg = context.packageName
    val flags = PackageManager.GET_META_DATA or PackageManager.MATCH_DISABLED_COMPONENTS
    val bw = pm.getActivityInfo(android.content.ComponentName(pkg, "com.example.LauncherBW"), flags)
    val lav = pm.getActivityInfo(android.content.ComponentName(pkg, "com.example.LauncherLavender"), flags)
    val pink = pm.getActivityInfo(android.content.ComponentName(pkg, "com.example.LauncherPink"), flags)
    assertTrue("Expected default .LauncherBW alias to be enabled", bw.enabled)
    assertFalse("Expected .LauncherLavender alias to start disabled", lav.enabled)
    assertFalse("Expected .LauncherPink alias to start disabled", pink.enabled)
    val manager = com.example.core.LauncherIconManager(context)
    assertTrue(manager.applyLauncherIcon(com.example.data.model.AppThemeMode.BLACK_LAVENDER))
    assertEquals(com.example.data.model.AppThemeMode.BLACK_LAVENDER, manager.getCurrentlyEnabledMode())
  }
}
