package com.audiofactory.poc

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.TextView

fun Context.chips(opts: List<Pair<String, String>>, cur: String, pick: (String) -> Unit): View {
    val hs = HorizontalScrollView(this)
    hs.isHorizontalScrollBarEnabled = false
    val row = hrow()
    hs.addView(row)
    val views = ArrayList<TextView>()
    fun style(sel: String) {
        for ((i, v) in views.withIndex()) {
            val on = opts[i].first == sel
            v.setTextColor(if (on) 0xFFFFFFFF.toInt() else Th.text)
            v.background = rect(if (on) Th.primary else Th.surface, dp(40).toFloat())
        }
    }
    for (o in opts) {
        val t = tv(o.second, 14f, Th.text, true)
        t.gravity = Gravity.CENTER
        t.setPadding(dp(16), dp(8), dp(16), dp(8))
        t.setOnClickListener {
            style(o.first)
            pick(o.first)
        }
        views.add(t)
        row.addView(t, lp(w = -2, e = dp(8)))
    }
    style(cur)
    return hs
}

fun Context.toggleChip(label: String, on0: Boolean, set: (Boolean) -> Unit): View {
    var on = on0
    val t = tv(label, 14f, Th.text, true)
    t.gravity = Gravity.CENTER
    t.setPadding(dp(16), dp(8), dp(16), dp(8))
    fun st() {
        t.setTextColor(if (on) 0xFFFFFFFF.toInt() else Th.text)
        t.background = rect(if (on) Th.primary else Th.surface, dp(40).toFloat())
    }
    st()
    t.setOnClickListener {
        on = !on
        st()
        set(on)
    }
    return t
}
