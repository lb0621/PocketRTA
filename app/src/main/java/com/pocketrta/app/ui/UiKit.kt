package com.pocketrta.app.ui

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

object Ink {
    const val BG = 0xFF070A0F.toInt()
    const val PLOT = 0xFF0B1118.toInt()
    const val PANEL = 0xFF0E141D.toInt()
    const val PANEL_HI = 0xFF141D29.toInt()
    const val GRID = 0xFF1B2836.toInt()
    const val GRID_SOFT = 0xFF121C27.toInt()
    const val STROKE = 0xFF223142.toInt()
    const val TEXT = 0xFFE8EEF6.toInt()
    const val MUTED = 0xFF8394A8.toInt()
    const val DIM = 0xFF536377.toInt()
    const val ACCENT = 0xFF3AD6FF.toInt()
    const val ACCENT_DARK = 0xFF06202B.toInt()
    const val AMBER = 0xFFFFB454.toInt()
    const val WARN = 0xFFFF7A6B.toInt()
    const val LIVE = 0xFFF4F8FF.toInt()
}

object Fonts {
    val sans: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val mono: Typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
    val monoBold: Typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
}

fun Context.dp(v: Number): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).roundToInt()

fun Context.dpf(v: Number): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics)

fun Context.spf(v: Number): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v.toFloat(), resources.displayMetrics)

fun Context.roundedDrawable(
    fill: Int,
    radiusDp: Float,
    stroke: Int? = null,
    strokeDp: Float = 1f
): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    setColor(fill)
    cornerRadius = dpf(radiusDp)
    if (stroke != null) setStroke(dp(strokeDp).coerceAtLeast(1), stroke)
}

fun ripple(background: GradientDrawable, rippleColor: Int = 0x38FFFFFF): RippleDrawable =
    RippleDrawable(ColorStateList.valueOf(rippleColor), background, null)

fun Context.textView(
    text: CharSequence = "",
    sizeSp: Float = 13f,
    color: Int = Ink.TEXT,
    typeface: Typeface = Fonts.sans,
    gravity: Int = Gravity.CENTER_VERTICAL
): TextView = TextView(this).apply {
    this.text = text
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    setTextColor(color)
    this.typeface = typeface
    this.gravity = gravity
    includeFontPadding = false
    setLineSpacing(0f, 1.12f)
}

fun Context.pillButton(
    label: CharSequence,
    fill: Int,
    textColor: Int = Ink.TEXT,
    stroke: Int? = null,
    radiusDp: Float = 12f,
    sizeSp: Float = 13f,
    typeface: Typeface = Fonts.medium,
    horizontalPaddingDp: Int = 12,
    heightDp: Int = 44
): TextView {
    val tv = textView(label, sizeSp, textColor, typeface, Gravity.CENTER)
    tv.setPadding(dp(horizontalPaddingDp), 0, dp(horizontalPaddingDp), 0)
    tv.background = ripple(roundedDrawable(fill, radiusDp, stroke))
    tv.isClickable = true
    tv.isFocusable = true
    tv.minHeight = dp(heightDp)
    tv.layoutParams = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, dp(heightDp)
    )
    return tv
}

fun Context.sectionLabel(text: String): TextView = textView(
    text, 11f, Ink.MUTED, Fonts.medium, Gravity.CENTER_VERTICAL
).apply {
    letterSpacing = 0.08f
    setPadding(0, dp(10), 0, dp(5))
}

fun Context.inputBox(hint: String, inputType: Int = InputType.TYPE_CLASS_TEXT): EditText =
    EditText(this).apply {
        this.hint = hint
        this.inputType = inputType
        setTextColor(Ink.TEXT)
        setHintTextColor(Ink.DIM)
        textSize = 14f
        typeface = Fonts.mono
        setSingleLine(true)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = roundedDrawable(Ink.BG, 10f, Ink.STROKE, 1f)
        highlightColor = 0x443AD6FF
    }

