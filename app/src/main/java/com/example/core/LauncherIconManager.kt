package com.example.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.example.data.model.AppThemeMode

private const val TAG = "LauncherIconManager"

/**
 * Manages switching between the three launcher activity aliases so that only
 * the intended launcher icon is enabled at any time.
 *
 * Alias names must match AndroidManifest.xml:
 * - .LauncherBW (default enabled on first install)
 * - .LauncherLavender
 * - .LauncherPink
 */
class LauncherIconManager(private val context: Context) {

    private val aliasMap = mapOf(
        AppThemeMode.BLACK_WHITE to "com.example.LauncherBW",
        AppThemeMode.BLACK_LAVENDER to "com.example.LauncherLavender",
        AppThemeMode.DARK_BABY_PINK to "com.example.LauncherPink"
    )

    fun applyLauncherIcon(mode: AppThemeMode): Boolean {
        val targetClass = aliasMap[mode] ?: return false
        val pm = context.packageManager

        return try {
            val targetComponent = ComponentName(context.packageName, targetClass)
            // Enable the target first so the app always has at least one active launcher entry.
            if (pm.getComponentEnabledSetting(targetComponent) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                pm.setComponentEnabledSetting(
                    targetComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
            }

            aliasMap.forEach { (otherMode, otherClass) ->
                if (otherMode != mode) {
                    val component = ComponentName(context.packageName, otherClass)
                    val current = pm.getComponentEnabledSetting(component)
                    if (current != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                        pm.setComponentEnabledSetting(
                            component,
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            PackageManager.DONT_KILL_APP
                        )
                    }
                }
            }
            Log.d(TAG, "Launcher icon switched to ${mode.name} ($targetClass)")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to switch launcher icon to ${mode.name}", e)
            false
        }
    }

    fun getCurrentlyEnabledMode(): AppThemeMode {
        val pm = context.packageManager
        aliasMap.forEach { (mode, className) ->
            val state = pm.getComponentEnabledSetting(ComponentName(context.packageName, className))
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return mode
            }
        }
        return AppThemeMode.BLACK_WHITE
    }
}
