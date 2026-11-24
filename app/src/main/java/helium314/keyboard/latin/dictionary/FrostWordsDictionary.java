// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.latin.dictionary;

import android.content.Context;
import com.android.inputmethod.latin.BinaryDictionary;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import helium314.keyboard.latin.common.StringUtils;
import helium314.keyboard.latin.utils.Log;

/**
 * Frost Keyboard: the Australian word list (assets/frost/au-words.txt, docs/PLAN.md 5.3) as a small dictionary of its own.
 * Every word on the list is a known word: it is never auto-corrected and it shows up in suggestions. It uses the slot the stock keyboard had
 * for contact names (no contacts permission in this app), so every code path that already consults that slot (validity, suggestions) sees it.
 * The list is read from the app's own assets; nothing is read from or written to anywhere else.
 */
public class FrostWordsDictionary extends ExpandableBinaryDictionary {
    private static final String TAG = FrostWordsDictionary.class.getSimpleName();
    private static final String NAME = "frostwords";
    private static final String ASSET = "frost/au-words.txt";
    /** The main dictionary tops out at 255; common words sit around 150-200. A word of ours should beat a rare near-miss, not a common one. */
    static final int FREQUENCY = 140;

    protected FrostWordsDictionary(final Context context, final Locale locale, final File dictFile, final String name) {
        super(context, getDictName(name, locale, dictFile), locale, Dictionary.TYPE_CONTACTS, dictFile);
        reloadDictionaryIfRequired();
    }

    public static FrostWordsDictionary getDictionary(final Context context, final Locale locale, final File dictFile, final String dictNamePrefix) {
        return new FrostWordsDictionary(context, locale, dictFile, dictNamePrefix + NAME);
    }

    @Override
    public void loadInitialContentsLocked() {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(mContext.getAssets().open(ASSET), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                final String word = line.trim();
                if (word.isEmpty() || word.startsWith("#")) continue;
                final int length = StringUtils.codePointCount(word);
                if (length < 2 || length > MAX_WORD_LENGTH) continue;
                runGCIfRequiredLocked(true /* mindsBlockByGC */);
                addUnigramLocked(word, FREQUENCY, null /* shortcut */, 0 /* shortcutFreq */, false /* isNotAWord */,
                        false /* isPossiblyOffensive */, BinaryDictionary.NOT_A_VALID_TIMESTAMP);
            }
        } catch (final IOException e) {
            Log.e(TAG, "could not read the Australian word list", e);
        }
    }
}