data class PanelButton(
    val text: String,
    val fill: Int = Ink.PANEL_HI,
    val textColor: Int = Ink.TEXT,
    val stroke: Int? = Ink.STROKE,
    val dismissOnClick: Boolean = true,
    val onClick: () -> Unit
)

/**
 * Consistent dark rounded dialog. Content is placed in a scroll view sized to
 * about 60% of the screen height so it also works in landscape.
 */
fun Context.showPanelDialog(
    title: String,
    subtitle: String? = null,
    content: View,
    buttons: List<PanelButton>,
    scrollFraction: Float = 0.60f
): Dialog {
    val dialog = Dialog(this)
    dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
    val panel = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(16), dp(18), dp(14))
        background = roundedDrawable(Ink.PANEL, 18f, Ink.STROKE, 1f)
    }
    panel.addView(textView(title, 17f, Ink.TEXT, Fonts.medium, Gravity.CENTER_VERTICAL))
    if (!subtitle.isNullOrBlank()) {
        panel.addView(textView(subtitle, 11.5f, Ink.MUTED, Fonts.sans, Gravity.CENTER_VERTICAL).apply {
            setPadding(0, dp(4), 0, dp(2))
        })
    }
    val scroll = ScrollView(this).apply {
        isFillViewport = false
        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    val metrics = resources.displayMetrics
    // The scroll area must leave room for the status bar, title/subtitle and the
    // 42dp button row; otherwise the buttons get pushed off-screen in landscape.
    val reserved = dp(184)
    val maxScrollHeight = minOf(
        (metrics.heightPixels * scrollFraction).roundToInt(),
        (metrics.heightPixels - reserved).coerceAtLeast(dp(160))
    )
    panel.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, maxScrollHeight).apply {
        topMargin = dp(6)
    })
    val row = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.END or Gravity.CENTER_VERTICAL
    }
    buttons.forEachIndexed { i, b ->
        val btn = pillButton(b.text, b.fill, b.textColor, b.stroke, heightDp = 42, horizontalPaddingDp = 14)
        btn.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)).apply {
            if (i > 0) leftMargin = dp(8)
        }
        btn.setOnClickListener {
            b.onClick()
            if (b.dismissOnClick) dialog.dismiss()
        }
        row.addView(btn)
    }
    panel.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        topMargin = dp(10)
    })
    dialog.setContentView(panel)
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val width = (metrics.widthPixels - dp(28)).coerceAtMost(dp(520))
        setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }
    dialog.show()
    return dialog
}

fun Context.radioButton(text: String, checked: Boolean = false): android.widget.RadioButton =
    android.widget.RadioButton(this).apply {
        this.text = text
        this.isChecked = checked
        setTextColor(Ink.TEXT)
        textSize = 13.5f
        typeface = Fonts.sans
        buttonTintList = ColorStateList.valueOf(Ink.ACCENT)
        setPadding(0, dp(2), 0, dp(2))
        includeFontPadding = false
    }

fun Context.checkBox(text: String, checked: Boolean = false): android.widget.CheckBox =
    android.widget.CheckBox(this).apply {
        this.text = text
        this.isChecked = checked
        setTextColor(Ink.TEXT)
        textSize = 13.5f
        typeface = Fonts.sans
        buttonTintList = ColorStateList.valueOf(Ink.ACCENT)
        includeFontPadding = false
    }

fun Context.hintText(text: String, topDp: Int = 4, bottomDp: Int = 2): TextView =
    textView(text, 11.5f, Ink.MUTED, Fonts.sans, Gravity.TOP or Gravity.START).apply {
        setLineSpacing(dpf(2), 1f)
        setPadding(0, dp(topDp), 0, dp(bottomDp))
    }

fun LinearLayout.LayoutParams.withMargins(left: Int = 0, top: Int = 0, right: Int = 0, bottom: Int = 0): LinearLayout.LayoutParams {
    setMargins(left, top, right, bottom)
    return this
}
