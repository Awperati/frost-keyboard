// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard

import helium314.keyboard.latin.utils.FrostAutocorrectPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FrostAutocorrectPolicyTest {
    @Test fun editDistanceCountsOneForEachKindOfSlip() {
        assertEquals(0, FrostAutocorrectPolicy.editDistance("the", "The"))
        assertEquals(1, FrostAutocorrectPolicy.editDistance("teh", "the")) // swap
        assertEquals(1, FrostAutocorrectPolicy.editDistance("helo", "hello")) // missing letter
        assertEquals(1, FrostAutocorrectPolicy.editDistance("helllo", "hello")) // extra letter
        assertEquals(1, FrostAutocorrectPolicy.editDistance("hrllo", "hello")) // wrong letter
        assertEquals(0, FrostAutocorrectPolicy.editDistance("dont", "don't")) // apostrophe is free
        assertEquals(0, FrostAutocorrectPolicy.editDistance("im", "I'm"))
        assertEquals(3, FrostAutocorrectPolicy.editDistance("kitten", "sitting"))
    }

    @Test fun oneSlipIsCloseEnoughButABigJumpIsNot() {
        assertTrue(FrostAutocorrectPolicy.closeEnough("teh", "the"))
        assertTrue(FrostAutocorrectPolicy.closeEnough("cant", "can't"))
        assertTrue(FrostAutocorrectPolicy.closeEnough("i", "I"))
        assertFalse(FrostAutocorrectPolicy.closeEnough("hello", "yellow")) // 2 edits in a short word
        assertFalse(FrostAutocorrectPolicy.closeEnough("cat", "dog"))
    }

    @Test fun twoEditsOnlyForLongWords() {
        assertTrue(FrostAutocorrectPolicy.closeEnough("recieveed", "received")) // 2 edits, 9 letters
        assertFalse(FrostAutocorrectPolicy.closeEnough("recive", "receipt")) // 3 edits
        assertTrue(FrostAutocorrectPolicy.closeEnough("wrld", "world")) // 1 edit in a short word is fine
    }

    @Test fun aRivalThatIsAlsoOneSlipAwayNeedsABiggerLead() {
        FrostAutocorrectPolicy.marginPercent = 15
        val before = FrostAutocorrectPolicy.ambiguousMarginPercent
        FrostAutocorrectPolicy.ambiguousMarginPercent = 50
        try {
            assertTrue(FrostAutocorrectPolicy.clearlyAhead(1200, 1000, false)) // 20% is enough when the rival is a far-off word
            assertFalse(FrostAutocorrectPolicy.clearlyAhead(1200, 1000, true)) // but not when two real words could be meant
            assertTrue(FrostAutocorrectPolicy.clearlyAhead(1600, 1000, true))
        } finally { FrostAutocorrectPolicy.ambiguousMarginPercent = before }
    }

    @Test fun aNearTieIsLeftAlone() {
        FrostAutocorrectPolicy.marginPercent = 15
        assertTrue(FrostAutocorrectPolicy.clearlyAhead(1000, null))
        assertTrue(FrostAutocorrectPolicy.clearlyAhead(1200, 1000))
        assertFalse(FrostAutocorrectPolicy.clearlyAhead(1050, 1000))
        assertFalse(FrostAutocorrectPolicy.clearlyAhead(1000, 1000))
        assertTrue(FrostAutocorrectPolicy.clearlyAhead(1000, 0))
        assertTrue(FrostAutocorrectPolicy.clearlyAhead(Int.MAX_VALUE, Int.MAX_VALUE / 2)) // no overflow
    }
}
