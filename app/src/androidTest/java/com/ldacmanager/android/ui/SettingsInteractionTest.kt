package com.ldacmanager.android.ui

import android.graphics.Rect
import androidx.activity.BackEventCompat
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import com.ldacmanager.android.InternalBack
import com.ldacmanager.android.ui.theme.contrastWith
import com.ldacmanager.android.ui.theme.resolveScheme
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.ldacmanager.android.ui.theme.LDACManagerTheme
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

// Exercise Compose through the platform accessibility tree. No real Bluetooth,
// preferences, clipboard or diagnostic storage are involved.
class SettingsInteractionTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation = instrumentation.uiAutomation
    private var activity: ActivityScenario<ComponentActivity>? = null

    private fun render(content: @Composable () -> Unit) {
        activity = ActivityScenario.launch(ComponentActivity::class.java)
        activity!!.onActivity { host -> host.setContent { LDACManagerTheme { content() } } }
    }

    @After fun close() { activity?.close() }

    private fun find(root: AccessibilityNodeInfo?, label: String): AccessibilityNodeInfo? {
        if (root == null) return null
        if (root.text?.toString() == label || root.contentDescription?.toString() == label) return root
        for (i in 0 until root.childCount) find(root.getChild(i), label)?.let { return it }
        return null
    }

    private fun node(label: String): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 5000
        do {
            instrumentation.waitForIdleSync()
            val found = find(automation.rootInActiveWindow, label)
            if (found != null) return found
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < deadline)
        error("Missing accessible label: $label")
    }

    private fun control(label: String): AccessibilityNodeInfo {
        var item = node(label)
        while (!item.isClickable && item.parent != null) item = item.parent
        return item
    }

    private fun click(label: String) {
        assertTrue(label, control(label).performAction(AccessibilityNodeInfo.ACTION_CLICK))
        instrumentation.waitForIdleSync()
    }

    @Test fun cancelPreservesHistoryAndConfirmInvokesOnce() {
        val cleared = AtomicInteger()
        render { History(listOf("Sample entry"), null, {}, { cleared.incrementAndGet() }, {}) }
        click("Clear history")
        node("Clear diagnostic history?")
        click("Cancel")
        node("Sample entry")
        assertEquals(0, cleared.get())
        click("Clear history")
        node("Clear diagnostic history?")
        click("Clear history")
        node("Sample entry")
        assertEquals(1, cleared.get())
    }

    @Test fun emptyHistoryDisablesActions() {
        render { History(emptyList(), null, {}, {}, {}) }
        node("No diagnostic history")
        assertFalse(control("Clear history").isEnabled)
        assertFalse(control("Copy logs").isEnabled)
    }

    @Test fun permissionActionsDelegate() {
        val grants = AtomicInteger()
        val settings = AtomicInteger()
        render {
            PrivacyScreen(false, { grants.incrementAndGet() }, { settings.incrementAndGet() },
                {}, remember { SnackbarHostState() })
        }
        click("Grant permission")
        click("Open app settings")
        assertEquals(1, grants.get())
        assertEquals(1, settings.get())
    }

    private fun pullDown() {
        val bounds = Rect()
        automation.rootInActiveWindow.getBoundsInScreen(bounds)
        val start = SystemClock.uptimeMillis()
        for (step in 0..24) {
            val action = when (step) {
                0 -> MotionEvent.ACTION_DOWN
                24 -> MotionEvent.ACTION_UP
                else -> MotionEvent.ACTION_MOVE
            }
            val e = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action,
                bounds.exactCenterX(), bounds.top + bounds.height() * (.22f + step * .026f), 0)
            e.source = InputDevice.SOURCE_TOUCHSCREEN
            instrumentation.sendPointerSync(e)
            e.recycle()
            SystemClock.sleep(16)
        }
        automation.waitForIdle(300, 5000)
    }

    @Test fun bothRefreshActionsDelegateAndBackPreservesContent() {
        val requests = AtomicInteger()
        val state = AppState(hasBluetoothPermission = true)
        val refresh: () -> Unit = { state.requestRefresh { requests.incrementAndGet() } }
        render {
            var page by remember { mutableStateOf(Page.MAIN) }
            if (page == Page.MAIN) ManagerScreen(state, {}, {}, refresh, {}, { _, _ -> },
                { _, _ -> }, { page = Page.SETTINGS }, {})
            else SettingsScreen(UiPreferences(), state, {}, {}, refresh,
                { page = page.parent }, remember { SnackbarHostState() })
        }
        node("No audio device connected")
        pullDown()
        assertEquals(1, requests.get())
        click("Settings")
        click("Refresh devices")
        assertEquals(2, requests.get())
        click("Back")
        node("No audio device connected")
    }

    @Test fun themeAndAboutUseSelectedModeAndSameVersion() {
        render {
            var page by remember { mutableStateOf(Page.SETTINGS) }
            var settings by remember { mutableStateOf(UiPreferences()) }
            LDACManagerTheme(settings.dark(false)) {
                val host = remember { SnackbarHostState() }
                if (page == Page.SETTINGS) SettingsScreen(settings, AppState(), { settings = it },
                    { page = it }, {}, {}, host)
                else AboutScreen({}, host)
            }
        }
        click("Theme")
        node("Cancel")
        click("Dark")
        node("Dynamic colors")
        node("Dark")
        click(VERSION_LABEL)
        node("LDAC Manager")
        node(VERSION_LABEL)
    }

    @Test fun predictiveCancelThenCommitOncePerLevelAndReleaseRoot() {
        var page by mutableStateOf(Page.ABOUT)
        val progress = mutableFloatStateOf(0f)
        val commits = AtomicInteger()
        render {
            InternalBack(page, progress) {
                commits.incrementAndGet()
                page = page.parent
            }
            androidx.compose.material3.Text(page.name)
        }
        fun dispatch(action: androidx.activity.OnBackPressedDispatcher.() -> Unit) {
            activity!!.onActivity { it.onBackPressedDispatcher.action() }
            instrumentation.waitForIdleSync()
        }
        val event = BackEventCompat(0f, 0f, .7f, BackEventCompat.EDGE_LEFT)
        node("ABOUT")
        dispatch { dispatchOnBackStarted(event) }
        dispatch { dispatchOnBackProgressed(event) }
        assertEquals(.7f, progress.floatValue, .01f)
        dispatch { dispatchOnBackCancelled() }
        node("ABOUT")
        assertEquals(0, commits.get())
        assertEquals(0f, progress.floatValue, .01f)
        dispatch { dispatchOnBackStarted(event) }
        dispatch { onBackPressed() }
        node("SETTINGS")
        assertEquals(1, commits.get())
        dispatch { onBackPressed() }
        node("MAIN")
        assertEquals(2, commits.get())
        dispatch { assertFalse(hasEnabledCallbacks()) }
    }

    @Test fun backDismissesThemeBeforeSettings() {
        val commits = AtomicInteger()
        render {
            InternalBack(Page.SETTINGS, remember { mutableFloatStateOf(0f) }) { commits.incrementAndGet() }
            SettingsScreen(UiPreferences(), AppState(), { fail() }, {}, {}, {}, remember { SnackbarHostState() })
        }
        click("Theme")
        node("Cancel")
        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        node("Dynamic colors")
        assertEquals(0, commits.get())
    }

    @Test fun qualityContrastAcrossAppearanceModes() {
        val context = instrumentation.targetContext
        for (dynamic in listOf(false, true)) for (mode in 0..2) {
            val dark = mode != 0
            val colors = resolveScheme(dark, dynamic, mode == 2) {
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            val selected = colors.onSecondaryContainer.contrastWith(colors.secondaryContainer)
            val normal = colors.onSurface.contrastWith(colors.surfaceContainer)
            val muted = colors.onSurfaceVariant.contrastWith(colors.surfaceContainer)
            android.util.Log.i("LDACContrast", "dynamic=$dynamic mode=$mode selected=$selected normal=$normal muted=$muted")
            assertTrue(minOf(selected, normal, muted) >= 4.5f)
        }
    }

    @Test fun failedCleanupCanBeConfirmedEvenWithoutVisibleLogs() {
        val retries = AtomicInteger()
        render {
            History(emptyList(), "Try Clear again.", {}, { fail() }, {},
                com.ldacmanager.android.util.Cleanup.FAILED, { retries.incrementAndGet() })
        }
        node("No diagnostic history")
        assertFalse(control("Copy logs").isEnabled)
        assertTrue(control("Clear history").isEnabled)
        click("Clear history")
        node("Clear diagnostic history?")
        click("Clear history")
        node("No diagnostic history")
        assertEquals(1, retries.get())
    }

}
