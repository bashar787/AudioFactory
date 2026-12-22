package com.audiofactory.poc

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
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
    private var prog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = Repo(this)
    }

    override fun onResume() {
        super.onResume()
        Th.dark = getSharedPreferences("factory", MODE_PRIVATE).getBoolean("dark", true)
        render()
    }

    private fun toast(s: String) {
        runOnUiThread { Toast.makeText(this, s, Toast.LENGTH_LONG).show() }
    }

    private fun stat(label: String, value: String): LinearLayout {
        val c = card()
        c.gravity = Gravity.CENTER
        c.addView(tv(value, 18f, Th.accent, true))
        c.addView(tv(label, 11f, Th.sub))
        return c
    }

    private fun open(cls: Class<*>, id: String) {
        startActivity(Intent(this, cls).putExtra("id", id))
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

        val prefs = getSharedPreferences("factory", MODE_PRIVATE)
        val sv = ScrollView(this)
        sv.setBackgroundColor(Th.bg)
        sv.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val col = vcol()
        col.setPadding(dp(16), dp(36), dp(16), dp(24))
        sv.addView(col)

        val head = hrow()
        head.addView(tv("مصنع التطبيقات الصوتية", 22f, Th.text, true), lp(w = 0, weight = 1f))
        head.addView(mini("دليل") { Help.dialog(this) })
        head.addView(btn(if (Th.dark) "الوضع الفاتح" else "الوضع الداكن", false) {
            val d = !Th.dark
            prefs.edit().putBoolean("dark", d).apply()
            Th.dark = d
            render()
        })
        col.addView(head, lp())

        if (!prefs.getBoolean("help_hidden", false)) {
            col.addView(Help.helpCard(this) {
                prefs.edit().putBoolean("help_hidden", true).apply()
                render()
            }, lp(t = dp(14)))
        }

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

        val acts = hrow()
        acts.addView(btn("إنشاء تطبيق جديد") {
            askText("اسم التطبيق", "") { n ->
                val p = repo.create(n)
                open(ProjectActivity::class.java, p.id)
            }
        }, lp(w = 0, weight = 1f, e = dp(8)))
        acts.addView(btn("استيراد نسخة احتياطية", false) { pickBackup() }, lp(w = 0, weight = 1f))
        col.addView(acts, lp(t = dp(16)))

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
            val row = hrow()
            row.addView(mini("فتح") { open(ProjectActivity::class.java, p.id) })
            row.addView(mini("المصمم") { open(DesignActivity::class.java, p.id) })
            row.addView(mini("الصوت") { open(AudioActivity::class.java, p.id) })
            row.addView(mini("الأمان والسجل") { open(ToolsActivity::class.java, p.id) })
            c.addView(row, lp(t = dp(4)))
            c.setOnClickListener { open(ProjectActivity::class.java, p.id) }
            c.setOnLongClickListener {
                val pm = PopupMenu(this, c)
                pm.menu.add(0, 2, 0, "نسخ المشروع")
                pm.menu.add(0, 3, 1, "حذف")
                pm.setOnMenuItemClickListener { mi ->
                    when (mi.itemId) {
                        2 -> {
                            if (repo.duplicate(p.id) != null) render()
                            else toast("تعذّر النسخ")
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

    private fun pickBackup() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "*/*"
        startActivityForResult(i, 88)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(rc: Int, res: Int, data: Intent?) {
        super.onActivityResult(rc, res, data)
        if (rc == 88 && res == RESULT_OK) {
            val u = data?.data ?: return
            val pk = Backup.peek(this, u)
            if (pk == null) {
                toast("هذا الملف ليس نسخة احتياطية صالحة")
                return
            }
            if (repo.load(pk.first) != null) {
                confirm("المشروع «${pk.second}» موجود. استبداله بالنسخة الاحتياطية؟") { runRestore(u) }
            } else {
                runRestore(u)
            }
        }
    }

    private fun runRestore(u: Uri) {
        val t = tv("جارٍ الاستعادة...")
        t.setPadding(dp(24), dp(20), dp(24), dp(20))
        prog = dlg().setView(t).setCancelable(false).show()
        Thread {
            val r = try {
                Backup.restore(this, repo, u) { s -> runOnUiThread { t.text = "جارٍ الاستعادة...\n$s" } }
            } catch (e: Exception) {
                null
            }
            runOnUiThread {
                prog?.dismiss()
                prog = null
                if (r == null) {
                    toast("فشلت الاستعادة")
                } else {
                    toast("تمت استعادة المشروع «${r.proj.appName}»")
                    render()
                    if (r.key != null) importKey(r)
                }
            }
        }.start()
    }

    private fun importKey(r: Backup.Restored) {
        askPass("كلمة مرور مفتاح التوقيع", false) { pw ->
            val e = KeyVault.importEncrypted(this, r.proj.id, r.key!!, pw)
            if (e == null) {
                toast("تم استيراد مفتاح التوقيع")
            } else {
                toast(e)
                importKey(r)
            }
        }
    }
}
