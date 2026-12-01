// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class InputTypeUtilsTest {
    private fun editorInfo(inputType: Int, imeOptions: Int, actionLabel: String? = null) =
        EditorInfo().apply {
            this.inputType = inputType
            this.imeOptions = imeOptions
            this.actionLabel = actionLabel
        }

    private val multiline = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE

    @Test fun tapSendsActionHiddenBehindNoEnterAction() {
        val ei = editorInfo(multiline, EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION)
        assertEquals(EditorInfo.IME_ACTION_SEND, InputTypeUtils.getImeOptionsActionIdFromEditorInfo(ei, true))
        assertEquals(EditorInfo.IME_ACTION_NONE, InputTypeUtils.getImeOptionsActionIdFromEditorInfo(ei, false))
    }

    @Test fun tapSendsGoSearchAndSend() {
        for (action in listOf(
            EditorInfo.IME_ACTION_GO, EditorInfo.IME_ACTION_SEARCH, EditorInfo.IME_ACTION_SEND
        )) {
            val ei = editorInfo(multiline, action or EditorInfo.IME_FLAG_NO_ENTER_ACTION)
            assertEquals(action, InputTypeUtils.getImeOptionsActionIdFromEditorInfo(ei, true))
        }
    }

    @Test fun tapInsertsNewlineForTextViewAddedDoneOrNext() {
        // A plain multi-line EditText gets DONE (last field) or NEXT (non-last) plus
        // NO_ENTER_ACTION from Android's TextView, so these must still produce a newline.
        for (action in listOf(
            EditorInfo.IME_ACTION_DONE, EditorInfo.IME_ACTION_NEXT, EditorInfo.IME_ACTION_PREVIOUS
        )) {
            val ei = editorInfo(multiline, action or EditorInfo.IME_FLAG_NO_ENTER_ACTION)
            assertEquals(EditorInfo.IME_ACTION_NONE, InputTypeUtils.getImeOptionsActionIdFromEditorInfo(ei, true))
        }
    }

    @Test fun tapInsertsNewlineWhenAppHasNoRealAction() {
        for (action in listOf(EditorInfo.IME_ACTION_NONE, EditorInfo.IME_ACTION_UNSPECIFIED)) {
            val ei = editorInfo(multiline, action or EditorInfo.IME_FLAG_NO_ENTER_ACTION)
            assertEquals(EditorInfo.IME_ACTION_NONE, InputTypeUtils.getImeOptionsActionIdFromEditorInfo(ei, true))
        }
    }

    @Test fun noFlagKeepsExistingBehavior() {
        val ei = editorInfo(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEARCH)
        assertEquals(EditorInfo.IME_ACTION_SEARCH, InputTypeUtils.getImeOptionsActionIdFromEditorInfo(ei, true))
        assertEquals(EditorInfo.IME_ACTION_SEARCH, InputTypeUtils.getImeOptionsActionIdFromEditorInfo(ei, false))
    }

    @Test fun customLabelStillWinsWithoutNoEnterAction() {
        val ei = editorInfo(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_DONE, "Post")
        assertEquals(InputTypeUtils.IME_ACTION_CUSTOM_LABEL, InputTypeUtils.getImeOptionsActionIdFromEditorInfo(ei, true))
    }

    @Test fun realEditorActions() {
        assertTrue(InputTypeUtils.isRealEditorAction(EditorInfo.IME_ACTION_SEND))
        assertTrue(InputTypeUtils.isRealEditorAction(EditorInfo.IME_ACTION_GO))
        assertTrue(InputTypeUtils.isRealEditorAction(EditorInfo.IME_ACTION_SEARCH))
        assertFalse(InputTypeUtils.isRealEditorAction(EditorInfo.IME_ACTION_DONE))
        assertFalse(InputTypeUtils.isRealEditorAction(EditorInfo.IME_ACTION_NEXT))
        assertFalse(InputTypeUtils.isRealEditorAction(EditorInfo.IME_ACTION_PREVIOUS))
        assertFalse(InputTypeUtils.isRealEditorAction(EditorInfo.IME_ACTION_NONE))
        assertFalse(InputTypeUtils.isRealEditorAction(EditorInfo.IME_ACTION_UNSPECIFIED))
    }
}
