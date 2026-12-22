package com.audiofactory.poc

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.OutputStream

class ToolsActivity : Activity() {
    private lateinit var repo: Repo
    private lateinit var p: Proj
    private lateinit var col: LinearLayout
    private var cb: ((Intent) -> Unit)? = null
    private var prog: AlertDialog? = null
    private var progTv: TextView? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Th.dark = getSharedPreferences("factory", MODE_PRIVATE).getBoolean("dark", true)
        repo = Repo(this)
        val loaded = repo.load(intent.getStringExtra("id") ?: "")
        if (loaded == null) {
            finish()
            return
        }
        p = loaded
        window.statusBarColor = Th.bg
        window.navigationBarColor = Th.bg
        var f = 0
        if (!Th.dark) {
            f = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            if (Build.VERSION.SDK_INT >= 26) f = f or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        window.decorView.systemUiVisibility = f
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.setBackgroundColor(Th.bg)
        val head = hrow()
        head.setPadding(dp(12), dp(32), dp(12), dp(8))
        head.addView(btn("رجوع", false) { finish() })
        val t = tv("الأمان والسجل: " + p.appName, 18f, Th.text, true)
        t.setPadding(dp(12), 0, 0, 0)
        head.addView(t, lp(w = 0, weight = 1f))
        root.addView(head, lp())
        val sv = ScrollView(this)
        col = vcol()
        col.setPadding(dp(16), dp(4), dp(16), dp(32))
        sv.addView(col)
        root.addView(sv, lp(h = 0, weight = 1f))
        setContentView(root)
        render()
    }

    private fun toast(s: String) {
        runOnUiThread { Toast.makeText(this, s, Toast.LENGTH_LONG).show() }
    }

