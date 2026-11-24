package helium314.keyboard

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodSubtype
import helium314.keyboard.keyboard.Key.KeyParams
import helium314.keyboard.keyboard.KeyboardElement
import helium314.keyboard.keyboard.KeyboardId
import helium314.keyboard.keyboard.KeyboardLayoutSet
import helium314.keyboard.keyboard.internal.KeyboardBuilder
import helium314.keyboard.keyboard.internal.KeyboardParams
import helium314.keyboard.keyboard.internal.UniqueKeysCache
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.RichInputMethodSubtype
import helium314.keyboard.latin.utils.SubtypeUtilsAdditional
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Frost Keyboard: the iPhone layout and its long-press map (docs/PLAN.md sections 6 and 7), checked on the keyboards the app really builds.
 * Every row of the map below is one assertion. A new row found on a real iPhone is a new line here and in assets/locale_key_texts/en.txt.
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class, ShadowProximityInfo::class])
class FrostLayoutTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java)

    init {
        ShadowLog.setupLogging()
        ShadowLog.stream = System.out
    }

    /** Letters page: key -> the options in the order the popup shows them. Every letter not listed has no popup. */
    private val letterMap = mapOf(
        "a" to "à á â ä æ ã å ā", "c" to "ç ć č", "e" to "è é ê ë ē ė ę", "i" to "î ï í ī į ì", "l" to "ł", "n" to "ñ ń",
        "o" to "ô ö ò ó œ ø ō õ", "s" to "ß ś š", "u" to "û ü ù ú ū", "y" to "ÿ", "z" to "ž ź ż",
    )

    /** Numbers page (and the symbols page), see PLAN 6.2. */
    private val symbolMap = mapOf(
        "0" to "°", "-" to "– — •", "$" to "¢ £ € ¥ ₩ ₽", "&" to "§", "." to "…", "?" to "¿", "!" to "¡",
        "'" to "` ‘ ’", "\"" to "„ “ ” » «", "%" to "‰", "=" to "≠ ≈", "+" to "±", "<" to "≤ « ‹", ">" to "≥ » ›",
    )

    private fun build(element: KeyboardElement, locale: Locale = Locale.US): List<List<KeyParams>> {
        val subtype: InputMethodSubtype = SubtypeUtilsAdditional.createEmojiCapableAdditionalSubtype(locale, "qwerty", true)
        val layoutParams = KeyboardLayoutSet.Params()
        fun set(name: String, value: Any?) = KeyboardLayoutSet.Params::class.java.getDeclaredField(name).apply { isAccessible = true }.set(layoutParams, value)
        set("editorInfo", EditorInfo())
        set("subtype", RichInputMethodSubtype.get(subtype))
        set("keyboardWidth", 1080)
        set("keyboardHeight", 700)
        val builder = KeyboardBuilder(latinIME, KeyboardParams(UniqueKeysCache.NO_CACHE))
        builder.load(KeyboardId(element, layoutParams))
        builder.build()
        @Suppress("UNCHECKED_CAST")
        return KeyboardBuilder::class.java.getDeclaredField("keysInRows").apply { isAccessible = true }.get(builder) as List<List<KeyParams>>
    }

    private fun keyboardOf(element: KeyboardElement, locale: Locale = Locale.US, width: Int = 1080, height: Int = 700): helium314.keyboard.keyboard.Keyboard {
        val subtype: InputMethodSubtype = SubtypeUtilsAdditional.createEmojiCapableAdditionalSubtype(locale, "qwerty", true)
        val layoutParams = KeyboardLayoutSet.Params()
        fun set(name: String, value: Any?) = KeyboardLayoutSet.Params::class.java.getDeclaredField(name).apply { isAccessible = true }.set(layoutParams, value)
        set("editorInfo", EditorInfo()); set("subtype", RichInputMethodSubtype.get(subtype)); set("keyboardWidth", width); set("keyboardHeight", height)
        val builder = KeyboardBuilder(latinIME, KeyboardParams(UniqueKeysCache.NO_CACHE))
        builder.load(KeyboardId(element, layoutParams))
        return builder.build()
    }

    private fun rowsOf(e: KeyboardElement) = keyboardOf(e).sortedKeys.groupBy { it.y }.toSortedMap().values.map { r -> r.sortedBy { it.x } }
    private fun List<helium314.keyboard.keyboard.Key>.real() = filter { it.code != -10008 } // drop the invisible spacer keys

    /** Geometry in key units: 1 u = the width of a letter key. The numbers are the estimates of PLAN section 7; the measured iPhone values replace them later. */
    @Test fun alphabetGeometry() {
        val rows = rowsOf(KeyboardElement.ALPHABET)
        assertEquals(4, rows.size, "four rows")
        val u = rows[0][0].width.toFloat()
        assertEquals(10, rows[0].size); assertTrue(rows[0].all { it.width == rows[0][0].width }, "row 1: ten equal keys")
        assertEquals(9, rows[1].real().size, "row 2: nine letters")
        assertTrue(rows[1].real().all { it.width == rows[0][0].width })
        assertEquals(rows[0][0].x + (rows[0][1].x - rows[0][0].x) / 2, rows[1].real()[0].x, "row 2 is centred: half a key of space on each side")
        val r3 = rows[2].real()
        assertEquals(9, r3.size, "row 3: shift, seven letters, delete")
        assertTrue(r3.first().width / u in 1.2f..1.5f && r3.last().width / u in 1.2f..1.5f, "shift and delete are about 1.3 u: ${r3.first().width / u}")
        assertTrue(rows.all { r -> r.all { it.height == rows[0][0].height } }, "every key is the same height")
        val bottom = rows[3]
        assertEquals(3, bottom.size, "bottom row without emoji key: 123, space, return")
        assertTrue(bottom[0].width / u in 1.2f..1.5f, "123 is about 1.3 u")
        assertTrue(bottom[2].width / u in 2.2f..2.7f, "return is about 2.5 u: ${bottom[2].width / u}")
        assertTrue(bottom[1].width > 5 * u, "space is the widest key")
        assertEquals(1080 - 6, bottom.last().x + bottom.last().width, "the rows reach the right edge")
    }

    @Test fun numbersPageGeometry() {
        for (e in listOf(KeyboardElement.SYMBOLS, KeyboardElement.SYMBOLS_SHIFTED)) {
            val rows = rowsOf(e)
            val u = rows[0][0].width.toFloat()
            assertEquals(if (e == KeyboardElement.SYMBOLS) 4 else 4, rows.size, "four rows on $e")
            assertEquals(10, rows[0].size); assertEquals(10, rows[1].size)
            val r3 = rows[2].real()
            assertEquals(7, r3.size, "row 3 on $e: switch key, five symbols, delete")
            val mid = r3.subList(1, 6)
            assertTrue(mid.all { it.width == mid[0].width } && mid[0].width / u in 1.3f..1.7f, "five equal wide keys on $e: ${mid[0].width / u} u")
            assertTrue(r3.first().width / u in 1.2f..1.5f && r3.last().width == r3.first().width)
            assertEquals(1080 - 6, r3.last().x + r3.last().width)
            val bottom = rows[3]
            assertEquals(3, bottom.size, "bottom row on $e: ABC, space, return (no numpad key)")
        }
    }

    private fun popupsOf(k: KeyParams) = k.mPopupKeys?.mapNotNull { it.mLabel }?.joinToString(" ") ?: ""

    private fun letterKeys(rows: List<List<KeyParams>>) = rows.flatten().filter { (it.mLabel ?: "").length == 1 && it.mLabel!![0].isLetter() }

    @Test fun lettersHaveExactlyTheIphonePopups() {
        for (locale in listOf(Locale.US, Locale.UK, Locale("en", "AU"))) {
            val keys = letterKeys(build(KeyboardElement.ALPHABET, locale))
            assertEquals(26, keys.size, "26 letters for $locale")
            for (k in keys) assertEquals(letterMap[k.mLabel] ?: "", popupsOf(k), "popups of '${k.mLabel}' for $locale")
        }
    }

    @Test fun lettersGetNoDigitHints() {
        val keys = letterKeys(build(KeyboardElement.ALPHABET))
        for (k in keys) assertTrue(popupsOf(k).none { it.isDigit() }, "'${k.mLabel}' has a digit in its popup: ${popupsOf(k)}")
    }

    @Test fun numbersPageHasTheIphoneRowsAndPopups() {
        val rows = build(KeyboardElement.SYMBOLS)
        val labels = rows.map { r -> r.mapNotNull { it.mLabel }.filter { it.length == 1 } }
        assertEquals("1 2 3 4 5 6 7 8 9 0", labels[0].joinToString(" "), "row 1: digits")
        assertEquals("- / : ; ( ) $ & @ \"", labels[1].joinToString(" "), "row 2")
        assertEquals(". , ? ! '", labels[2].filter { it != "" }.joinToString(" "), "row 3 (between #+= and delete)")
        val byLabel = rows.flatten().filter { it.mLabel != null }.associateBy { it.mLabel!! }
        for ((key, options) in symbolMap) {
            val k = byLabel[key] ?: continue // keys that live on the other symbols page are checked there
            assertEquals(options, popupsOf(k), "popups of '$key' on the numbers page")
        }
        for (d in "123456789") assertEquals("", popupsOf(byLabel["$d"]!!), "digit $d has no popup")
    }

    @Test fun symbolsPageHasTheIphoneRows() {
        val rows = build(KeyboardElement.SYMBOLS_SHIFTED)
        val labels = rows.map { r -> r.mapNotNull { it.mLabel }.filter { it.length == 1 } }
        assertEquals("[ ] { } # % ^ * + =", labels[0].joinToString(" "), "row 1")
        assertEquals("_ \\ | ~ < > € £ ¥ •", labels[1].joinToString(" "), "row 2")
        assertEquals(". , ? ! '", labels[2].joinToString(" "), "row 3")
        val byLabel = rows.flatten().filter { it.mLabel != null }.associateBy { it.mLabel!! }
        for ((key, options) in symbolMap) {
            val k = byLabel[key] ?: continue
            assertEquals(options, popupsOf(k), "popups of '$key' on the symbols page")
        }
    }

    @Test fun shiftedLettersGetCapitalPopups() {
        for (element in listOf(KeyboardElement.ALPHABET_MANUAL_SHIFTED, KeyboardElement.ALPHABET_SHIFT_LOCKED, KeyboardElement.ALPHABET_AUTOMATIC_SHIFTED)) {
            val keys = letterKeys(build(element))
            assertEquals(26, keys.size)
            for (k in keys) {
                val expected = (letterMap[k.mLabel!!.lowercase()] ?: "").split(" ").filter { it.isNotEmpty() }.joinToString(" ") { if (it == "ß") "ẞ" else it.uppercase() } // ß becomes ẞ (capital sharp s): V on a real iPhone, see PLAN 6.1
                assertEquals(expected, popupsOf(k), "capital popups of '${k.mLabel}' on $element")
            }
        }
    }

    private fun functionalLabels(element: KeyboardElement) = build(element).flatten().mapNotNull { it.mLabel }

    @Test fun pageSwitchKeysSayWhatTheIphoneSays() {
        assertTrue("123" in functionalLabels(KeyboardElement.ALPHABET), "letters page: 123")
        val numbers = functionalLabels(KeyboardElement.SYMBOLS)
        assertTrue("#+=" in numbers, "numbers page: #+= in the third row, got $numbers")
        assertTrue("ABC" in numbers, "numbers page: ABC at the bottom left, got $numbers")
        val symbols = functionalLabels(KeyboardElement.SYMBOLS_SHIFTED)
        assertTrue("123" in symbols, "symbols page: 123 in the third row, got $symbols")
        assertTrue("ABC" in symbols, "symbols page: ABC at the bottom left, got $symbols")
    }

    @Test fun everyMapEntryIsCleanText() {
        val all = letterMap + symbolMap
        for ((key, options) in all) {
            val list = options.split(" ")
            assertEquals(list.size, list.toSet().size, "duplicate option on '$key'")
            assertTrue(list.none { it == key }, "'$key' repeats itself")
            for (o in list) assertTrue(o.codePointCount(0, o.length) == 1, "option '$o' on '$key' is not one character")
        }
    }
}
