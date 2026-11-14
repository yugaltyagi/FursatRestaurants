package com.example.fursatrestaurants.ui.common

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.OrderStatus

class OrderStepsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    init {
        orientation = VERTICAL
    }

    fun setStatus(status: OrderStatus) {
        removeAllViews()
        if (status == OrderStatus.REJECTED) {
            addView(TextView(context).apply {
                text = context.getString(R.string.order_rejected_customer)
                setTextColor(context.getColor(R.color.danger))
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(context.getColor(R.color.orange_soft))
                }
            })
            return
        }
        val steps = OrderStatus.entries.filter { it != OrderStatus.REJECTED }
        steps.forEachIndexed { index, step ->
            addView(stepRow(index, step, status.ordinal, index == steps.lastIndex))
        }
    }

    private fun stepRow(index: Int, step: OrderStatus, current: Int, last: Boolean): LinearLayout {
        val done = index < current
        val active = index == current
        val color = when {
            done -> context.getColor(R.color.success)
            active -> context.getColor(R.color.orange)
            else -> context.getColor(R.color.step_upcoming)
        }
        val labelColor = if (index > current) context.getColor(R.color.muted) else context.getColor(R.color.ink)
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val rail = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LayoutParams(dp(28), LayoutParams.WRAP_CONTENT)
        }
        val dot = TextView(context).apply {
            layoutParams = LayoutParams(dp(28), dp(28))
            gravity = Gravity.CENTER
            text = if (done) "✓" else "${index + 1}"
            setTextColor(context.getColor(R.color.white))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
            }
        }
        rail.addView(dot)
        if (!last) {
            val line = android.view.View(context).apply {
                layoutParams = LayoutParams(dp(2), dp(18)).apply { topMargin = dp(4) }
                setBackgroundColor(if (done) context.getColor(R.color.success) else context.getColor(R.color.line))
            }
            rail.addView(line)
        }
        val label = TextView(context).apply {
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(14)
                topMargin = dp(4)
            }
            text = step.label
            setTextColor(labelColor)
            textSize = 15f
            if (active || done) typeface = Typeface.DEFAULT_BOLD
        }
        row.addView(rail)
        row.addView(label)
        return row
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