    private fun launch(i: Intent, f: (Intent) -> Unit) {
        cb = f
        startActivityForResult(i, 55)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(rc: Int, res: Int, data: Intent?) {
        super.onActivityResult(rc, res, data)
        if (rc == 55) {
            val f = cb
            cb = null
            if (res == RESULT_OK && data != null) f?.invoke(data)
        }
    }

    private fun progress(on: Boolean, msg: String = "") {
        runOnUiThread {
            if (on) {
                if (prog == null) {
                    val t = tv(msg)
                    t.setPadding(dp(24), dp(20), dp(24), dp(20))
                    progTv = t
                    prog = dlg().setView(t).setCancelable(false).show()
                } else {
                    progTv?.text = msg
                }
            } else {
                prog?.dismiss()
                prog = null
            }
        }
    }

    private fun saveTo(name: String, writer: (OutputStream) -> Unit) {
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "application/octet-stream"
        i.putExtra(Intent.EXTRA_TITLE, name)
        launch(i) { d ->
            val u = d.data ?: return@launch
            progress(true, "جارٍ الحفظ...")
            Thread {
                try {
                    contentResolver.openOutputStream(u)?.use { writer(it) }
                    toast("تم الحفظ")
                } catch (e: Exception) {
                    toast("تعذّر الحفظ: $e")
                }
                progress(false)
            }.start()
        }
    }

    private fun render() {
        col.removeAllViews()
        val st = KeyVault.status(this, p.id)
        val kc = card()
        kc.addView(tv("مفتاح التوقيع", 16f, Th.text, true))
        val msg = when (st) {
            "soft" -> "مفتاح خاص بهذا المشروع، مشفّر على الجهاز، وقابل للتصدير بكلمة مرور."
            "legacy" -> "مفتاح قديم داخل Android Keystore. يصلح لتحديث التطبيقات السابقة لكنه غير قابل للنسخ الاحتياطي."
            "broken" -> "المفتاح لا يُقرأ على هذا الجهاز. استورده من نسخة احتياطية."
            else -> "لم يُنشأ بعد، ويُنشأ تلقائياً عند أول بناء."
        }
        kc.addView(tv(msg, 13f, Th.sub), lp(t = dp(6)))
        kc.addView(tv("فقدان المفتاح يعني استحالة تحديث التطبيق المثبّت. احتفظ بنسخة منه.", 12f, Th.accent), lp(t = dp(6)))
        if (st == "soft") kc.addView(btn("تصدير المفتاح (مشفّر بكلمة مرور)") { exportKey() }, lp(t = dp(10)))
        kc.addView(btn("استيراد مفتاح من ملف", false) { importKey() }, lp(t = dp(8)))
        if (st == "legacy") {
            kc.addView(btn("إنشاء مفتاح جديد قابل للنسخ", false) {
                confirm("المفتاح الجديد يمنع تحديث التطبيقات المبنية بالمفتاح القديم (يلزم حذفها وتثبيت الجديد). متابعة؟") {
                    KeyVault.reset(this, p.id)
                    createKey()
                }
            }, lp(t = dp(8)))
        }
        if (st == "none") kc.addView(btn("إنشاء المفتاح الآن", false) { createKey() }, lp(t = dp(8)))
        col.addView(kc, lp(t = dp(8)))

        val bc = card()
        bc.addView(tv("نسخة احتياطية للمشروع", 16f, Th.text, true))
        bc.addView(
            tv("تشمل البيانات والصوتيات الحالية والصور. الأصول المحفوظة قبل الضغط لا تُدرج. للاستعادة: الشاشة الرئيسية ← استيراد نسخة احتياطية.", 13f, Th.sub),
            lp(t = dp(6))
        )
        bc.addView(btn("إنشاء نسخة احتياطية") { backup() }, lp(t = dp(10)))
        col.addView(bc, lp(t = dp(12)))

        val lc = card()
        lc.addView(tv("سجل البناء", 16f, Th.text, true))
        val logs = (File(repo.dir(p.id), "logs").listFiles()?.toList() ?: emptyList()).sortedByDescending { it.name }
        if (logs.isEmpty()) lc.addView(tv("لا توجد عمليات بناء بعد", 13f, Th.sub), lp(t = dp(6)))
        for (f in logs) {
            val ok = f.name.endsWith("-ok.txt")
            val ts = f.name.removePrefix("build-").substringBeforeLast('-')
            val r = tv((if (ok) "✓ " else "✗ ") + ts, 14f, if (ok) Th.text else Th.danger)
            r.setPadding(0, dp(8), 0, dp(8))
            r.setOnClickListener {
                val t = tv(f.readText(), 12f, Th.text)
                t.setTextIsSelectable(true)
                t.setPadding(dp(20), dp(12), dp(20), dp(12))
                val sv = ScrollView(this)
                sv.addView(t)
                dlg().setTitle(ts).setView(sv).setPositiveButton("إغلاق", null).show()
            }
            lc.addView(r)
        }
        col.addView(lc, lp(t = dp(12)))
    }

    private fun createKey() {
        progress(true, "جارٍ إنشاء المفتاح...")
        Thread {
            try {
                KeyVault.ensure(this, p.id)
            } catch (e: Exception) {
                toast("تعذّر: $e")
            }
            progress(false)
            runOnUiThread { render() }
        }.start()
    }

    private fun exportKey() {
        askPass("كلمة مرور حماية المفتاح", true) { pw ->
            saveTo(p.pkg + ".afkey") { o ->
                val blob = KeyVault.exportEncrypted(this, p.id, pw) ?: throw IllegalStateException("لا يوجد مفتاح قابل للتصدير")
                o.write(blob)
            }
        }
    }

    private fun importKey() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "*/*"
        launch(i) { d ->
            val u = d.data ?: return@launch
            val blob = try {
                contentResolver.openInputStream(u)?.use { it.readBytes() }
            } catch (e: Exception) {
                null
            }
            if (blob == null) {
                toast("تعذّرت قراءة الملف")
                return@launch
            }
            askPass("كلمة مرور ملف المفتاح", false) { pw ->
                confirm("سيحلّ هذا المفتاح محل مفتاح المشروع الحالي. متابعة؟") {
                    val e = KeyVault.importEncrypted(this, p.id, blob, pw)
                    if (e == null) toast("تم استيراد المفتاح") else toast(e)
                    render()
                }
            }
        }
    }

    private fun backup() {
        choose("محتوى النسخة", listOf("بدون مفتاح التوقيع", "مع مفتاح التوقيع (بكلمة مرور)")) { w ->
            if (w == 0) {
                doBackup(null)
            } else {
                if (KeyVault.status(this, p.id) != "soft") {
                    toast("لا يوجد مفتاح قابل للتصدير لهذا المشروع")
                    return@choose
                }
                askPass("كلمة مرور حماية المفتاح", true) { pw -> doBackup(pw) }
            }
        }
    }

    private fun doBackup(pw: String?) {
        saveTo(p.pkg + ".afbak") { o ->
            val key = if (pw != null) KeyVault.exportEncrypted(this, p.id, pw) else null
            Backup.export(repo, p, key, o)
        }
    }
}
