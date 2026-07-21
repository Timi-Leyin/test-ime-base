package com.example.myapp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.util.SparseIntArray
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View

class KeyboardKeysView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    data class Key(
        val label: String,
        val weight: Float = 1f,
        val highlighted: Boolean = false
    )

    var keys: List<Key> = emptyList()
        set(value) {
            field = value
            layoutKeys()
            invalidate()
        }

    var onKeyDown: ((key: Key, keyBounds: Rect) -> Unit)? = null
    var onKeyUp: ((key: Key) -> Unit)? = null
    var onAllKeysReleased: (() -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val keyGapPx = (2 * density).toInt()
    private val keyCornerPx = 8 * density
    private val keyBounds = mutableListOf<Rect>()
    private val pressedByPointer = SparseIntArray()

    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF455A64.toInt()
    }
    private val pressedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF6D7B8D.toInt()
    }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFEF6C00.toInt()
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, 16f, resources.displayMetrics
        )
    }

    private val keyRectF = RectF()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutKeys()
    }

    private fun layoutKeys() {
        keyBounds.clear()
        if (keys.isEmpty() || width == 0) return

        val available = (width - paddingLeft - paddingRight).toFloat()
        val totalWeight = keys.sumOf { it.weight.toDouble() }.toFloat()
        val top = paddingTop + keyGapPx
        val bottom = height - paddingBottom - keyGapPx

        var xCursor = paddingLeft.toFloat()
        for (key in keys) {
            val slot = available * (key.weight / totalWeight)
            val left = xCursor.toInt() + keyGapPx
            val right = (xCursor + slot).toInt() - keyGapPx
            keyBounds.add(Rect(left, top, right, bottom))
            xCursor += slot
        }
    }

    override fun onDraw(canvas: Canvas) {
        val fm = textPaint.fontMetrics
        val textBaselineOffset = (fm.descent + fm.ascent) / 2f

        for ((i, rect) in keyBounds.withIndex()) {
            val paint = when {
                isPressed(i) -> pressedPaint
                keys[i].highlighted -> highlightPaint
                else -> keyPaint
            }
            keyRectF.set(rect)
            canvas.drawRoundRect(keyRectF, keyCornerPx, keyCornerPx, paint)
            canvas.drawText(
                keys[i].label,
                rect.exactCenterX(),
                rect.exactCenterY() - textBaselineOffset,
                textPaint
            )
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val pointerIndex = event.actionIndex
                val pointerId = event.getPointerId(pointerIndex)
                val keyIndex = findKeyAt(
                    event.getX(pointerIndex).toInt(),
                    event.getY(pointerIndex).toInt()
                )
                if (keyIndex >= 0) {
                    pressedByPointer.put(pointerId, keyIndex)
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onKeyDown?.invoke(keys[keyIndex], keyBounds[keyIndex])
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val pointerId = event.getPointerId(event.actionIndex)
                val idx = pressedByPointer.indexOfKey(pointerId)
                if (idx >= 0) {
                    val keyIndex = pressedByPointer.valueAt(idx)
                    pressedByPointer.removeAt(idx)
                    if (keyIndex < keys.size) onKeyUp?.invoke(keys[keyIndex])
                    invalidate()
                }
                if (pressedByPointer.size() == 0) onAllKeysReleased?.invoke()
            }
            MotionEvent.ACTION_CANCEL -> {
                pressedByPointer.clear()
                onAllKeysReleased?.invoke()
                invalidate()
            }
            else -> return false
        }
        return true
    }

    private fun isPressed(keyIndex: Int): Boolean {
        for (i in 0 until pressedByPointer.size()) {
            if (pressedByPointer.valueAt(i) == keyIndex) return true
        }
        return false
    }

    private fun findKeyAt(x: Int, y: Int): Int {
        for ((i, rect) in keyBounds.withIndex()) {
            if (rect.contains(x, y)) return i
        }
        var closest = -1
        var closestDx = Int.MAX_VALUE
        for ((i, rect) in keyBounds.withIndex()) {
            val dx = when {
                x < rect.left -> rect.left - x
                x > rect.right -> x - rect.right
                else -> 0
            }
            if (dx < closestDx) {
                closestDx = dx
                closest = i
            }
        }
        val slack = keyBounds.firstOrNull()?.width() ?: 0
        return if (closestDx <= slack / 2) closest else -1
    }
}
