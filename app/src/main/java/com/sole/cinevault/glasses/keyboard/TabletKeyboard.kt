package com.sole.cinevault.glasses.keyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.sole.cinevault.ui.theme.AmberCore
import kotlinx.coroutines.delay

private const val ALL_TEXT = 100_000

/** The whole text of the field in the glasses, or null when it can't be read. */
internal fun InputConnection.wholeText(): String? {
    val before = getTextBeforeCursor(ALL_TEXT, 0) ?: return null
    return before.toString() + getSelectedText(0)?.toString().orEmpty() + getTextAfterCursor(ALL_TEXT, 0)?.toString().orEmpty()
}

/** Replaces the field's text in one step, so the app sees a single change. */
internal fun InputConnection.replaceText(text: String) {
    beginBatchEdit()
    finishComposingText()
    setSelection(0, 0)
    deleteSurroundingText(0, ALL_TEXT)
    commitText(text, 1)
    endBatchEdit()
}

/**
 * One character back, or the selection. The old key press never arrived: Android drops key events
 * for a window without input focus, and the glasses window doesn't have it (B13-08).
 */
internal fun InputConnection.deleteBackwards(): Boolean =
    if (!getSelectedText(0).isNullOrEmpty()) commitText("", 1) else deleteSurroundingTextInCodePoints(1, 0)

internal fun isPasswordField(inputType: Int): Boolean {
    val variation = inputType and InputType.TYPE_MASK_VARIATION
    return when (inputType and InputType.TYPE_MASK_CLASS) {
        InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        else -> false
    }
}

private fun keyboardTypeFor(inputType: Int): KeyboardType = when {
    isPasswordField(inputType) -> if (inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_NUMBER)
        KeyboardType.NumberPassword else KeyboardType.Password
    inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_NUMBER -> KeyboardType.Number
    inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_PHONE -> KeyboardType.Phone
    inputType and InputType.TYPE_MASK_VARIATION == InputType.TYPE_TEXT_VARIATION_URI -> KeyboardType.Uri
    else -> KeyboardType.Text
}

private fun imeActionFor(options: Int): ImeAction = when (enterEditorAction(options)) {
    EditorInfo.IME_ACTION_SEARCH -> ImeAction.Search
    EditorInfo.IME_ACTION_GO -> ImeAction.Go
    EditorInfo.IME_ACTION_SEND -> ImeAction.Send
    EditorInfo.IME_ACTION_NEXT -> ImeAction.Next
    else -> ImeAction.Done
}

/**
 * B13-08: a field opened in the glasses is typed on the tablet with the person's own keyboard
 * (Gboard, SwiftKey, any). The tablet field is an ordinary local one, so suggestions, swipe, delete,
 * selection and paste are the keyboard's own; its text is mirrored to the field in the glasses.
 * Nothing typed is stored or logged.
 */
@Composable
internal fun TabletKeyboardField(modifier: Modifier = Modifier) {
    val session = GlassesKeyboardState.session ?: return
    fun ownsInput() = GlassesKeyboardState.session === session && GlassesKeyboardState.onTablet
    if (!GlassesKeyboardState.onTablet) {
        TextButton(modifier = modifier, onClick = { if (GlassesKeyboardState.session === session) GlassesKeyboardState.onTablet = true }) {
            Text("Type with my keyboard", color = AmberCore)
        }
        return
    }
    var mirrored by remember(session) { mutableStateOf(session.connection.wholeText().orEmpty()) }
    var value by remember(session) { mutableStateOf(TextFieldValue(mirrored, TextRange(mirrored.length))) }
    val focus = remember(session) { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(session) {
        withFrameNanos { }
        if (!ownsInput()) return@LaunchedEffect
        focus.requestFocus()
        keyboard?.show()
        // The app can change the field itself (its clear button, a suggestion). Follow that.
        // Its answer lags behind our own typing, so only a difference that stays counts.
        var seen: String? = null
        while (true) {
            delay(500)
            if (!ownsInput()) return@LaunchedEffect
            val remote = session.connection.wholeText() ?: continue
            if (remote == mirrored) seen = null
            else if (remote == seen) {
                seen = null
                mirrored = remote
                if (value.text != remote) value = TextFieldValue(remote, TextRange(remote.length))
            } else seen = remote
        }
    }
    val type = session.info.inputType
    val multiline = type and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0
    Row(
        modifier = modifier.widthIn(max = 720.dp).fillMaxWidth()
            .background(Color(0xF20B0F14), RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = edit@{ next ->
                if (!ownsInput()) return@edit
                val changed = next.text != value.text
                value = next
                if (changed) {
                    session.connection.replaceText(next.text)
                    mirrored = next.text
                }
            },
            label = { Text("Typing on the glasses") },
            singleLine = !multiline,
            visualTransformation = if (isPasswordField(type)) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardTypeFor(type),
                imeAction = if (multiline) ImeAction.Default else imeActionFor(session.info.imeOptions)),
            keyboardActions = KeyboardActions(onAny = {
                if (ownsInput()) {
                    session.connection.performEditorAction(enterEditorAction(session.info.imeOptions))
                    if (ownsInput()) keyboard?.hide()
                }
            }),
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                focusedLabelColor = AmberCore, focusedBorderColor = AmberCore, cursorColor = AmberCore),
            modifier = Modifier.weight(1f).focusRequester(focus),
        )
        TextButton(onClick = { if (ownsInput()) { keyboard?.hide(); GlassesKeyboardState.onTablet = false } }) {
            Text("Use glasses keys", color = Color.White)
        }
    }
}
