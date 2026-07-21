package com.example.myapp

import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class KeyboardService : InputMethodService() {

    private enum class Mode { ABC, NUM, SYM }

    private lateinit var keyboardView: View
    private lateinit var row1: KeyboardKeysView
    private lateinit var row2: KeyboardKeysView
    private lateinit var row3: KeyboardKeysView
    private lateinit var row4: KeyboardKeysView

    private lateinit var keyPreviewText: TextView
    private var keyPreviewPopup: PopupWindow? = null

    private var mode = Mode.ABC
    private var isShift = false
    private var isCapsLock = false
    private var lastShiftTime = 0L
    private val handler = Handler(Looper.getMainLooper())
    private var backspaceRepeat: Runnable? = null

    private val row1Abc = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
    private val row2Abc = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
    private val row3Abc = listOf("z", "x", "c", "v", "b", "n", "m")

    private val row1Num = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    private val row2Num = listOf("@", "#", "$", "%", "&", "*", "(", ")", "!")
    private val row3Num = listOf("-", "+", "=", "/", ":", ";", "?")

    private val row1Sym = listOf("[", "]", "{", "}", "<", ">", "^", "*", "+", "=")
    private val row2Sym = listOf("_", "\\", "|", "~", "$", "\"", "'", "`", "@")
    private val row3Sym = listOf(".", ",", "!", "?", "#", "%", "&")

    private val labelShift = "S^"
    private val labelBackspace = "X-"
    private val labelEnter = "E#"
    private val labelSpace = "space"
    private val labelModeNum = "?123"
    private val labelModeAbc = "ABC"
    private val labelModeSym = "=\\<"

    override fun onCreateInputView(): View {
        keyboardView = layoutInflater.inflate(R.layout.keyboard_view, null)
        applyBottomInset(keyboardView)
        initKeyPreview()

        row1 = keyboardView.findViewById(R.id.keys_row_1)
        row2 = keyboardView.findViewById(R.id.keys_row_2)
        row3 = keyboardView.findViewById(R.id.keys_row_3)
        row4 = keyboardView.findViewById(R.id.keys_row_4)

        for (row in listOf(row1, row2, row3, row4)) {
            row.onKeyDown = { key, bounds -> handleKeyDown(key.label, bounds, row) }
            row.onKeyUp = { key -> handleKeyUp(key.label) }
            row.onAllKeysReleased = { hideKeyPreview() }
        }

        refreshRows()
        return keyboardView
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        mode = Mode.ABC
        isShift = false
        isCapsLock = false
        lastShiftTime = 0L
        refreshRows()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        stopBackspaceRepeat()
        hideKeyPreview()
        super.onFinishInputView(finishingInput)
    }

    override fun onDestroy() {
        stopBackspaceRepeat()
        hideKeyPreview()
        super.onDestroy()
    }

    private fun handleKeyDown(label: String, bounds: Rect, row: KeyboardKeysView) {
        when (label) {
            labelShift -> onShiftTapped()
            labelBackspace -> {
                performBackspace()
                startBackspaceRepeat()
            }
            labelEnter -> commitEnter()
            labelSpace -> commitAndConsumeShift(" ")
            labelModeNum -> switchMode(Mode.NUM)
            labelModeAbc -> switchMode(Mode.ABC)
            labelModeSym -> switchMode(Mode.SYM)
            else -> {
                commitAndConsumeShift(label)
                showKeyPreview(label, bounds, row)
            }
        }
    }

    private fun handleKeyUp(label: String) {
        if (label == labelBackspace) stopBackspaceRepeat()
    }

    private fun onShiftTapped() {
        when (mode) {
            Mode.ABC -> {
                val now = System.currentTimeMillis()
                if (now - lastShiftTime < 300L) {
                    isCapsLock = !isCapsLock
                    isShift = isCapsLock
                } else {
                    isShift = !isShift
                    isCapsLock = false
                }
                lastShiftTime = now
                refreshRows()
            }
            Mode.NUM -> switchMode(Mode.SYM)
            Mode.SYM -> switchMode(Mode.NUM)
        }
    }

    private fun switchMode(newMode: Mode) {
        mode = newMode
        isShift = false
        isCapsLock = false
        lastShiftTime = 0L
        refreshRows()
    }

    private fun commitAndConsumeShift(text: String) {
        currentInputConnection?.commitText(text, 1)
        if (isShift && !isCapsLock) {
            isShift = false
            refreshRows()
        }
    }

    private fun commitEnter() {
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo
        val imeOptions = info?.imeOptions ?: 0
        val action = imeOptions and EditorInfo.IME_MASK_ACTION
        val noEnterAction = imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        val insertNewline = noEnterAction ||
            action == EditorInfo.IME_ACTION_NONE ||
            action == EditorInfo.IME_ACTION_UNSPECIFIED

        if (insertNewline) {
            ic.commitText("\n", 1)
        } else {
            ic.performEditorAction(action)
        }
    }

    private fun performBackspace() {
        currentInputConnection?.deleteSurroundingText(1, 0)
    }

    private fun startBackspaceRepeat() {
        stopBackspaceRepeat()
        val runnable = object : Runnable {
            override fun run() {
                performBackspace()
                handler.postDelayed(this, 70L)
            }
        }
        backspaceRepeat = runnable
        handler.postDelayed(runnable, 300L)
    }

    private fun stopBackspaceRepeat() {
        backspaceRepeat?.let(handler::removeCallbacks)
        backspaceRepeat = null
    }

    private fun refreshRows() {
        val topThree = when (mode) {
            Mode.ABC -> listOf(row1Abc, row2Abc, row3Abc)
            Mode.NUM -> listOf(row1Num, row2Num, row3Num)
            Mode.SYM -> listOf(row1Sym, row2Sym, row3Sym)
        }
        val uppercase = mode == Mode.ABC && (isShift || isCapsLock)
        fun toKey(char: String) =
            KeyboardKeysView.Key(if (uppercase) char.uppercase() else char)

        row1.keys = topThree[0].map(::toKey)
        row2.keys = topThree[1].map(::toKey)

        val shiftLabel = when (mode) {
            Mode.ABC -> labelShift
            Mode.NUM -> labelModeSym
            Mode.SYM -> labelModeNum
        }
        val shiftHighlighted = mode == Mode.ABC && (isShift || isCapsLock)
        row3.keys = buildList {
            add(KeyboardKeysView.Key(shiftLabel, weight = 1.5f, highlighted = shiftHighlighted))
            addAll(topThree[2].map(::toKey))
            add(KeyboardKeysView.Key(labelBackspace, weight = 1.5f))
        }

        val modeLabel = if (mode == Mode.ABC) labelModeNum else labelModeAbc
        row4.keys = listOf(
            KeyboardKeysView.Key(modeLabel, weight = 1.5f),
            KeyboardKeysView.Key(","),
            KeyboardKeysView.Key(labelSpace, weight = 5f),
            KeyboardKeysView.Key("."),
            KeyboardKeysView.Key(labelEnter, weight = 1.5f)
        )
    }

    private fun applyBottomInset(view: View) {
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.navigationBars() or
                    WindowInsetsCompat.Type.systemGestures()
            )
            v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, bars.bottom)
            insets
        }
    }

    private fun initKeyPreview() {
        keyPreviewText = TextView(this).apply {
            gravity = Gravity.CENTER
            includeFontPadding = false
            minWidth = dpToPx(48)
            minHeight = dpToPx(56)
            setPadding(dpToPx(14), dpToPx(10), dpToPx(14), dpToPx(10))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(12).toFloat()
                setColor(0xFF5C6773.toInt())
                setStroke(dpToPx(1), 0xFF8A97A8.toInt())
            }
            elevation = dpToPx(8).toFloat()
        }

        keyPreviewPopup = PopupWindow(
            keyPreviewText,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            false
        ).apply {
            isTouchable = false
            isFocusable = false
            isClippingEnabled = false
            inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
            elevation = dpToPx(8).toFloat()
        }
    }

    private fun showKeyPreview(text: String, keyBounds: Rect, row: KeyboardKeysView) {
        if (text.isBlank()) return
        val popup = keyPreviewPopup ?: return

        keyPreviewText.text = text
        keyPreviewText.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )

        val xOffset = keyBounds.centerX() - keyPreviewText.measuredWidth / 2
        val yOffset = keyBounds.top - row.height - keyPreviewText.measuredHeight - dpToPx(8)

        hideKeyPreview()
        popup.showAsDropDown(row, xOffset, yOffset, Gravity.START)
    }

    private fun hideKeyPreview() {
        keyPreviewPopup?.dismiss()
    }

    private fun dpToPx(dp: Int): Int =
        (dp * resources.displayMetrics.density).toInt()
}
