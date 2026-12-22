package com.audiofactory.poc

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

class ProjectActivity : Activity() {
    private lateinit var repo: Repo
    private lateinit var p: Proj
    private lateinit var content: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var tabBar: LinearLayout
    private lateinit var titleTv: TextView
    private var tab = "info"
    private var cb: ((Intent) -> Unit)? = null
    private var prog: AlertDialog? = null
    private var progTv: TextView? = null
    private var query = ""
    private var shown = 100
    private var building = false
    private var logTv: TextView? = null
    private val lastLog = StringBuilder()
    private var preview: PreviewView? = null
    private var listBox: LinearLayout? = null
    private val apkMime = "application/vnd.android.package-archive"
    private val palette = listOf(
        "#0B6E4F", "#1B5E20", "#00695C", "#006064", "#0277BD", "#1565C0", "#283593", "#4527A0", "#6A1B9A",
        "#AD1457", "#C62828", "#E65100", "#F2C14E", "#F9A825", "#795548", "#455A64", "#212121", "#FFFFFF"
    )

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
        head.setPadding(dp(12), dp(32), dp(12), dp(4))
        head.addView(btn("رجوع", false) { finish() })
        titleTv = tv(p.appName, 18f, Th.text, true)
        titleTv.setPadding(dp(12), 0, 0, 0)
        head.addView(titleTv, lp(w = 0, weight = 1f))
        root.addView(head, lp())
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        tabBar = hrow()
        tabBar.setPadding(dp(12), dp(4), dp(12), dp(8))
        hs.addView(tabBar)
        root.addView(hs, lp())
        scroll = ScrollView(this)
        content = vcol()
        content.setPadding(dp(16), dp(4), dp(16), dp(32))
        scroll.addView(content)
        root.addView(scroll, lp(h = 0, weight = 1f))
        setContentView(root)
        show("info")
    }

    override fun onPause() {
        super.onPause()
        if (::p.isInitialized) persist()
    }

    private fun persist() {
        repo.save(p)
        titleTv.text = p.appName
    }

    private fun toast(s: String) {
        runOnUiThread { Toast.makeText(this, s, Toast.LENGTH_LONG).show() }
    }

    private fun show(name: String) {
        persist()
        val y = if (name == tab) scroll.scrollY else 0
        tab = name
        drawTabs()
        content.removeAllViews()
        preview = null
        listBox = null
        logTv = null
        when (name) {
            "info" -> infoTab()
            "design" -> designTab()
            "content" -> contentTab()
            else -> buildTab()
        }
        scroll.post { scroll.scrollTo(0, y) }
    }

    private fun drawTabs() {
        tabBar.removeAllViews()
        for ((k, label) in listOf("info" to "معلومات", "design" to "الهوية", "content" to "المحتوى", "build" to "البناء")) {
            val on = k == tab
            val t = tv(label, 14f, if (on) 0xFFFFFFFF.toInt() else Th.text, true)
            t.gravity = Gravity.CENTER
            t.setPadding(dp(18), dp(9), dp(18), dp(9))
            t.background = rect(if (on) Th.primary else Th.surface, dp(40).toFloat())
            t.setOnClickListener { show(k) }
            tabBar.addView(t, lp(w = -2, e = dp(8)))
        }
    }

    private fun launch(i: Intent, f: (Intent) -> Unit) {
        cb = f
        startActivityForResult(i, 77)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(rc: Int, res: Int, data: Intent?) {
        super.onActivityResult(rc, res, data)
        if (rc == 77) {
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
                progTv = null
            }
        }
    }

    private fun field(label: String, v: View) {
        content.addView(tv(label, 13f, Th.sub), lp(t = dp(14)))
        content.addView(v, lp(t = dp(4)))
    }

    private fun chips(opts: List<Pair<String, String>>, cur: String, pick: (String) -> Unit): View {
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

    private fun toggle(label: String, on0: Boolean, set: (Boolean) -> Unit): View {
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

    private fun swatches(pick: (String) -> Unit): View {
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        val row = hrow()
        hs.addView(row)
        for (c in palette) {
            val v = View(this)
            v.background = rect(parseCol(c, 0), dp(20).toFloat(), Th.sub, dp(1))
            v.setOnClickListener { pick(c) }
            row.addView(v, lp(w = dp(34), h = dp(34), e = dp(8)))
        }
        return hs
    }

    // ---------- info ----------
    private fun infoTab() {
        field("اسم التطبيق", edit("مثال: القرآن الكريم", p.appName) { p.appName = it })
        field("معرّف الحزمة (Package ID)", edit("com.mycompany.quran", p.pkg) { p.pkg = it.trim() })
        content.addView(
            tv("يجب ألا يتكرر. المعرّف نفسه مع المفتاح نفسه يعني تحديثاً للتطبيق المثبّت.", 12f, Th.sub),
            lp(t = dp(4))
        )
        field("اسم المطوّر", edit("", p.developer) { p.developer = it })
        field("وصف التطبيق", edit("", p.description, 3) { p.description = it })
        field("لغة واجهة التطبيق", chips(listOf("ar" to "العربية", "en" to "English"), p.lang) {
            p.lang = it
        })
        content.addView(
            tv("آخر نسخة مبنية: ${p.versionCode} · النسخة القادمة: ${p.versionCode + 1}", 13f, Th.sub),
            lp(t = dp(18))
        )
    }

    // ---------- design ----------
    private fun syncPreview() {
        val v = preview ?: return
        v.name = p.appName
        v.mode = p.mode
        v.primary = parseCol(p.primary, Th.primary)
        v.accent = parseCol(p.accent, Th.accent)
        v.scale = p.textScale.toFloat()
        v.corner = p.corner
        v.rtl = p.lang == "ar"
        v.invalidate()
    }

    private fun decodeSmall(f: File, px: Int): Bitmap? {
        return try {
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            BitmapFactory.decodeFile(f.absolutePath, o)
            var s = 1
            while (o.outWidth / (s * 2) >= px && o.outHeight / (s * 2) >= px) s *= 2
            o.inJustDecodeBounds = false
            o.inSampleSize = s
            BitmapFactory.decodeFile(f.absolutePath, o)
        } catch (e: Exception) {
            null
        }
    }

    private fun pickImage(f: (Uri) -> Unit) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "image/*"
        launch(i) { d -> d.data?.let { f(it) } }
    }

    private fun imageRow(label: String, rel: String, name: String, max: Int, square: Boolean, png: Boolean, set: (String) -> Unit) {
        val c = card()
        val r = hrow()
        val th = ImageView(this)
        th.scaleType = ImageView.ScaleType.CENTER_CROP
        val f = File(repo.dir(p.id), rel)
        if (rel.isNotEmpty() && f.exists()) {
            val bm = decodeSmall(f, 96)
            if (bm != null) th.setImageBitmap(bm)
        } else {
            th.setBackgroundColor(Th.bg)
        }
        r.addView(th, lp(w = dp(56), h = dp(56), e = dp(12)))
        val col = vcol()
        col.addView(tv(label, 15f, Th.text, true))
        col.addView(tv(if (rel.isEmpty()) "لم تُحدَّد" else "تم الاختيار", 12f, Th.sub))
        r.addView(col, lp(w = 0, weight = 1f))
        r.addView(mini("اختيار") {
            pickImage { u ->
                val dest = File(repo.dir(p.id), "img/$name")
                if (repo.importImage(u, dest, max, square, png)) {
                    set("img/$name")
                    persist()
                    show("design")
                } else {
                    toast("تعذّرت قراءة الصورة")
                }
            }
        })
        if (rel.isNotEmpty()) {
            r.addView(mini("إزالة") {
                File(repo.dir(p.id), rel).delete()
                set("")
                persist()
                show("design")
            })
        }
        c.addView(r)
        content.addView(c, lp(t = dp(10)))
    }

    private fun colorField(label: String, cur: String, set: (String) -> Unit) {
        content.addView(tv(label, 13f, Th.sub), lp(t = dp(16)))
        val hx = edit("#RRGGBB", cur) { v ->
            if (Regex("#[0-9A-Fa-f]{6}").matches(v)) {
                set(v.uppercase())
                syncPreview()
            }
        }
        content.addView(swatches { c -> hx.setText(c) }, lp(t = dp(6)))
        content.addView(hx, lp(t = dp(6)))
    }

    private fun designTab() {
        val pv = PreviewView(this)
        preview = pv
        syncPreview()
        content.addView(pv, lp(h = dp(300)))

        imageRow("أيقونة التطبيق (مربعة)", p.icon, "icon.png", 192, true, true) { p.icon = it }
        imageRow("الشعار", p.logo, "logo.png", 256, false, true) { p.logo = it }
        imageRow("الخلفية الرئيسية", p.background, "bg.jpg", 1080, false, false) { p.background = it }

        field("الوضع", chips(listOf("dark" to "داكن", "light" to "فاتح", "system" to "حسب النظام"), p.mode) {
            p.mode = it
            syncPreview()
        })
        colorField("اللون الأساسي", p.primary) { p.primary = it }
        colorField("لون التمييز", p.accent) { p.accent = it }
        field("الخط", chips(listOf("sans" to "عادي", "serif" to "Serif", "mono" to "Mono"), p.font) { p.font = it })
        field(
            "حجم النص",
            chips(
                listOf("0.9" to "صغير", "1.0" to "عادي", "1.15" to "كبير", "1.3" to "كبير جداً"),
                p.textScale.toString().let { s -> if (s == "1.0" || s == "0.9" || s == "1.15" || s == "1.3") s else "1.0" }
            ) {
                p.textScale = it.toDouble()
                syncPreview()
            }
        )
        field(
            "شكل البطاقات والأزرار",
            chips(listOf("4" to "حاد", "12" to "متوسط", "16" to "مدوّر", "24" to "دائري"), p.corner.toString()) {
                p.corner = it.toInt()
                syncPreview()
            }
        )
        content.addView(tv("الأقسام الظاهرة في الصفحة الرئيسية", 13f, Th.sub), lp(t = dp(16)))
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        val row = hrow()
        hs.addView(row)
        row.addView(toggle("الكل", p.secAll) { p.secAll = it }, lp(w = -2, e = dp(8)))
        row.addView(toggle("التصنيفات", p.secCats) { p.secCats = it }, lp(w = -2, e = dp(8)))
        row.addView(toggle("آخر تشغيل", p.secRecent) { p.secRecent = it }, lp(w = -2, e = dp(8)))
        row.addView(toggle("المفضلة", p.secFav) { p.secFav = it }, lp(w = -2, e = dp(8)))
        row.addView(toggle("الأكثر تشغيلاً", p.secMost) { p.secMost = it }, lp(w = -2, e = dp(8)))
        row.addView(toggle("القوائم", p.secLists) { p.secLists = it }, lp(w = -2, e = dp(8)))
        content.addView(hs, lp(t = dp(6)))
    }

    // ---------- content ----------
    private fun <T> swap(list: MutableList<T>, i: Int, d: Int) {
        val j = i + d
        if (i in list.indices && j in list.indices) {
            java.util.Collections.swap(list, i, j)
            persist()
            show("content")
        }
    }

    private fun displayName(u: Uri): String {
        var n = ""
        try {
            contentResolver.query(u, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (i >= 0) n = c.getString(i) ?: ""
                }
            }
        } catch (e: Exception) {
            // fall through
        }
        return if (n.isEmpty()) (u.lastPathSegment ?: "audio") else n
    }

    private fun contentTab() {
        val cc = card()
        cc.addView(tv("التصنيفات (${p.cats.size})", 16f, Th.text, true))
        for ((i, c) in p.cats.withIndex()) {
            val r = hrow()
            val info = vcol()
            info.addView(tv(c.name, 15f, Th.text, true))
            info.addView(tv("${p.tracks.count { it.cat == c.id }} ملف", 12f, Th.sub))
            r.addView(info, lp(w = 0, weight = 1f))
            r.addView(mini("تعديل") { editCat(c) })
            r.addView(mini("↑") { swap(p.cats, i, -1) })
            r.addView(mini("↓") { swap(p.cats, i, 1) })
            r.addView(mini("حذف") {
                confirm("حذف التصنيف «${c.name}»؟ ملفاته تبقى بلا تصنيف.") {
                    for (t in p.tracks) if (t.cat == c.id) t.cat = ""
                    p.cats.remove(c)
                    persist()
                    show("content")
                }
            })
            cc.addView(r, lp(t = dp(6)))
        }
        cc.addView(btn("إضافة تصنيف", false) {
            askText("اسم التصنيف", "") { n ->
                p.cats.add(Cat("c" + uuid8(), n))
                persist()
                show("content")
            }
        }, lp(t = dp(10)))
        content.addView(cc, lp(t = dp(8)))

        val tc = card()
        tc.addView(tv("الملفات الصوتية (${p.tracks.size})", 16f, Th.text, true))
        val bar = hrow()
        bar.addView(btn("إضافة ملفات") { pickAudio() }, lp(w = 0, weight = 1f, e = dp(8)))
        bar.addView(btn("استيراد مجلد") { pickFolder() }, lp(w = 0, weight = 1f))
        tc.addView(bar, lp(t = dp(10)))
        tc.addView(btn("ترتيب حسب الاسم", false) {
            p.tracks.sortWith(Comparator { a, b -> natural(a.title, b.title) })
            persist()
            show("content")
        }, lp(t = dp(8)))
        tc.addView(edit("بحث في الملفات", query) { q ->
            query = q
            shown = 100
            refreshList()
        }, lp(t = dp(8)))
        val lb = vcol()
        listBox = lb
        tc.addView(lb, lp(t = dp(6)))
        content.addView(tc, lp(t = dp(12)))
        refreshList()
    }

    private fun refreshList() {
        val box = listBox ?: return
        box.removeAllViews()
        val q = query.trim()
        val items = if (q.isEmpty()) p.tracks.toList()
        else p.tracks.filter { it.title.contains(q, true) || it.artist.contains(q, true) }
        for ((i, t) in items.withIndex()) {
            if (i >= shown) break
            val r = hrow()
            r.setPadding(0, dp(6), 0, dp(6))
            val info = vcol()
            val title = tv(t.title, 15f, Th.text, true)
            title.maxLines = 2
            title.ellipsize = TextUtils.TruncateAt.END
            info.addView(title)
            val cat = p.cats.firstOrNull { it.id == t.cat }?.name ?: "بلا تصنيف"
            val artist = if (t.artist.isNotEmpty()) t.artist + " · " else ""
            info.addView(tv("$artist$cat · ${fmtSize(t.size)} · ${fmtTime(t.durMs)}", 12f, Th.sub))
            info.setOnClickListener { editTrack(t) }
            r.addView(info, lp(w = 0, weight = 1f))
            if (q.isEmpty()) {
                r.addView(mini("↑") { swap(p.tracks, p.tracks.indexOf(t), -1) })
                r.addView(mini("↓") { swap(p.tracks, p.tracks.indexOf(t), 1) })
            }
            box.addView(r)
        }
        if (items.size > shown) {
            box.addView(btn("عرض المزيد", false) {
                shown += 100
                refreshList()
            }, lp(t = dp(8)))
        }
        if (items.isEmpty()) box.addView(tv("لا توجد ملفات بعد", 14f, Th.sub), lp(t = dp(8)))
    }

    private fun editCat(c: Cat) {
        val box = vcol()
        box.setPadding(dp(20), dp(8), dp(20), dp(8))
        box.layoutDirection = View.LAYOUT_DIRECTION_RTL
        box.addView(edit("اسم التصنيف", c.name) { c.name = it })
        box.addView(edit("وصف (اختياري)", c.desc) { c.desc = it }, lp(t = dp(8)))
        var d: AlertDialog? = null
        box.addView(btn(if (c.cover.isEmpty()) "اختيار صورة الغلاف" else "تغيير صورة الغلاف", false) {
            d?.dismiss()
            pickImage { u ->
                if (repo.importImage(u, File(repo.dir(p.id), "img/c_${c.id}.jpg"), 600, true, false)) {
                    c.cover = "img/c_${c.id}.jpg"
                    persist()
                    show("content")
                } else toast("تعذّرت قراءة الصورة")
            }
        }, lp(t = dp(10)))
        if (c.cover.isNotEmpty()) {
            box.addView(btn("إزالة الغلاف", false) {
                File(repo.dir(p.id), c.cover).delete()
                c.cover = ""
                d?.dismiss()
            }, lp(t = dp(6)))
        }
        d = dlg().setTitle("تعديل التصنيف").setView(box).setPositiveButton("حفظ", null).create()
        d.setOnDismissListener {
            persist()
            show("content")
        }
        d.show()
    }

    private fun editTrack(t: Trk) {
        val box = vcol()
        box.setPadding(dp(20), dp(8), dp(20), dp(8))
        box.layoutDirection = View.LAYOUT_DIRECTION_RTL
        box.addView(edit("العنوان", t.title) { t.title = it })
        box.addView(edit("القارئ / المتحدث", t.artist) { t.artist = it }, lp(t = dp(8)))
        var d: AlertDialog? = null
        val catName = p.cats.firstOrNull { it.id == t.cat }?.name ?: "بلا تصنيف"
        box.addView(btn("التصنيف: $catName", false) {
            val names = listOf("بلا تصنيف") + p.cats.map { it.name }
            choose("اختر التصنيف", names) { w ->
                t.cat = if (w == 0) "" else p.cats[w - 1].id
                d?.dismiss()
            }
        }, lp(t = dp(10)))
        box.addView(btn(if (t.cover.isEmpty()) "صورة للملف" else "تغيير صورة الملف", false) {
            d?.dismiss()
            pickImage { u ->
                if (repo.importImage(u, File(repo.dir(p.id), "img/t_${t.id}.jpg"), 600, true, false)) {
                    t.cover = "img/t_${t.id}.jpg"
                    persist()
                    show("content")
                } else toast("تعذّرت قراءة الصورة")
            }
        }, lp(t = dp(6)))
        if (t.cover.isNotEmpty()) {
            box.addView(btn("إزالة صورة الملف", false) {
                File(repo.dir(p.id), t.cover).delete()
                t.cover = ""
                d?.dismiss()
            }, lp(t = dp(6)))
        }
        box.addView(btn("استبدال الملف الصوتي", false) {
            d?.dismiss()
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "audio/*"
            launch(i) { r ->
                val u = r.data ?: return@launch
                val n = displayName(u)
                if (!Repo.isAudio(n)) {
                    toast("صيغة غير مدعومة")
                    return@launch
                }
                progress(true, "جارٍ الاستبدال...")
                Thread {
                    val ok = try {
                        repo.replaceAudio(p, t, u, n)
                    } catch (e: Exception) {
                        false
                    }
                    repo.save(p)
                    progress(false)
                    toast(if (ok) "تم الاستبدال" else "تعذّر الاستبدال")
                    runOnUiThread { show("content") }
                }.start()
            }
        }, lp(t = dp(6)))
        box.addView(btn("حذف الملف", false) {
            d?.dismiss()
            confirm("حذف «${t.title}» من المشروع؟") {
                File(repo.dir(p.id), t.file).delete()
                if (t.cover.isNotEmpty()) File(repo.dir(p.id), t.cover).delete()
                p.tracks.remove(t)
                persist()
                show("content")
            }
        }, lp(t = dp(6)))
        val sv = ScrollView(this)
        sv.addView(box)
        d = dlg().setTitle("تعديل الملف").setView(sv).setPositiveButton("حفظ", null).create()
        d.setOnDismissListener {
            persist()
            refreshList()
        }
        d.show()
    }

    private fun pickAudio() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "*/*"
        i.putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*", "application/ogg"))
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        launch(i) { d ->
            val uris = ArrayList<Uri>()
            val cd: ClipData? = d.clipData
            if (cd != null) {
                for (k in 0 until cd.itemCount) uris.add(cd.getItemAt(k).uri)
            } else {
                d.data?.let { uris.add(it) }
            }
            importUris(uris)
        }
    }

    private fun importUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        progress(true, "جارٍ الاستيراد...")
        Thread {
            var ok = 0
            var bad = 0
            val names = uris.map { displayName(it) to it }.sortedWith(Comparator { a, b -> natural(a.first, b.first) })
            for ((i, pr) in names.withIndex()) {
                val name = pr.first
                if (!Repo.isAudio(name)) {
                    bad++
                    continue
                }
                progress(true, "استيراد ${i + 1}/${names.size}\n$name")
                val t = try {
                    repo.addAudio(p, pr.second, name, "")
                } catch (e: Exception) {
                    null
                }
                if (t != null) {
                    p.tracks.add(t)
                    ok++
                } else bad++
            }
            repo.save(p)
            progress(false)
            toast("تم استيراد $ok ملف" + if (bad > 0) "، وتجاهل/تعذّر $bad (WMA وغيره غير مدعوم)" else "")
            runOnUiThread { show("content") }
        }.start()
    }

    private fun pickFolder() {
        launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)) { d -> d.data?.let { importTree(it) } }
    }

    private fun importTree(tree: Uri) {
        progress(true, "جارٍ فحص المجلد...")
        Thread {
            try {
                val top = repo.children(tree, DocumentsContract.getTreeDocumentId(tree))
                val cmp = Comparator<Repo.Doc> { a, b -> natural(a.name, b.name) }
                val plan = ArrayList<Pair<String, List<Repo.Doc>>>()
                plan.add("" to top.filter { !it.isDir && Repo.isAudio(it.name) })
                for (d in top.filter { it.isDir }.sortedWith(cmp)) {
                    val fs = ArrayList<Repo.Doc>()
                    repo.collect(tree, d.id, fs)
                    plan.add(d.name to fs.filter { Repo.isAudio(it.name) })
                }
                var total = 0
                for (e in plan) total += e.second.size
                var n = 0
                var bad = 0
                for ((catName, files) in plan) {
                    if (files.isEmpty()) continue
                    var catId = ""
                    if (catName.isNotEmpty()) {
                        val ex = p.cats.firstOrNull { it.name == catName }
                        if (ex != null) catId = ex.id
                        else {
                            val c = Cat("c" + uuid8(), catName)
                            p.cats.add(c)
                            catId = c.id
                        }
                    }
                    for (f in files.sortedWith(cmp)) {
                        n++
                        progress(true, "استيراد $n/$total\n${f.name}")
                        val t = try {
                            repo.addAudio(p, f.uri, f.name, catId)
                        } catch (e: Exception) {
                            null
                        }
                        if (t != null) p.tracks.add(t) else bad++
                    }
                }
                repo.save(p)
                progress(false)
                toast("تم استيراد ${n - bad} ملف في ${plan.count { it.second.isNotEmpty() }} مجموعة" + if (bad > 0) "، وتعذّر $bad" else "")
            } catch (e: Exception) {
                progress(false)
                toast("تعذّر استيراد المجلد: $e")
            }
            runOnUiThread { show("content") }
        }.start()
    }

    // ---------- build ----------
    private fun apkUri(f: File): Uri = Uri.parse("content://com.audiofactory.poc.share/" + Uri.encode(f.name))

    private fun shareApk(f: File) {
        val u = apkUri(f)
        val i = Intent(Intent.ACTION_SEND)
        i.type = apkMime
        i.putExtra(Intent.EXTRA_STREAM, u)
        i.clipData = ClipData.newRawUri("", u)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(i, "مشاركة التطبيق"))
    }

    private fun saveApk(f: File) {
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = apkMime
        i.putExtra(Intent.EXTRA_TITLE, f.name)
        launch(i) { d ->
            val u = d.data ?: return@launch
            progress(true, "جارٍ الحفظ...")
            Thread {
                try {
                    contentResolver.openOutputStream(u)?.use { o -> f.inputStream().use { it.copyTo(o, 65536) } }
                    toast("تم حفظ الملف")
                } catch (e: Exception) {
                    toast("تعذّر الحفظ: $e")
                }
                progress(false)
            }.start()
        }
    }

    private fun buildTab() {
        val dir = repo.dir(p.id)
        var audio = 0L
        for (t in p.tracks) audio += t.size
        var imgs = 0L
        File(dir, "img").walkTopDown().forEach { if (it.isFile) imgs += it.length() }
        val tplSize = try {
            Tpl.file(this).length()
        } catch (e: Exception) {
            0L
        }
        val est = tplSize + audio + imgs

        val sc = card()
        sc.addView(tv("ملخص المشروع", 16f, Th.text, true))
        sc.addView(tv("الملفات الصوتية: ${p.tracks.size} (${fmtSize(audio)})", 14f, Th.text), lp(t = dp(8)))
        sc.addView(tv("التصنيفات: ${p.cats.size}", 14f, Th.text), lp(t = dp(2)))
        sc.addView(tv("الصور: ${fmtSize(imgs)} · محرك التشغيل: ${fmtSize(tplSize)}", 14f, Th.text), lp(t = dp(2)))
        sc.addView(tv("الحجم التقديري للتطبيق: ${fmtSize(est)}", 14f, Th.accent, true), lp(t = dp(6)))
        sc.addView(tv("النسخة القادمة: ${p.versionCode + 1}", 13f, Th.sub), lp(t = dp(2)))
        content.addView(sc, lp(t = dp(8)))

        val warns = ArrayList<String>()
        if (p.appName.isBlank()) warns.add("اسم التطبيق فارغ")
        if (!p.pkgOk()) warns.add("معرّف الحزمة غير صالح")
        if (p.tracks.isEmpty()) warns.add("لا توجد ملفات صوتية")
        if (p.icon.isEmpty()) warns.add("لم تحدد أيقونة، ستُستخدم الافتراضية")
        if (p.cats.isNotEmpty() && p.tracks.any { it.cat.isEmpty() }) warns.add("بعض الملفات بلا تصنيف")
        if (est > 500L * 1024 * 1024) warns.add("حجم كبير (فوق 500MB): التثبيت والمشاركة سيكونان بطيئين")
        val seen = HashSet<String>()
        var dup = 0
        for (t in p.tracks) if (!seen.add(t.size.toString() + "|" + t.orig)) dup++
        if (dup > 0) warns.add("ملفات مكررة محتملة: $dup")
        for (o in repo.list()) if (o.id != p.id && o.pkg == p.pkg) warns.add("المعرّف مستخدم في مشروع آخر")
        if (warns.isNotEmpty()) {
            val wc = card()
            wc.addView(tv("تنبيهات", 15f, Th.danger, true))
            for (w in warns) wc.addView(tv("• $w", 13f, Th.text), lp(t = dp(4)))
            content.addView(wc, lp(t = dp(10)))
        }

        content.addView(btn(if (building) "جارٍ البناء..." else "ابنِ APK الآن") { startBuild() }, lp(t = dp(14)))
        val lt = tv("", 12f, Th.sub)
        lt.setTextIsSelectable(true)
        lt.text = lastLog.toString()
        logTv = lt
        content.addView(lt, lp(t = dp(10)))

        if (p.lastBuild.isNotEmpty()) {
            val f = File(repo.outDir, p.lastBuild)
            if (f.exists()) {
                val oc = card()
                oc.addView(tv("آخر ملف مبني", 15f, Th.text, true))
                oc.addView(tv("${f.name} · ${fmtSize(f.length())}", 13f, Th.sub), lp(t = dp(4)))
                val r = hrow()
                r.addView(btn("مشاركة") { shareApk(f) }, lp(w = 0, weight = 1f, e = dp(8)))
                r.addView(btn("حفظ في الهاتف", false) { saveApk(f) }, lp(w = 0, weight = 1f))
                oc.addView(r, lp(t = dp(10)))
                content.addView(oc, lp(t = dp(12)))
            }
        }
    }

    private fun startBuild() {
        if (building) return
        building = true
        lastLog.setLength(0)
        persist()
        logTv?.text = ""
        Thread {
            val r = ApkBuilder.build(this, repo, p) { s ->
                lastLog.append(s).append('\n')
                runOnUiThread { logTv?.text = lastLog.toString() }
            }
            building = false
            if (r.error != null) lastLog.append("فشل: ").append(r.error).append('\n')
            runOnUiThread { show("build") }
        }.start()
    }
}
