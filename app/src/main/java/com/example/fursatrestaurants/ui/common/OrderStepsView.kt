//package com.example.fursatrestaurants.ui.common
//
//import android.content.Context
//import android.graphics.Typeface
//import android.graphics.drawable.GradientDrawable
//import android.text.format.DateFormat
//import android.util.AttributeSet
//import android.view.Gravity
//import android.widget.LinearLayout
//import android.widget.TextView
//import com.example.fursatrestaurants.R
//import com.example.fursatrestaurants.data.model.OrderStatus
//import com.example.fursatrestaurants.data.model.Order
//
//class OrderStepsView @JvmOverloads constructor(
//    context: Context,
//    attrs: AttributeSet? = null,
//) : LinearLayout(context, attrs) {
//
//    init {
//        orientation = VERTICAL
//    }
//
//    fun setStatus(status: OrderStatus) {
//        removeAllViews()
//        if (status == OrderStatus.REJECTED) {
//            addView(TextView(context).apply {
//                text = context.getString(R.string.order_rejected_customer)
//                setTextColor(context.getColor(R.color.danger))
//                textSize = 15f
//                typeface = Typeface.DEFAULT_BOLD
//                setPadding(dp(12), dp(10), dp(12), dp(10))
//                background = GradientDrawable().apply {
//                    cornerRadius = dp(12).toFloat()
//                    setColor(context.getColor(R.color.orange_soft))
//                }
//            })
//            return
//        }
//        val steps = OrderStatus.entries.filter { it != OrderStatus.REJECTED }
//        steps.forEachIndexed { index, step ->
//            addView(stepRow(index, step, status.ordinal, index == steps.lastIndex))
//        }
//    }
//
//    fun setOrder(order: Order) {
//        removeAllViews()
//        if (order.status == OrderStatus.REJECTED) {
//            addView(TextView(context).apply {
//                text = order.rejectionReason?.takeIf(String::isNotBlank)?.let {
//                    context.getString(R.string.order_rejected_reason_customer, it)
//                } ?: context.getString(R.string.order_rejected_customer)
//                setTextColor(context.getColor(R.color.danger))
//                textSize = 15f
//                typeface = Typeface.DEFAULT_BOLD
//                setPadding(dp(12), dp(10), dp(12), dp(10))
//                background = GradientDrawable().apply {
//                    cornerRadius = dp(12).toFloat()
//                    setColor(context.getColor(R.color.orange_soft))
//                }
//            })
//            return
//        }
//        val formatter = DateFormat.getTimeFormat(context)
//        val steps = OrderStatus.entries.filter { it != OrderStatus.REJECTED }
//        steps.forEachIndexed { index, step ->
//            val subtitle = when (step) {
//                OrderStatus.RECEIVED -> "Your order has been placed · ${formatter.format(order.createdAt)}"
//                OrderStatus.PREPARING -> if (order.status.ordinal >= step.ordinal) "Your food is being prepared" else "The kitchen will start preparing your food soon"
//                OrderStatus.READY -> {
//                    val readyAt = order.estimatedPrepMinutes?.let { order.createdAt + it * 60_000L }
//                    if (order.status.ordinal >= step.ordinal) "Food is ready for pickup" else readyAt?.let { "Estimated ${formatter.format(it)}" } ?: "Food will be ready for pickup"
//                }
//                OrderStatus.OUT_FOR_DELIVERY -> {
//                    val arrival = order.estimatedArrivalAt
//                    if (order.status.ordinal >= step.ordinal) {
//                        arrival?.let { "On the way to your location · ETA ${formatter.format(it)}" } ?: "On the way to your location"
//                    } else {
//                        arrival?.let { "Estimated delivery ${formatter.format(it)}" } ?: "Your order will be on its way soon"
//                    }
//                }
//                OrderStatus.DELIVERED -> if (order.status == OrderStatus.DELIVERED) "Enjoy your meal · ${formatter.format(order.updatedAt)}" else "Enjoy your meal!"
//                OrderStatus.REJECTED -> ""
//            }
//            addView(stepRow(index, step, order.status.ordinal, index == steps.lastIndex, subtitle))
//        }
//    }
//
//    private fun stepRow(index: Int, step: OrderStatus, current: Int, last: Boolean, subtitle: String? = null): LinearLayout {
//        val done = index < current
//        val active = index == current
//        val color = when {
//            done -> context.getColor(R.color.success)
//            active -> context.getColor(R.color.orange)
//            else -> context.getColor(R.color.step_upcoming)
//        }
//        val labelColor = if (index > current) context.getColor(R.color.muted) else context.getColor(R.color.ink)
//        val row = LinearLayout(context).apply {
//            orientation = HORIZONTAL
//            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
//        }
//        val rail = LinearLayout(context).apply {
//            orientation = VERTICAL
//            gravity = Gravity.CENTER_HORIZONTAL
//            layoutParams = LayoutParams(dp(28), LayoutParams.WRAP_CONTENT)
//        }
//        val dot = TextView(context).apply {
//            layoutParams = LayoutParams(dp(28), dp(28))
//            gravity = Gravity.CENTER
//            text = if (done) "✓" else "${index + 1}"
//            setTextColor(context.getColor(R.color.white))
//            textSize = 12f
//            typeface = Typeface.DEFAULT_BOLD
//            background = GradientDrawable().apply {
//                shape = GradientDrawable.OVAL
//                setColor(color)
//            }
//        }
//        rail.addView(dot)
//        if (!last) {
//            val line = android.view.View(context).apply {
//                layoutParams = LayoutParams(dp(2), dp(18)).apply { topMargin = dp(4) }
//                setBackgroundColor(if (done) context.getColor(R.color.success) else context.getColor(R.color.line))
//            }
//            rail.addView(line)
//        }
//        val labelContainer = LinearLayout(context).apply {
//            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
//                marginStart = dp(14)
//                topMargin = dp(4)
//            }
//            orientation = VERTICAL
//            addView(TextView(context).apply {
//                text = step.label
//                setTextColor(labelColor)
//                textSize = 15f
//                if (active || done) typeface = Typeface.DEFAULT_BOLD
//            })
//            if (!subtitle.isNullOrBlank()) addView(TextView(context).apply {
//                text = subtitle
//                setTextColor(context.getColor(R.color.muted))
//                textSize = 13f
//                setPadding(0, dp(3), 0, dp(4))
//            })
//        }
//        row.addView(rail)
//        row.addView(labelContainer)
//        return row
//    }
//
//    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
//}

