package com.ggervzsss.gasta.app

import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry

private const val DEVICE_FIXTURE = "com.ggervzsss.gasta.app.verification"
private const val DEBUG = "com.ggervzsss.gasta.app.debug"

internal fun expectedTestTarget() =
    if (InstrumentationRegistry.getArguments().getString("disposable") == "GastaVerification") DEVICE_FIXTURE
    else DEBUG

/** Check the actual target before an Activity rule has a chance to open the ledger.
 * On a phone, require both a dedicated package and the explicit fixture argument.
 */
internal fun requireFixtureDevice() {
    val target = InstrumentationRegistry.getInstrumentation().targetContext.packageName
    val optIn = InstrumentationRegistry.getArguments().getString("disposable")
    val fixture = target == DEVICE_FIXTURE && optIn == "GastaVerification"
    val emulator = target == DEBUG && optIn == "Gasta" && Build.HARDWARE in listOf("ranchu", "goldfish")
    check(fixture || emulator) { "Run in an isolated Gasta test install with matching instrumentation arguments." }
}

/** Compose can be idle while Android is still moving the field and button above the IME. */
internal fun awaitKeyboardResize() {
    InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(600, 5000)
}
