// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard

import helium314.keyboard.event.Event
import helium314.keyboard.keyboard.gif.GifStore
import helium314.keyboard.keyboard.internal.KeyboardState
import helium314.keyboard.keyboard.internal.KeyboardState.SwitchActions
import helium314.keyboard.keyboard.internal.ShiftMode
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.LatinIME
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Frost GIF panel: the GIF key opens and closes it, and only real GIFs within the size limit enter the library. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class, ShadowProximityInfo::class])
class FrostGifTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java) // sets up the settings the keyboard state reads

    private class Fake : SwitchActions {
        val shown = mutableListOf<String>()
        override fun setAlphabetKeyboard(shiftMode: ShiftMode) { shown.add("alpha") }
        override fun setEmojiKeyboard() { shown.add("emoji") }
        override fun setClipboardKeyboard() { shown.add("clipboard") }
        override fun setGifKeyboard() { shown.add("gif") }
        override fun setNumpadKeyboard() {}
        override fun setDpadKeyboard() {}
        override fun setSymbolsKeyboard() {}
        override fun setSymbolsShiftedKeyboard() {}
        override fun startDoubleTapShiftKeyTimer() {}
        override fun popDoubleTapShiftKeyTimer() = false
        override fun cancelDoubleTapShiftKeyTimer() {}
        override fun setOneHandedModeEnabled(enabled: Boolean) {}
        override fun switchOneHandedMode() {}
        override fun setFloatingKeyboardEnabled(enabled: Boolean) {}
    }

    private fun KeyboardState.press(code: Int) = onEvent(Event.createSoftwareKeypressEvent(code, 0, 0, 0, false), 0, null)

    @Test fun gifKeyOnTheEmojiPageOpensTheGifPanelAndAbcGoesBackToLetters() {
        val fake = Fake()
        val state = KeyboardState(fake)
        state.onLoadKeyboard(0, null, false)
        state.press(KeyCode.EMOJI)
        state.press(KeyCode.GIF)
        assertEquals("gif", fake.shown.last())
        state.press(KeyCode.ALPHA)
        assertEquals("alpha", fake.shown.last())
    }

    @Test fun gifKeyAgainClosesThePanel() {
        val fake = Fake()
        val state = KeyboardState(fake)
        state.onLoadKeyboard(0, null, false)
        state.press(KeyCode.EMOJI)
        state.press(KeyCode.GIF)
        state.press(KeyCode.GIF)
        assertEquals("emoji", fake.shown.last())
    }

    @Test fun headerCheck() {
        assertTrue(GifStore.isGif("GIF89a".toByteArray()))
        assertTrue(GifStore.isGif("GIF87a....".toByteArray()))
        assertFalse(GifStore.isGif("GIF88a".toByteArray()))
        assertFalse(GifStore.isGif(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0, 0, 0))) // a JPEG
        assertFalse(GifStore.isGif("GIF".toByteArray()))
        assertFalse(GifStore.isGif("GIF89a".toByteArray(), 5)) // only five bytes were read
    }

    private fun copy(bytes: ByteArray, max: Long): Pair<GifStore.Result, File> {
        val target = File.createTempFile("frostgif", ".gif")
        target.deleteOnExit()
        return GifStore.copyGif(ByteArrayInputStream(bytes), target, max) to target
    }

    @Test fun aGifIsCopiedWhole() {
        val bytes = "GIF89a".toByteArray() + ByteArray(200_000) { it.toByte() }
        val (result, file) = copy(bytes, 1_000_000)
        assertEquals(GifStore.Result.ADDED, result)
        assertTrue(file.readBytes().contentEquals(bytes))
    }

    @Test fun otherFilesAndTooBigGifsAreRefused() {
        assertEquals(GifStore.Result.NOT_A_GIF, copy("\u0089PNG\r\n\u001a\n".toByteArray(), 1_000_000).first)
        assertEquals(GifStore.Result.NOT_A_GIF, copy(ByteArray(0), 1_000_000).first)
        val big = "GIF89a".toByteArray() + ByteArray(2_000)
        assertEquals(GifStore.Result.TOO_BIG, copy(big, 1_000).first)
        assertEquals(GifStore.Result.ADDED, copy(big, big.size.toLong()).first) // exactly the limit is fine
    }

    @Test fun newestFirst() {
        val dir = createTempDirectory()
        val old = File(dir, "a.gif").apply { writeText("GIF89a"); setLastModified(1_000_000) }
        val new = File(dir, "b.gif").apply { writeText("GIF89a"); setLastModified(2_000_000) }
        assertEquals(listOf(new, old), GifStore.sortNewestFirst(listOf(old, new)))
        old.setLastModified(3_000_000) // sent again: moves to the front
        assertEquals(listOf(old, new), GifStore.sortNewestFirst(listOf(old, new)))
        dir.deleteRecursively()
    }

    @Test fun afterThePickerTheSameAppGetsTheGifPanelBackOnce() {
        GifStore.expectReturn("app.textline", 1_000)
        assertFalse(GifStore.takeReturn("com.other", 2_000)) // another app's field does not use it up
        assertTrue(GifStore.takeReturn("app.textline", 3_000))
        assertFalse(GifStore.takeReturn("app.textline", 4_000)) // only once
        GifStore.expectReturn("app.textline", 1_000)
        assertFalse(GifStore.takeReturn("app.textline", 1_000 + GifStore.RETURN_WINDOW_MS + 1)) // too late
        assertFalse(GifStore.takeReturn("app.textline", 1_000)) // and it is gone
    }

    private fun createTempDirectory(): File = kotlin.io.path.createTempDirectory("frostgif").toFile()
}
