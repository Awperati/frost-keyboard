// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.latin.utils

/**
 * Frost Keyboard autocorrect policy (docs/PLAN.md section 5): correct only a clear, small slip.
 * Pure functions, no state, so they are unit tested without the engine.
 *  - the candidate must be one edit away from what was typed (a missing, extra or wrong letter, or two letters swapped),
 *    or two edits for a long word, and never a different-length jump;
 *  - the candidate must be clearly ahead of the best rival: a near tie is left alone and shown in the bar instead.
 */
object FrostAutocorrectPolicy {
    /** The best candidate's score must beat the best rival's by this many percent. Tuned with the harness (docs/autocorrect). */
    @Volatile var marginPercent = 15

    /** Margin when the best rival is itself one slip away from what was typed (two real words could be meant): a guess there is wrong more often, so it needs a bigger lead. */
    @Volatile var ambiguousMarginPercent = 30

    /** Words this long or longer may be two edits away. */
    private const val LONG_WORD = 7

    /** Edits between the two words (insert, delete, replace, swap of two neighbours), ignoring case and apostrophes. */
    fun editDistance(a: String, b: String): Int {
        val x = a.lowercase().replace("'", "").replace("’", "")
        val y = b.lowercase().replace("'", "").replace("’", "")
        if (x == y) return 0
        val d = Array(x.length + 1) { IntArray(y.length + 1) }
        for (i in 0..x.length) d[i][0] = i
        for (j in 0..y.length) d[0][j] = j
        for (i in 1..x.length) for (j in 1..y.length) {
            val cost = if (x[i - 1] == y[j - 1]) 0 else 1
            var v = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && x[i - 1] == y[j - 2] && x[i - 2] == y[j - 1]) v = minOf(v, d[i - 2][j - 2] + 1)
            d[i][j] = v
        }
        return d[x.length][y.length]
    }

    /** Is the candidate close enough to the typed word to be swapped in without asking? */
    fun closeEnough(typed: String, candidate: String): Boolean {
        val distance = editDistance(typed, candidate)
        if (distance == 0) return true // only case or apostrophe differs: i -> I, dont -> don't
        if (distance == 1) return true
        return distance == 2 && typed.length >= LONG_WORD
    }

    /** Is the best candidate clearly ahead of the best rival (null: no rival)? */
    fun clearlyAhead(bestScore: Int, rivalScore: Int?, rivalIsCloseToo: Boolean = false): Boolean {
        if (rivalScore == null) return true
        if (rivalScore <= 0) return true
        val margin = if (rivalIsCloseToo) maxOf(marginPercent, ambiguousMarginPercent) else marginPercent
        return bestScore.toLong() * 100 >= rivalScore.toLong() * (100 + margin)
    }
}
