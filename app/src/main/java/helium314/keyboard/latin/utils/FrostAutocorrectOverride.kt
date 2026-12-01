// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import android.text.InputType

/**
 * Decides whether Frost Keyboard should keep suggestions and autocorrect in a text field that
 * asks the keyboard to turn them off.
 *
 * Only native text fields that disable suggestions (NO_SUGGESTIONS) or that use the FILTER
 * variation are eligible. Web fields (WEB_EDIT_TEXT and the other web variations) are never
 * eligible, even when the app itself sets NO_SUGGESTIONS: such boxes are often username or
 * one-time-code fields, where suggestions and learning are wrong. Password, email, web address
 * (URI), phonetic, number, phone, datetime and private/incognito fields are never eligible
 * either, so the override can not leak into sensitive input.
 *
 * The decision is always made on the inputType the app reported itself, never on the one that
 * {@link helium314.keyboard.compat.AppWorkarounds} adjusted it to. For Firefox and forks that
 * workaround injects NO_SUGGESTIONS (and WEB_EDIT_TEXT) on purpose, because JS does not handle
 * the composing region well; those injected flags must not re-enable composing via this override.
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

    fun isWebVariation(inputType: Int): Boolean {
        if (inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return variation == InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
    }

    fun asksForNoSuggestions(inputType: Int): Boolean {
        if (inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
        // Web fields stay exactly as before, even when they set NO_SUGGESTIONS themselves.
        if (isWebVariation(inputType)) return false
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return (inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0 ||
            variation == InputType.TYPE_TEXT_VARIATION_FILTER
    }

    fun shouldOverride(
        originalInputType: Int,
        noLearning: Boolean,
        incognito: Boolean,
        settingEnabled: Boolean
    ): Boolean {
        if (!settingEnabled || noLearning || incognito) return false
        // This is what the app reported, before AppWorkarounds. Never use the adjusted
        // inputType here: its injected NO_SUGGESTIONS / WEB_EDIT_TEXT must not unlock composing.
        return asksForNoSuggestions(originalInputType) && !isSensitiveInputType(originalInputType)
    }
}
