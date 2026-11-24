// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.latin.suggestions

import helium314.keyboard.latin.SuggestedWords
import kotlin.test.Test
import kotlin.test.assertEquals

/** The three-slot bar: the word as typed shows in curly quotes when it is not a known word (docs/TRIAL.md item 6). */
class FrostBarTest {
    private fun quote(word: String?, typed: Boolean, valid: Boolean, style: Int = SuggestedWords.INPUT_STYLE_TYPING) =
        SuggestionStripLayoutHelper.quoteTypedWord(word, typed, valid, style)

    @Test fun anUnknownTypedWordIsQuoted() {
        assertEquals("\u201Cteh\u201D", quote("teh", typed = true, valid = false))
    }

    @Test fun aKnownTypedWordIsNotQuoted() = assertEquals("hello", quote("hello", typed = true, valid = true))

    @Test fun suggestionsAreNeverQuoted() = assertEquals("the", quote("the", typed = false, valid = false))

    @Test fun predictionsAreNeverQuoted() {
        assertEquals("the", quote("the", typed = true, valid = false, style = SuggestedWords.INPUT_STYLE_PREDICTION))
        assertEquals("the", quote("the", typed = true, valid = false, style = SuggestedWords.INPUT_STYLE_BEGINNING_OF_SENTENCE_PREDICTION))
    }

    @Test fun nothingIsQuotedTwiceAndEmptyStaysEmpty() {
        assertEquals("\u201Cteh\u201D", quote("\u201Cteh\u201D", typed = true, valid = false))
        assertEquals("", quote("", typed = true, valid = false))
        assertEquals(null, quote(null, typed = true, valid = false))
    }
}
