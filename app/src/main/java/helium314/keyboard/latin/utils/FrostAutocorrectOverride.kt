// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import android.text.InputType

/**
 * Decides whether Frost Keyboard should keep suggestions and autocorrect in a text field that
 * asks the keyboard to turn them off.
 *
 * Only fields that disable suggestions (NO_SUGGESTIONS) or that use a variation where
 * suggestions are commonly unwanted (FILTER, WEB_EDIT_TEXT) are eligible. Password, email,
 * web address (URI), phonetic, number, phone, datetime and private/incognito fields are never
 * eligible, so the override can not leak into sensitive input.
 */
object FrostAutocorrectOverride {
    fun isSensitiveInputType(inputType: Int): Boolean {
        if (inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return true
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return InputTypeUtils.isAnyPasswordInputType(inputType) ||
            variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_URI ||
            variation == InputType.TYPE_TEXT_VARIATION_PHONETIC
    }

    fun asksForNoSuggestions(inputType: Int): Boolean {
        if (inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return (inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0 ||
            variation == InputType.TYPE_TEXT_VARIATION_FILTER ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT
    }

    fun shouldOverride(
        inputType: Int,
        noLearning: Boolean,
        incognito: Boolean,
        settingEnabled: Boolean
    ): Boolean {
        if (!settingEnabled || noLearning || incognito) return false
        return asksForNoSuggestions(inputType) && !isSensitiveInputType(inputType)
    }
}
