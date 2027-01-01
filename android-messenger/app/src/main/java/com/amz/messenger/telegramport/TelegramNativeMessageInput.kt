package com.amz.messenger.telegramport

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import org.telegram.ui.Components.EditTextBoldCursor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import org.telegram.messenger.AndroidUtilities

/**
 * Native Android message composer input with Telegram-like multi-line sizing.
 * The surrounding composer actions and message send pipeline remain owned by
 * Rozhinagram; this view only replaces the text-entry surface.
 */
@Composable
fun TelegramNativeMessageInput(
    value: String,
    selectionStart: Int,
    selectionEnd: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onValueChange: (String, Int, Int) -> Unit,
    onFocusChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val latestValueChange = rememberUpdatedState(onValueChange)
    val latestFocusChange = rememberUpdatedState(onFocusChanged)
    AndroidView(
        modifier = modifier,
        factory = {
            TelegramMessageEditText(it).apply {
                isEnabled = enabled
                setOnTextChanged { text, start, end ->
                    latestValueChange.value(text, start, end)
                }
                setOnFocusChangeListener { _, focused -> latestFocusChange.value(focused) }
                setValueFromCompose(value, selectionStart, selectionEnd)
            }
        },
        update = { editText ->
            editText.isEnabled = enabled
            editText.setOnTextChanged { text, start, end ->
                latestValueChange.value(text, start, end)
            }
            if (editText.text?.toString() != value) {
                editText.setValueFromCompose(value, selectionStart, selectionEnd)
            } else if (editText.hasFocus()) {
                editText.setSelectionSafely(selectionStart, selectionEnd)
            }
        }
    )
}

private class TelegramMessageEditText(context: Context) : EditTextBoldCursor(context) {
    private var suppressWatcher = false
    private var textChanged: ((String, Int, Int) -> Unit)? = null

    init {
        val dark = context.getSharedPreferences("amz_ui_preferences", Context.MODE_PRIVATE)
            .getBoolean("dark_theme", true)
        val surface = if (dark) 0xFF253341.toInt() else 0xFFF0F2F4.toInt()
        val foreground = if (dark) Color.WHITE else 0xFF202124.toInt()
        val hintColor = if (dark) 0xFF91A0AE.toInt() else 0xFF858B91.toInt()
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = AndroidUtilities.dp(23).toFloat()
            setColor(surface)
        }
        setTextColor(foreground)
        setHintColor(hintColor)
        setCursorColor(0xFF3390EC.toInt())
        setSupportRtlHint(true)
        hint = "پیام…"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(9), AndroidUtilities.dp(14), AndroidUtilities.dp(9))
        minLines = 1
        maxLines = 5
        setHorizontallyScrolling(false)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        textDirection = TEXT_DIRECTION_FIRST_STRONG
        textAlignment = TEXT_ALIGNMENT_VIEW_START
        inputType = android.text.InputType.TYPE_CLASS_TEXT or
            android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
            android.text.InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
        imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        isSingleLine = false
        setSelectAllOnFocus(false)
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (!suppressWatcher) {
                    val startSelection = selectionStart.coerceAtLeast(0)
                    val endSelection = selectionEnd.coerceAtLeast(startSelection)
                    textChanged?.invoke(s?.toString().orEmpty(), startSelection, endSelection)
                }
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
    }

    fun setOnTextChanged(callback: (String, Int, Int) -> Unit) {
        textChanged = callback
    }

    fun setValueFromCompose(value: String, start: Int, end: Int) {
        if (text?.toString() == value) {
            setSelectionSafely(start, end)
            return
        }
        suppressWatcher = true
        setText(value)
        suppressWatcher = false
        setSelectionSafely(start, end)
    }

    fun setSelectionSafely(start: Int, end: Int) {
        val length = text?.length ?: 0
        val safeStart = start.coerceIn(0, length)
        val safeEnd = end.coerceIn(safeStart, length)
        if (selectionStart != safeStart || selectionEnd != safeEnd) {
            try {
                setSelection(safeStart, safeEnd)
            } catch (_: IndexOutOfBoundsException) {
                setSelection(length)
            }
        }
    }

    override fun onTextChanged(text: CharSequence?, start: Int, lengthBefore: Int, lengthAfter: Int) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter)
    }
}
