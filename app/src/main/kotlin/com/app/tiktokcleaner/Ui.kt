package com.app.tiktokcleaner

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

class Pal(
    val dark: Boolean, val id: Boolean, val bg: Int, val surface: Int, val surface2: Int,
    val stroke: Int, val text: Int, val sub: Int, val accent: Int, val accent2: Int, val cyan: Int
)

object Ui {
    val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    fun pal(c: Context): Pal {
        val sp = c.getSharedPreferences("aeryth", Context.MODE_PRIVATE)
        val id = when (sp.getInt("lang", -1)) {
            0 -> true
            1 -> false
            else -> Locale.getDefault().language.let { it == "in" || it == "id" }
        }
        val dark = when (sp.getInt("theme", 0)) {
            1 -> false
            2 -> true
            else -> (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        }
        fun k(s: String) = Color.parseColor(s)
        return if (dark) Pal(true, id, k("#08080B"), k("#121217"), k("#1A1A21"), k("#24242D"),
            k("#F5F5F7"), k("#8C8C98"), k("#FE2C55"), k("#FF5C7C"), k("#25F4EE"))
        else Pal(false, id, k("#F5F5F8"), k("#FFFFFF"), k("#F0F0F4"), k("#E2E2E9"),
            k("#121214"), k("#6B6B77"), k("#FE2C55"), k("#FF5C7C"), k("#0FB5AE"))
    }

    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density + 0.5f).toInt()

    fun shape(c: Context, color: Int, r: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(c, r).toFloat()
        if (stroke != null) setStroke(dp(c, 1), stroke)
    }

    fun grad(c: Context, p: Pal, r: Int) = GradientDrawable(
        GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(p.accent, p.accent2)
    ).apply { cornerRadius = dp(c, r).toFloat() }

    fun ripple(c: Context, p: Pal, d: Drawable, r: Int): Drawable = RippleDrawable(
        ColorStateList.valueOf(if (p.dark) 0x22FFFFFF else 0x22000000), d, shape(c, Color.WHITE, r))

    fun tv(c: Context, t: String, size: Float, color: Int, bold: Boolean = false) = TextView(c).apply {
        text = t
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    fun icon(c: Context, k: IconDrawable.Kind, color: Int, sz: Int) = ImageView(c).apply {
        setImageDrawable(IconDrawable(k, color))
        layoutParams = LinearLayout.LayoutParams(dp(c, sz), dp(c, sz))
    }

    fun segmented(
        c: Context, p: Pal, labels: List<String>, icons: List<IconDrawable.Kind?>,
        initial: Int, onSelect: (Int) -> Unit
    ): LinearLayout {
        val row = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            background = shape(c, p.surface2, 13)
            setPadding(dp(c, 4), dp(c, 4), dp(c, 4), dp(c, 4))
        }
        val segs = ArrayList<LinearLayout>()
        val texts = ArrayList<TextView>()
        val icos = ArrayList<IconDrawable?>()
        fun paint(sel: Int) {
            segs.forEachIndexed { i, seg ->
                val on = i == sel
                seg.background = if (on) grad(c, p, 10) else null
                texts[i].setTextColor(if (on) Color.WHITE else p.sub)
                texts[i].setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
                icos[i]?.setColor(if (on) Color.WHITE else p.sub)
            }
        }
        labels.forEachIndexed { i, label ->
            val seg = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dp(c, 4), dp(c, 10), dp(c, 4), dp(c, 10))
                layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
            }
            var d: IconDrawable? = null
            val kind = icons.getOrNull(i)
            if (kind != null) {
                d = IconDrawable(kind, p.sub)
                seg.addView(ImageView(c).apply {
                    setImageDrawable(d)
                    layoutParams = LinearLayout.LayoutParams(dp(c, 15), dp(c, 15)).apply { rightMargin = dp(c, 5) }
                })
            }
            val t = tv(c, label, 12f, p.sub)
            seg.addView(t)
            seg.setOnClickListener { paint(i); onSelect(i) }
            segs.add(seg); texts.add(t); icos.add(d)
            row.addView(seg)
        }
        paint(initial)
        return row
    }

    fun button(
        c: Context, p: Pal, label: String, kind: IconDrawable.Kind, filled: Boolean,
        h: Int = 48, weight: Float = 0f, onClick: () -> Unit
    ) = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        isClickable = true
        background = ripple(c, p, if (filled) grad(c, p, 14) else shape(c, p.surface2, 14, p.stroke), 14)
        layoutParams = if (weight > 0f) LinearLayout.LayoutParams(0, dp(c, h), weight).apply {
            rightMargin = dp(c, 8)
        } else LinearLayout.LayoutParams(MATCH, dp(c, h)).apply { topMargin = dp(c, 8) }
        addView(icon(c, kind, if (filled) Color.WHITE else p.accent, 18).apply {
            (layoutParams as LinearLayout.LayoutParams).rightMargin = dp(c, 8)
        })
        addView(tv(c, label, 14f, if (filled) Color.WHITE else p.text, true))
        setOnClickListener { onClick() }
    }
}