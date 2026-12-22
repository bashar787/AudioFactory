package com.audiofactory.poc

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var repo: Repo

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = Repo(this)
    }

    override fun onResume() {
        super.onResume()
        Th.dark = getSharedPreferences("factory", MODE_PRIVATE).getBoolean("dark", true)
        render()
    }

    private fun stat(label: String, value: String): LinearLayout {
        val c = card()
        c.gravity = Gravity.CENTER
        c.addView(tv(value, 18f, Th.accent, true))
        c.addView(tv(label, 11f, Th.sub))
        return c
    }

    private fun render() {
        window.statusBarColor = Th.bg
        window.navigationBarColor = Th.bg
        var f = 0
        if (!Th.dark) {
            f = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            if (Build.VERSION.SDK_INT >= 26) f = f or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        window.decorView.systemUiVisibility = f

        val sv = ScrollView(this)
        sv.setBackgroundColor(Th.bg)
        sv.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val col = vcol()
        col.setPadding(dp(16), dp(36), dp(16), dp(24))
        sv.addView(col)

        val head = hrow()
        head.addView(tv("مصنع التطبيقات الصوتية", 22f, Th.text, true), lp(w = 0, weight = 1f))
        head.addView(btn(if (Th.dark) "الوضع الفاتح" else "الوضع الداكن", false) {
            val d = !Th.dark
            getSharedPreferences("factory", MODE_PRIVATE).edit().putBoolean("dark", d).apply()
            Th.dark = d
            render()
        })
        col.addView(head, lp())

        val ps = repo.list()
        var files = 0
        var bytes = 0L
        var built = 0
        for (p in ps) {
            files += p.tracks.size
            bytes += repo.size(p)
            built += p.builds
        }
        val r1 = hrow()
        r1.addView(stat("المشاريع", ps.size.toString()), lp(w = 0, weight = 1f, e = dp(8)))
        r1.addView(stat("التطبيقات المنشأة", built.toString()), lp(w = 0, weight = 1f, e = dp(8)))
        r1.addView(stat("الملفات الصوتية", files.toString()), lp(w = 0, weight = 1f))
        col.addView(r1, lp(t = dp(16)))
        val r2 = hrow()
        r2.addView(stat("حجم المشاريع", fmtSize(bytes)), lp(w = 0, weight = 1f, e = dp(8)))
        r2.addView(stat("المساحة الحرة", fmtSize(filesDir.usableSpace)), lp(w = 0, weight = 1f))
        col.addView(r2, lp(t = dp(8)))

        col.addView(btn("إنشاء تطبيق جديد") {
            askText("اسم التطبيق", "") { n ->
                val p = repo.create(n)
                startActivity(Intent(this, ProjectActivity::class.java).putExtra("id", p.id))
            }
        }, lp(t = dp(16)))

        col.addView(tv("مشاريعي", 17f, Th.text, true), lp(t = dp(20), b = dp(6)))
        if (ps.isEmpty()) {
            col.addView(tv("لا توجد مشاريع بعد. ابدأ بإنشاء تطبيق جديد.", 14f, Th.sub), lp(t = dp(8)))
        }
        for (p in ps) {
            val c = card()
            c.addView(tv(if (p.appName.isEmpty()) "بلا اسم" else p.appName, 17f, Th.text, true))
            val sub = "${p.tracks.size} ملف · ${fmtSize(repo.size(p))} · بُني ${p.builds} مرة"
            c.addView(tv(sub, 12f, Th.sub), lp(t = dp(2)))
            c.addView(tv(p.pkg, 11f, Th.sub), lp(t = dp(2)))
            c.setOnClickListener {
                startActivity(Intent(this, ProjectActivity::class.java).putExtra("id", p.id))
            }
            c.setOnLongClickListener {
                val pm = PopupMenu(this, c)
                pm.menu.add(0, 1, 0, "فتح")
                pm.menu.add(0, 2, 1, "نسخ المشروع")
                pm.menu.add(0, 3, 2, "حذف")
                pm.setOnMenuItemClickListener { mi ->
                    when (mi.itemId) {
                        1 -> startActivity(Intent(this, ProjectActivity::class.java).putExtra("id", p.id))
                        2 -> {
                            if (repo.duplicate(p.id) != null) render()
                            else Toast.makeText(this, "تعذّر النسخ", Toast.LENGTH_SHORT).show()
                        }
                        3 -> confirm("حذف المشروع «${p.appName}» وكل ملفاته ومفتاح توقيعه؟ لن تستطيع بعدها تحديث تطبيقاته المثبّتة.") {
                            repo.delete(p.id)
                            render()
                        }
                    }
                    true
                }
                pm.show()
                true
            }
            col.addView(c, lp(t = dp(8)))
        }
        col.addView(tv("اضغط مطوّلاً على المشروع للنسخ أو الحذف", 12f, Th.sub), lp(t = dp(12)))
        setContentView(sv)
    }
}
