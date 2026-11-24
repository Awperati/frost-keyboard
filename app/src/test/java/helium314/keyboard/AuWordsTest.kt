package helium314.keyboard

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The Australian word list (docs/PLAN.md, M4). Format checks now; M4 adds the engine check that none of these words is ever auto-corrected
 * (the autocorrect harness already types every one of them as a clean word and counts any change as a false correction).
 */
class AuWordsTest {
    private val words = File("src/main/assets/frost/au-words.txt").readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

    @Test fun listIsWellFormed() {
        assertTrue(words.size >= 90, "list has ${words.size} words")
        assertEquals(words.size, words.toSet().size, "duplicates: ${words.groupBy { it }.filter { it.value.size > 1 }.keys}")
        for (w in words) {
            assertEquals(w, w.lowercase(), "'$w' must be lowercase")
            assertTrue(w.all { it.isLetter() || it == '\'' }, "'$w' has a character other than letters and apostrophe")
        }
    }

    @Test fun ownerFlaggedWordsAreOnTheList() {
        // the clean words the stock engine broke in the M2 baseline (docs/BASELINE.md)
        for (w in listOf("smoko", "ute", "esky", "tradie", "bogan", "thx", "bottlo", "bday", "txt", "lol", "omg"))
            assertTrue(w in words, "'$w' is missing from the Australian word list")
    }
}
