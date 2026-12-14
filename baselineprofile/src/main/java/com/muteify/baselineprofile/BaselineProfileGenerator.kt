package com.muteify.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import java.util.regex.Pattern
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Walks the paths most people take on every launch: startup, the Home feed, Search and the
 * Library, scrolling each. What runs here is compiled ahead of time on install.
 *
 * Screens are found by their visible labels, in English or Portuguese, so the profile can be
 * generated on a device in either language. Run with `./gradlew :app:generateBaselineProfile`.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(packageName = PACKAGE, includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
        passOnboarding()
        scrollMain()
        openTab("Search|Buscar")
        scrollMain()
        openTab("Library|Biblioteca")
        scrollMain()
        openTab("Home|Início")
    }

    /** A fresh install opens on the welcome screen; its button leads to Home. */
    private fun MacrobenchmarkScope.passOnboarding() {
        val start = device.wait(Until.findObject(By.text(Pattern.compile("Get started|Começar"))), TIMEOUT_MS) ?: return
        start.click()
        device.waitForIdle()
    }

    /** Bottom bar entries carry their label as content description. */
    private fun MacrobenchmarkScope.openTab(labels: String) {
        val tab = device.wait(Until.findObject(By.desc(Pattern.compile(labels))), TIMEOUT_MS) ?: return
        tab.click()
        device.waitForIdle()
    }

    /** Flings the largest scrollable list down and back up, to exercise lazy layouts. */
    private fun MacrobenchmarkScope.scrollMain() {
        val list = device.wait(Until.findObject(By.scrollable(true)), TIMEOUT_MS) ?: return
        list.setGestureMargin(device.displayWidth / 5)
        repeat(2) { list.fling(Direction.DOWN) }
        list.fling(Direction.UP)
        device.waitForIdle()
    }

    private companion object {
        const val PACKAGE = "com.muteify.app"
        const val TIMEOUT_MS = 5_000L
    }
}