package com.example.fursatrestaurants.ui.common

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.format.DateFormat
import android.util.AttributeSet
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ImageView
import android.graphics.PorterDuff
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.Order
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

        if (status == OrderStatus.PAYMENT_PENDING) {
            addMessage("Complete payment to confirm your order.", R.color.orange)
            return
        }

        if (status == OrderStatus.REJECTED) {
            addMessage(
                context.getString(R.string.order_rejected_customer),
                R.color.danger,
            )
            return
        }

        val steps = orderSteps()
        val currentStep = steps.indexOf(status).coerceAtLeast(0)

        steps.forEachIndexed { index, step ->
            addView(stepRow(index, step, currentStep, index == steps.lastIndex))
        }
    }

    fun setOrder(order: Order) {
        removeAllViews()

        if (order.status == OrderStatus.PAYMENT_PENDING) {
            addMessage("Waiting for payment confirmation.", R.color.orange)
            return
        }

        if (order.status == OrderStatus.REJECTED) {
            val rejectionMessage = order.rejectionReason
                ?.takeIf(String::isNotBlank)
                ?.let { context.getString(R.string.order_rejected_reason_customer, it) }
                ?: context.getString(R.string.order_rejected_customer)

            addMessage(rejectionMessage, R.color.danger)
            return
        }

        val formatter = DateFormat.getTimeFormat(context)
        val steps = orderSteps()
        val currentStep = steps.indexOf(order.status).coerceAtLeast(0)

        steps.forEachIndexed { index, step ->
            val subtitle = when (step) {
                OrderStatus.PAYMENT_PENDING -> "Waiting for payment confirmation."
                OrderStatus.RECEIVED ->
                    "Your order has been placed · ${formatter.format(order.createdAt)}"

                OrderStatus.PREPARING ->
                    if (currentStep >= index) {
                        "Your food is being prepared"
                    } else {
                        "The kitchen will start preparing your food soon"
                    }

                OrderStatus.READY -> {
                    val readyAt = order.estimatedPrepMinutes?.let {
                        order.createdAt + it * 60_000L
                    }

                    if (currentStep >= index) {
                        "Food is ready for pickup"
                    } else {
                        readyAt?.let { "Estimated ${formatter.format(it)}" }
                            ?: "Food will be ready for pickup"
                    }
                }

                OrderStatus.OUT_FOR_DELIVERY -> {
                    val arrival = order.estimatedArrivalAt

                    if (currentStep >= index) {
                        arrival?.let {
                            "On the way to your location · ETA ${formatter.format(it)}"
                        } ?: "On the way to your location"
                    } else {
                        arrival?.let {
                            "Estimated delivery ${formatter.format(it)}"
                        } ?: "Your order will be on its way soon"
                    }
                }

                OrderStatus.DELIVERED ->
                    if (order.status == OrderStatus.DELIVERED) {
                        "Enjoy your meal · ${formatter.format(order.updatedAt)}"
                    } else {
                        "Enjoy your meal!"
                    }

                OrderStatus.REJECTED -> ""
            }

            addView(
                stepRow(
                    index = index,
                    step = step,
                    current = currentStep,
                    last = index == steps.lastIndex,
                    subtitle = subtitle,
                ),
            )
        }
    }

    private fun orderSteps(): List<OrderStatus> =
        OrderStatus.entries.filter {
            it != OrderStatus.PAYMENT_PENDING &&
                    it != OrderStatus.REJECTED
        }

    private fun addMessage(message: String, colorRes: Int) {
        addView(TextView(context).apply {
            text = message
            setTextColor(context.getColor(colorRes))
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(context.getColor(R.color.orange_soft))
            }
        })
    }

    private fun stepRow(
        index: Int,
        step: OrderStatus,
        current: Int,
        last: Boolean,
        subtitle: String? = null,
    ): LinearLayout {
        val done = index < current
        val active = index == current

        val delivered = step == OrderStatus.DELIVERED && active
        val color = when {
            delivered -> context.getColor(R.color.success)
            done -> context.getColor(R.color.success)
            active -> context.getColor(R.color.orange)
            else -> context.getColor(R.color.step_upcoming)
        }

        val labelColor = if (index > current) {
            context.getColor(R.color.muted)
        } else {
            context.getColor(R.color.ink)
        }

        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT,
            )
        }

        val rail = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LayoutParams(dp(28), LayoutParams.WRAP_CONTENT)
        }

        val dot = ImageView(context).apply {
            layoutParams = LayoutParams(dp(32), dp(32))
            setPadding(dp(7), dp(7), dp(7), dp(7))
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageResource(stepIcon(step))
            setColorFilter(context.getColor(R.color.white), PorterDuff.Mode.SRC_IN)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
            }
        }

        rail.addView(dot)

        if (!last) {
            val line = android.view.View(context).apply {
                layoutParams = LayoutParams(dp(2), dp(18)).apply {
                    topMargin = dp(4)
                }
                setBackgroundColor(
                    if (done) {
                        context.getColor(R.color.success)
                    } else {
                        context.getColor(R.color.line)
                    },
                )
            }
            rail.addView(line)
        }

        val labelContainer = LinearLayout(context).apply {
            layoutParams = LayoutParams(
                0,
                LayoutParams.WRAP_CONTENT,
                1f,
            ).apply {
                marginStart = dp(14)
                topMargin = dp(4)
            }
            orientation = VERTICAL

            addView(TextView(context).apply {
                text = step.label
                setTextColor(labelColor)
                textSize = 15f
                if (active || done) {
                    typeface = Typeface.DEFAULT_BOLD
                }
            })

            if (!subtitle.isNullOrBlank()) {
                addView(TextView(context).apply {
                    text = subtitle
                    setTextColor(context.getColor(R.color.muted))
                    textSize = 13f
                    setPadding(0, dp(3), 0, dp(4))
                })
            }
        }

        row.addView(rail)
        row.addView(labelContainer)
        return row
    }

    private fun stepIcon(step: OrderStatus): Int = when (step) {
        OrderStatus.RECEIVED -> R.drawable.ic_step_received
        OrderStatus.PREPARING -> R.drawable.ic_step_preparing
        OrderStatus.READY -> R.drawable.ic_step_ready
        OrderStatus.OUT_FOR_DELIVERY -> R.drawable.ic_step_delivery
        OrderStatus.DELIVERED -> R.drawable.ic_step_delivered
        else -> R.drawable.ic_step_received
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
