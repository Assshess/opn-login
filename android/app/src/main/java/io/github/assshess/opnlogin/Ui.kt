package io.github.assshess.opnlogin

import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

/** Constructores de vistas compartidos por todas las pantallas. Todos los colores salen de res/values(-night)/colors.xml. */
object Ui {
    fun rounded(ctx: Context, color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = ctx.dp(radiusDp).toFloat()
    }

    fun label(ctx: Context, s: CharSequence, sp: Float = 14f, bold: Boolean = false, color: Int = R.color.text) =
        TextView(ctx).apply {
            text = s; textSize = sp; setTextColor(ctx.getColor(color))
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    /** Título de sección pequeño y en color de acento. */
    fun section(ctx: Context, s: String) = label(ctx, s.uppercase(), 12f, bold = true, color = R.color.accent).apply {
        setPadding(0, ctx.dp(24), 0, ctx.dp(6))
    }

    fun card(ctx: Context, s: CharSequence, bg: Int, fg: Int, onClick: (() -> Unit)? = null) =
        label(ctx, s, 14f, color = fg).apply {
            setPadding(ctx.dp(16), ctx.dp(12), ctx.dp(16), ctx.dp(12))
            background = rounded(ctx, ctx.getColor(bg), 16)
            if (onClick != null) setOnClickListener { onClick() }
        }

    fun button(ctx: Context, label: String, primary: Boolean, onClick: () -> Unit) = Button(ctx).apply {
        text = label
        isAllCaps = false
        gravity = Gravity.CENTER
        stateListAnimator = null
        setTextColor(ctx.getColor(if (primary) R.color.on_accent else R.color.text))
        background = rounded(ctx, ctx.getColor(if (primary) R.color.accent else R.color.surface), 24)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(52)).apply { topMargin = ctx.dp(12) }
        setOnClickListener { onClick() }
    }

    private fun ripple(ctx: Context) = ctx.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
        .let { a -> a.getDrawable(0).also { a.recycle() } }

    /** Fila de menú: título, subtítulo opcional y flecha. */
    fun menuRow(ctx: Context, title: String, subtitle: String?, onClick: () -> Unit): View {
        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            addView(label(ctx, title, 16f))
            if (subtitle != null) addView(label(ctx, subtitle, 13f, color = R.color.text2))
        }
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(4), ctx.dp(14), ctx.dp(4), ctx.dp(14))
            background = ripple(ctx)
            isClickable = true
            addView(texts)
            addView(label(ctx, "›", 22f, color = R.color.text2))
            setOnClickListener { onClick() }
        }
    }

    fun divider(ctx: Context) = View(ctx).apply {
        setBackgroundColor(ctx.getColor(R.color.divider))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(1))
    }

    /**
     * Estructura común de una pantalla: barra superior con título (y botón atrás si [back]) y contenido con scroll.
     * Devuelve la columna donde agregar las vistas.
     */
    fun screen(act: Activity, title: String, back: Boolean = true): LinearLayout {
        val content = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(act.dp(24), act.dp(8), act.dp(24), act.dp(24))
        }
        val header = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(act.dp(8), act.dp(8), act.dp(24), act.dp(4))
            if (back) addView(label(act, "←", 24f).apply {
                setPadding(act.dp(16), act.dp(8), act.dp(16), act.dp(8))
                contentDescription = "Atrás"
                background = ripple(act)
                setOnClickListener { act.finish() }
            }) else setPadding(act.dp(24), act.dp(8), act.dp(24), act.dp(4))
            addView(label(act, title, 22f, bold = true))
        }
        val root = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true // la app se dibuja de borde a borde en Android 15+
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            addView(header)
            addView(ScrollView(act).apply {
                isFillViewport = true
                addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        act.setContentView(root)
        return content
    }
}
