package com.audiofactory.poc

import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

object Th {
    var dark = true
    val bg get() = if (dark) 0xFF12171C.toInt() else 0xFFF4F6F5.toInt()
    val surface get() = if (dark) 0xFF1C242B.toInt() else 0xFFFFFFFF.toInt()
    val text get() = if (dark) 0xFFFFFFFF.toInt() else 0xFF14201B.toInt()
    val sub get() = if (dark) 0xFF9FB0BA.toInt() else 0xFF5C6B66.toInt()
    val primary = 0xFF0B6E4F.toInt()
    val accent = 0xFFF2C14E.toInt()
    val danger = 0xFFE5534B.toInt()
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun rect(color: Int, r: Float, stroke: Int = 0, sw: Int = 1): GradientDrawable {
    val d = GradientDrawable()
    d.setColor(color)
    d.cornerRadius = r
    if (stroke != 0) d.setStroke(sw, stroke)
    return d
}

fun parseCol(s: String, def: Int): Int = try {
    Color.parseColor(s)
} catch (e: Exception) {
    def
}

fun Context.tv(s: String, sp: Float = 15f, color: Int = Th.text, bold: Boolean = false): TextView {
    val t = TextView(this)
    t.text = s
    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    t.setTextColor(color)
    if (bold) t.setTypeface(t.typeface, Typeface.BOLD)
    t.gravity = Gravity.START or Gravity.CENTER_VERTICAL
    return t
}

fun Context.btn(s: String, filled: Boolean = true, onClick: () -> Unit): TextView {
    val t = tv(s, 14f, if (filled) 0xFFFFFFFF.toInt() else Th.text, true)
    t.gravity = Gravity.CENTER
    t.setPadding(dp(16), dp(10), dp(16), dp(10))
    t.background = if (filled) rect(Th.primary, dp(12).toFloat()) else rect(Th.surface, dp(12).toFloat(), Th.sub, dp(1))
    t.setOnClickListener { onClick() }
    return t
}

fun Context.mini(s: String, onClick: () -> Unit): TextView {
    val t = tv(s, 13f, Th.accent, true)
    t.gravity = Gravity.CENTER
    t.setPadding(dp(10), dp(8), dp(10), dp(8))
    t.setOnClickListener { onClick() }
    return t
}

fun Context.card(): LinearLayout {
    val l = LinearLayout(this)
    l.orientation = LinearLayout.VERTICAL
    l.setPadding(dp(14), dp(12), dp(14), dp(12))
    l.background = rect(Th.surface, dp(16).toFloat())
    return l
}

fun Context.hrow(): LinearLayout {
    val l = LinearLayout(this)
    l.orientation = LinearLayout.HORIZONTAL
    l.gravity = Gravity.CENTER_VERTICAL
    return l
}

fun Context.vcol(): LinearLayout {
    val l = LinearLayout(this)
    l.orientation = LinearLayout.VERTICAL
    return l
}

fun lp(w: Int = -1, h: Int = -2, weight: Float = 0f, s: Int = 0, t: Int = 0, e: Int = 0, b: Int = 0): LinearLayout.LayoutParams {
    val p = LinearLayout.LayoutParams(w, h, weight)
    p.topMargin = t
    p.bottomMargin = b
    p.marginStart = s
    p.marginEnd = e
    return p
}

fun Context.edit(hint: String, value: String, lines: Int = 1, onChange: (String) -> Unit): EditText {
    val e = EditText(this)
    e.hint = hint
    e.setText(value)
    e.setTextColor(Th.text)
    e.setHintTextColor(Th.sub)
    e.textSize = 15f
    e.background = rect(Th.bg, dp(10).toFloat(), Th.sub, dp(1))
    e.setPadding(dp(12), dp(10), dp(12), dp(10))
    if (lines > 1) {
        e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        e.minLines = lines
        e.gravity = Gravity.TOP or Gravity.START
    } else {
        e.setSingleLine(true)
    }
    e.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun afterTextChanged(s: Editable?) {
            onChange(s.toString())
        }
    })
    return e
}

fun Context.dlg(): AlertDialog.Builder = AlertDialog.Builder(
    this,
    if (Th.dark) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
)

fun Context.askText(title: String, initial: String, ok: (String) -> Unit) {
    val e = EditText(this)
    e.setText(initial)
    e.setSingleLine(true)
    dlg().setTitle(title).setView(e)
        .setPositiveButton("موافق") { _, _ ->
            val s = e.text.toString().trim()
            if (s.isNotEmpty()) ok(s)
        }
        .setNegativeButton("إلغاء", null)
        .show()
}

fun Context.confirm(msg: String, ok: () -> Unit) {
    dlg().setMessage(msg)
        .setPositiveButton("نعم") { _, _ -> ok() }
        .setNegativeButton("لا", null)
        .show()
}

