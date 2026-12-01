// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import android.text.InputType
import android.view.inputmethod.EditorInfo
import helium314.keyboard.compat.AppWorkarounds
import helium314.keyboard.latin.InputAttributes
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
        originalInputType: Int,
        noLearning: Boolean = false,
        incognito: Boolean = false,
        settingEnabled: Boolean = true
    ) = FrostAutocorrectOverride.shouldOverride(
        originalInputType, noLearning, incognito, settingEnabled
    )

    private fun firefoxAdjust(inputType: Int) =
        AppWorkarounds.adjustInputType(inputType, "org.mozilla.firefox")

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

    @Test fun firefoxWorkaroundFieldStaysOff() {
        // What Firefox reports for a plain multi-line web field: multi-line + AUTO_CORRECT.
        val appReported = text(
            flags = InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_IME_MULTI_LINE or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
        )
        val adjusted = firefoxAdjust(appReported)
        assertTrue(adjusted != appReported, "the workaround should change this field")
        assertTrue(
            adjusted and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0,
            "the workaround injects NO_SUGGESTIONS for Firefox web fields"
        )
        assertTrue(FrostAutocorrectOverride.asksForNoSuggestions(adjusted))
        // The decision uses the app's original inputType, so the injected flags do not count.
        assertFalse(override(appReported), "a Firefox workaround field must keep composing off")
    }

    @Test fun firefoxWebEditTextAloneDoesNotUnlockTheOverride() {
        // The workaround can also add only WEB_EDIT_TEXT (AUTO_CORRECT already set).
        val appReported = text(
            flags = InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_IME_MULTI_LINE
        )
        val adjusted = firefoxAdjust(appReported)
        assertTrue(
            adjusted and InputType.TYPE_MASK_VARIATION == InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT,
            "the workaround injects WEB_EDIT_TEXT for Firefox web fields"
        )
        assertFalse(
            override(appReported),
            "WEB_EDIT_TEXT injected by the workaround alone must not unlock the override"
        )
    }

    @Test fun sameNoSuggestionsFieldFromANonFirefoxAppGoesOn() {
        val appReported = text(
            flags = InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        )
        // A non-Firefox package is not touched by AppWorkarounds.
        assertTrue(AppWorkarounds.adjustInputType(appReported, "com.google.android.youtube") == appReported)
        assertTrue(override(appReported), "the app's own NO_SUGGESTIONS still gets suggestions back")
    }

    @Test fun fieldInfoToastStillShowsTheOriginalInputType() {
        val appReported = text(
            flags = InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_IME_MULTI_LINE or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
        )
        val editorInfo = EditorInfo().apply {
            packageName = "org.mozilla.firefox"
            inputType = appReported
        }
        val attributes = InputAttributes(editorInfo, false, null)
        val info = attributes.getFieldInfoDebugString()
        assertTrue(
            info.contains("appReported=0x" + String.format("%08x", appReported)),
            "the toast must show the inputType the app reported: $info"
        )
        assertTrue(
            info.contains(InputAttributes.describeInputType(appReported)),
            "the toast must decode the original inputType: $info"
        )
    }
}
