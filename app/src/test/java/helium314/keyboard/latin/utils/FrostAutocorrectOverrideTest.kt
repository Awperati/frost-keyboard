// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import android.text.InputType
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class FrostAutocorrectOverrideTest {
    private fun text(variation: Int = InputType.TYPE_TEXT_VARIATION_NORMAL, flags: Int = 0) =
        InputType.TYPE_CLASS_TEXT or variation or flags

    private fun override(
        inputType: Int,
        noLearning: Boolean = false,
        incognito: Boolean = false,
        settingEnabled: Boolean = true
    ) = FrostAutocorrectOverride.shouldOverride(inputType, noLearning, incognito, settingEnabled)

    // Values are the inputTypes a YouTube-like comment/chat box may report: a plain text field
    // that explicitly asks for no suggestions, plus the filter/web variations used by search and
    // browser comment boxes.
    private val fieldsAppsAskSuggestionsOff = listOf(
        "text + NO_SUGGESTIONS" to text(flags = InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS),
        "multi-line text + NO_SUGGESTIONS" to text(
            flags = InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        ),
        "multi-line text + CAP_SENTENCES + NO_SUGGESTIONS" to text(
            flags = InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        ),
        "short message + NO_SUGGESTIONS" to text(
            InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE,
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        ),
        "filter variation" to text(InputType.TYPE_TEXT_VARIATION_FILTER),
        "web edit text variation" to text(InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT),
        "multi-line web edit text" to text(
            InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT,
            InputType.TYPE_TEXT_FLAG_MULTI_LINE
        ),
    )

    private val sensitiveFields = listOf(
        "password" to text(InputType.TYPE_TEXT_VARIATION_PASSWORD),
        "visible password" to text(InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD),
        "web password" to text(InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD),
        "number password" to (
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        ),
        "email address" to text(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS),
        "web email address" to text(InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS),
        "URI / URL" to text(InputType.TYPE_TEXT_VARIATION_URI),
        "phonetic" to text(InputType.TYPE_TEXT_VARIATION_PHONETIC),
        "number class" to InputType.TYPE_CLASS_NUMBER,
        "phone class" to InputType.TYPE_CLASS_PHONE,
        "datetime class" to InputType.TYPE_CLASS_DATETIME,
        "TYPE_NULL" to InputType.TYPE_NULL,
    )

    @Test fun fieldsThatOnlyAskForNoSuggestionsAreOverridden() {
        for ((name, inputType) in fieldsAppsAskSuggestionsOff) {
            // The override is only meaningful when the field actually asks for no suggestions.
            val asks = FrostAutocorrectOverride.asksForNoSuggestions(inputType)
            assertTrue(asks, "$name should be seen as asking for no suggestions")
            assertTrue(override(inputType), "$name should get suggestions and autocorrect")
        }
    }

    @Test fun sensitiveFieldsKeepSuggestionsAndAutocorrectOff() {
        for ((name, inputType) in sensitiveFields) {
            assertTrue(
                FrostAutocorrectOverride.isSensitiveInputType(inputType),
                "$name must be treated as sensitive"
            )
            // Also with NO_SUGGESTIONS set, the sensitive variation must win.
            assertFalse(
                override(inputType or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS),
                "$name must not be overridden"
            )
        }
    }

    @Test fun privateAndIncognitoFieldsAreNeverOverridden() {
        val youTubeLike = text(flags = InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        assertFalse(override(youTubeLike, noLearning = true), "NO_PERSONALIZED_LEARNING fields stay off")
        assertFalse(override(youTubeLike, incognito = true), "incognito fields stay off")
    }

    @Test fun ordinaryTextFieldsWithoutARequestAreNotOverridden() {
        assertFalse(override(text()), "plain text does not ask for suggestions off")
        assertFalse(override(text(flags = InputType.TYPE_TEXT_FLAG_MULTI_LINE)), "plain multi-line is unchanged")
        assertFalse(override(text(flags = InputType.TYPE_TEXT_FLAG_AUTO_CORRECT)), "explicit autocorrect is unchanged")
    }

    @Test fun settingOffKeepsTheOldBehaviour() {
        for ((name, inputType) in fieldsAppsAskSuggestionsOff) {
            assertFalse(
                override(inputType, settingEnabled = false),
                "$name must be unchanged when the setting is off"
            )
        }
    }
}