fun Context.choose(title: String, items: List<String>, pick: (Int) -> Unit) {
    dlg().setTitle(title).setItems(items.toTypedArray<CharSequence>()) { _, w -> pick(w) }.show()
}

fun natural(a: String, b: String): Int {
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
        val ca = a[i]
        val cb = b[j]
        if (ca.isDigit() && cb.isDigit()) {
            var ie = i
            while (ie < a.length && a[ie].isDigit()) ie++
            var je = j
            while (je < b.length && b[je].isDigit()) je++
            val na = a.substring(i, ie).trimStart('0')
            val nb = b.substring(j, je).trimStart('0')
            if (na.length != nb.length) return na.length - nb.length
            val c = na.compareTo(nb)
            if (c != 0) return c
            i = ie
            j = je
        } else {
            val c = ca.lowercaseChar().compareTo(cb.lowercaseChar())
            if (c != 0) return c
            i++
            j++
        }
    }
    return (a.length - i) - (b.length - j)
}

fun fmtSize(b: Long): String =
    if (b < 1024 * 1024) "${b / 1024} KB" else String.format(java.util.Locale.US, "%.1f MB", b / 1048576.0)

fun fmtTime(ms: Long): String {
    val s = ms / 1000
    return "${s / 60}:${String.format(java.util.Locale.US, "%02d", s % 60)}"
}

class PreviewView(ctx: Context) : View(ctx) {
    var name = ""
    var mode = "dark"
    var primary = 0xFF0B6E4F.toInt()
    var accent = 0xFFF2C14E.toInt()
    var scale = 1f
    var corner = 16
    var rtl = true
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val d = resources.displayMetrics.density
        val dk = mode == "dark" || (mode == "system" && Th.dark)
        val bg = if (dk) 0xFF12171C.toInt() else 0xFFF4F6F5.toInt()
        val sf = if (dk) 0xFF1C242B.toInt() else 0xFFFFFFFF.toInt()
        val tx = if (dk) 0xFFFFFFFF.toInt() else 0xFF14201B.toInt()
        val sb = if (dk) 0xFF9FB0BA.toInt() else 0xFF5C6B66.toInt()
        val pw = 190 * d
        val ph = height - 12 * d
        val x0 = (width - pw) / 2f
        val y0 = 6 * d
        p.style = Paint.Style.FILL
        p.color = 0xFF050505.toInt()
        c.drawRoundRect(RectF(x0 - 5 * d, y0 - 5 * d, x0 + pw + 5 * d, y0 + ph + 5 * d), 28 * d, 28 * d, p)
        p.color = bg
        c.drawRoundRect(RectF(x0, y0, x0 + pw, y0 + ph), 23 * d, 23 * d, p)
        val l = x0 + 12 * d
        val r = x0 + pw - 12 * d
        p.textAlign = if (rtl) Paint.Align.RIGHT else Paint.Align.LEFT
        val ax = if (rtl) r else l
        fun txt(s: String, x: Float, y: Float, sz: Float, col: Int, bold: Boolean) {
            p.color = col
            p.textSize = sz * d * scale
            p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            c.drawText(s, x, y, p)
        }
        txt(if (name.isEmpty()) "..." else name, ax, y0 + 38 * d, 15f, tx, true)
        for (i in 0 until 3) {
            val w = 46 * d
            val x1 = if (rtl) r - i * (w + 6 * d) - w else l + i * (w + 6 * d)
            p.color = if (i == 0) primary else sf
            c.drawRoundRect(RectF(x1, y0 + 52 * d, x1 + w, y0 + 72 * d), 10 * d, 10 * d, p)
        }
        val rad = corner * d * 0.55f
        val titles = if (rtl) listOf("الملف الأول", "الملف الثاني", "الملف الثالث")
        else listOf("First track", "Second track", "Third track")
        for (i in 0 until 3) {
            val top = y0 + 84 * d + i * 46 * d
            p.color = sf
            c.drawRoundRect(RectF(l, top, r, top + 40 * d), rad, rad, p)
            val cx = if (rtl) r - 34 * d else l + 6 * d
            p.color = primary
            c.drawRoundRect(RectF(cx, top + 6 * d, cx + 28 * d, top + 34 * d), 6 * d, 6 * d, p)
            val tx0 = if (rtl) r - 40 * d else l + 40 * d
            txt(titles[i], tx0, top + 18 * d, 12f, if (i == 0) accent else tx, true)
            txt("...", tx0, top + 32 * d, 10f, sb, false)
        }
        val mt = y0 + ph - 50 * d
        p.color = sf
        c.drawRoundRect(RectF(x0 + 6 * d, mt, x0 + pw - 6 * d, mt + 40 * d), rad, rad, p)
        p.color = accent
        val pcx = if (rtl) x0 + 28 * d else x0 + pw - 28 * d
        c.drawCircle(pcx, mt + 20 * d, 10 * d, p)
    }
}
