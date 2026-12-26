// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard

import helium314.keyboard.keyboard.internal.KeyboardState
import helium314.keyboard.keyboard.internal.ShiftMode
import helium314.keyboard.keyboard.internal.KeyboardState.SwitchActions
import helium314.keyboard.latin.LatinIME
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/** Shift behaviour of the iPhone layout (docs/PLAN.md section 7): tap = one capital, double tap = caps lock, hold + other key = one capital, auto-caps. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class, ShadowProximityInfo::class])
class FrostShiftTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java) // sets up the settings the keyboard state reads

    private class Fake : SwitchActions {
        var shift = ShiftMode.UNSHIFT
        var timerRunning = false
        override fun setAlphabetKeyboard(shiftMode: ShiftMode) { shift = shiftMode }
        override fun setEmojiKeyboard() {}
        override fun setClipboardKeyboard() {}
        override fun setGifKeyboard() {}
        override fun setNumpadKeyboard() {}
        override fun setDpadKeyboard() {}
        override fun setSymbolsKeyboard() {}
        override fun setSymbolsShiftedKeyboard() {}
        override fun startDoubleTapShiftKeyTimer() { timerRunning = true }
        override fun popDoubleTapShiftKeyTimer(): Boolean { val r = timerRunning; timerRunning = false; return r }
        override fun cancelDoubleTapShiftKeyTimer() { timerRunning = false }
        override fun setOneHandedModeEnabled(enabled: Boolean) {}
        override fun switchOneHandedMode() {}
        override fun setFloatingKeyboardEnabled(enabled: Boolean) {}
    }

    private val shiftCode = helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode.SHIFT

    private fun newState(autoCaps: Int = 0): Pair<KeyboardState, Fake> {
        val fake = Fake()
        val state = KeyboardState(fake)
        state.onLoadKeyboard(autoCaps, null, false)
        return state to fake
    }

    private fun KeyboardState.tapShift() { onPressKey(shiftCode, 1, 0, null); onReleaseKey(shiftCode, false, 0, null) }

    @Test fun tapGivesOneCapitalAndTapAgainTurnsItOff() {
        val (s, f) = newState()
        assertEquals(ShiftMode.UNSHIFT, f.shift)
        s.tapShift()
        assertEquals(ShiftMode.MANUAL, f.shift)
        s.onReleaseKey('a'.code, false, 0, null) // typing a letter uses the capital up
        s.onUpdateShiftState(0, null)
        assertEquals(ShiftMode.UNSHIFT, f.shift)
    }

    @Test fun doubleTapIsCapsLockAndATapUnlocksIt() {
        val (s, f) = newState()
        s.tapShift()
        s.tapShift() // inside the double-tap window (the fake keeps the timer running)
        assertEquals(ShiftMode.LOCKED, f.shift)
        s.onUpdateShiftState(0, null)
        assertEquals(ShiftMode.LOCKED, f.shift) // typing does not drop caps lock
        s.tapShift()
        assertEquals(ShiftMode.UNSHIFT, f.shift)
    }

    @Test fun holdShiftAndTapALetterGivesOneCapitalThenBackToLower() {
        val (s, f) = newState()
        s.onPressKey(shiftCode, 1, 0, null)
        s.onPressKey('a'.code, 2, 0, null) // second finger down while shift is held
        s.onReleaseKey('a'.code, false, 0, null)
        s.onReleaseKey(shiftCode, false, 0, null)
        assertEquals(ShiftMode.UNSHIFT, f.shift)
    }

    @Test fun sentenceStartTurnsOnAutomaticCapitalAndTypingTurnsItOff() {
        val (s, f) = newState(autoCaps = android.text.TextUtils.CAP_MODE_SENTENCES)
        assertEquals(ShiftMode.AUTOMATIC, f.shift)
        s.onUpdateShiftState(0, null) // the first letter is typed, no capital wanted any more
        assertEquals(ShiftMode.UNSHIFT, f.shift)
        s.onUpdateShiftState(android.text.TextUtils.CAP_MODE_SENTENCES, null) // after ". "
        assertEquals(ShiftMode.AUTOMATIC, f.shift)
    }
}
