// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.text.InputType
import android.view.MotionEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodSubtype
import androidx.core.content.edit
import com.android.inputmethod.keyboard.ProximityInfo
import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.internal.DrawingProxy
import helium314.keyboard.keyboard.internal.KeyboardBuilder
import helium314.keyboard.keyboard.internal.KeyboardParams
import helium314.keyboard.keyboard.internal.TimerProxy
import helium314.keyboard.keyboard.internal.TouchPositionCorrection
import helium314.keyboard.keyboard.internal.UniqueKeysCache
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import helium314.keyboard.latin.RichInputMethodSubtype
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.SubtypeUtilsAdditional
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowLog
import java.util.Locale
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [
    ShadowInputMethodManager2::class,
    ShadowProximityInfo::class,
])
class EnterLongPressTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java)
    private val drawingProxy = Mockito.mock(DrawingProxy::class.java)
    private val timerProxy = TimerProxy.Adapter()
    private lateinit var listener: RecordingListener

    init {
        ShadowLog.setupLogging()
        ShadowLog.stream = System.out
    }

    @BeforeTest
    fun reset() {
        latinIME.prefs().edit { clear() }
        listener = RecordingListener()
        PointerTracker.init(
            RuntimeEnvironment.getApplication().obtainStyledAttributes(null, R.styleable.MainKeyboardView, 0, 0),
            timerProxy,
            drawingProxy
        )
        PointerTracker.setKeyboardActionListener(listener)
    }

    @Test fun longPressEnterWithSettingOnInsertsNewlineAndNeverTaps() {
        val keyboard = buildKeyboard(multilineEditorInfo())
        val enter = enterKey(keyboard, Constants.CODE_ENTER)
        val tracker = pressAndHold(keyboard, enter)

        assertEquals(listOf(Constants.CODE_ENTER), listener.longPressed)
        assertEquals(listOf(Constants.CODE_ENTER, KeyCode.SHIFT_ENTER), listener.pressed)
        assertEquals(listOf(KeyCode.SHIFT_ENTER), listener.codes)
        assertEquals(listOf(KeyCode.SHIFT_ENTER), listener.released)
        assertFalse(tracker.isInOperation()) // released without the tap's editor action
    }

    @Test fun longPressShiftEnterWithSettingOnAlsoInsertsNewline() {
        // A multi-line field in manual-shift state uses SHIFT_ENTER as the action key code.
        val keyboard = buildKeyboard(multilineEditorInfo(), KeyboardElement.ALPHABET_MANUAL_SHIFTED)
        val enter = enterKey(keyboard, KeyCode.SHIFT_ENTER)
        pressAndHold(keyboard, enter)

        assertEquals(listOf(KeyCode.SHIFT_ENTER), listener.longPressed)
        assertEquals(listOf(KeyCode.SHIFT_ENTER), listener.codes)
    }

    @Test fun longPressEnterWithSettingOffKeepsTheOldPopupPath() {
        setEnterTapSends(false)
        val keyboard = buildKeyboard(multilineEditorInfo())
        val enter = enterKey(keyboard, Constants.CODE_ENTER)
        val tracker = pressAndHold(keyboard, enter)

        assertEquals(listOf(Constants.CODE_ENTER), listener.longPressed)
        assertTrue(listener.codes.none { it == KeyCode.SHIFT_ENTER })
        assertTrue(tracker.isInOperation()) // the tap is still allowed to fire
        Mockito.verify(drawingProxy).showPopupKeysKeyboard(Mockito.eq(enter), Mockito.any())
    }

    @Test fun enterHasNoLongPressFlagWithSettingOffWhenThereAreNoPopups() {
        setEnterTapSends(false)
        val keyboard = buildKeyboard(passwordEditorInfo())
        val enter = enterKey(keyboard, Constants.CODE_ENTER)
        assertEquals(null, enter.popupKeys)
        assertFalse(enter.isLongPressEnabled)
    }

    @Test fun enterHasLongPressFlagWithSettingOnWhenThereAreNoPopups() {
        val keyboard = buildKeyboard(passwordEditorInfo())
        val enter = enterKey(keyboard, Constants.CODE_ENTER)
        assertEquals(null, enter.popupKeys)
        assertTrue(enter.isLongPressEnabled)
    }

    @Test fun flippingEnterTapSendsRebuildsCachedKeyboardsBothWays() {
        KeyboardLayoutSet.onKeyboardThemeChanged()
        val editorInfo = passwordEditorInfo()

        setEnterTapSends(false)
        val offKeyboard = buildLayoutSet(editorInfo).getKeyboard(KeyboardElement.ALPHABET)
        assertFalse(enterKey(offKeyboard, Constants.CODE_ENTER).isLongPressEnabled)
        assertSame(offKeyboard, buildLayoutSet(editorInfo).getKeyboard(KeyboardElement.ALPHABET))

        setEnterTapSends(true)
        val onKeyboard = buildLayoutSet(editorInfo).getKeyboard(KeyboardElement.ALPHABET)
        assertNotSame(offKeyboard, onKeyboard)
        assertTrue(enterKey(onKeyboard, Constants.CODE_ENTER).isLongPressEnabled)

        setEnterTapSends(false)
        val offAgainKeyboard = buildLayoutSet(editorInfo).getKeyboard(KeyboardElement.ALPHABET)
        assertNotSame(onKeyboard, offAgainKeyboard)
        assertFalse(enterKey(offAgainKeyboard, Constants.CODE_ENTER).isLongPressEnabled)
    }

    private fun buildLayoutSet(editorInfo: EditorInfo): KeyboardLayoutSet {
        val builder = KeyboardLayoutSet.Builder(latinIME, editorInfo, Settings.getValues())
        builder.setSubtype(RichInputMethodSubtype.get(subtype()))
        builder.setKeyboardGeometry(500, 300)
        return builder.build()
    }

    private fun setEnterTapSends(enabled: Boolean) {
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENTER_TAP_SENDS, enabled) }
    }

    private fun multilineEditorInfo() = EditorInfo().apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
    }

    private fun passwordEditorInfo() = EditorInfo().apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
    }

    private fun enterKey(keyboard: Keyboard, code: Int): Key {
        val key = keyboard.sortedKeys.single { it.code == code }
        assertNotNull(key)
        return key
    }

    private fun pressAndHold(keyboard: Keyboard, key: Key): PointerTracker {
        val tracker = PointerTracker.getPointerTracker(0)
        val detector = KeyDetector()
        detector.setKeyboard(keyboard, 0f, 0f)
        val x = key.x + key.width / 2
        val y = key.y + key.height / 2
        val downTime = 1000L
        sendMotionEvent(tracker, detector, downTime, downTime, MotionEvent.ACTION_DOWN, x, y)
        tracker.onLongPressed()
        sendMotionEvent(tracker, detector, downTime, downTime + 100, MotionEvent.ACTION_UP, x, y)
        return tracker
    }

    private fun sendMotionEvent(tracker: PointerTracker, detector: KeyDetector, downTime: Long,
                                eventTime: Long, action: Int, x: Int, y: Int) {
        val event = MotionEvent.obtain(downTime, eventTime, action, x.toFloat(), y.toFloat(), 0)
        try {
            tracker.processMotionEvent(event, detector)
        } finally {
            event.recycle()
        }
    }

    private fun buildKeyboard(editorInfo: EditorInfo,
                              element: KeyboardElement = KeyboardElement.ALPHABET): Keyboard {
        val layoutParams = KeyboardLayoutSet.Params()
        val editorInfoField = KeyboardLayoutSet.Params::class.java.getDeclaredField("editorInfo").apply { isAccessible = true }
        editorInfoField.set(layoutParams, editorInfo)
        val subtypeField = KeyboardLayoutSet.Params::class.java.getDeclaredField("subtype").apply { isAccessible = true }
        subtypeField.set(layoutParams, RichInputMethodSubtype.get(subtype()))
        val widthField = KeyboardLayoutSet.Params::class.java.getDeclaredField("keyboardWidth").apply { isAccessible = true }
        widthField.setInt(layoutParams, 500)
        val heightField = KeyboardLayoutSet.Params::class.java.getDeclaredField("keyboardHeight").apply { isAccessible = true }
        heightField.setInt(layoutParams, 300)

        val id = KeyboardId(element, layoutParams)
        val builder = KeyboardBuilder(latinIME, KeyboardParams(UniqueKeysCache.NO_CACHE))
        builder.load(id)
        return builder.build()
    }

    private fun subtype(): InputMethodSubtype =
        SubtypeUtilsAdditional.createEmojiCapableAdditionalSubtype(Locale.ENGLISH, "qwerty", true)
}

private class RecordingListener : KeyboardActionListener.Adapter() {
    val pressed = mutableListOf<Int>()
    val longPressed = mutableListOf<Int>()
    val released = mutableListOf<Int>()
    val codes = mutableListOf<Int>()

    override fun onPressKey(primaryCode: Int, repeatCount: Int, pointerCount: Int, hapticEvent: HapticEvent) {
        pressed.add(primaryCode)
    }

    override fun onLongPressKey(primaryCode: Int) {
        longPressed.add(primaryCode)
    }

    override fun onReleaseKey(primaryCode: Int, withSliding: Boolean) {
        released.add(primaryCode)
    }

    override fun onCodeInput(primaryCode: Int, x: Int, y: Int, isKeyRepeat: Boolean) {
        codes.add(primaryCode)
    }
}

@Implements(ProximityInfo::class)
class ShadowProximityInfo {
    @Implementation
    fun createNativeProximityInfo(tpc: TouchPositionCorrection): Long = 0
}
