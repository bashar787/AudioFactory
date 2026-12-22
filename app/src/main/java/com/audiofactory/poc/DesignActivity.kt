package com.audiofactory.poc

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import java.io.File
import org.json.JSONObject

object Templates {
    class T(val name: String, val file: File?, val json: JSONObject)

    private fun dir(ctx: Context): File = File(ctx.filesDir, "templates").also { it.mkdirs() }

    private fun mk(
        name: String, mode: String, pr: String, ac: String, font: String, scale: Double,
        corner: Int, cat: String, shape: String, play: String
    ): T {
        val o = JSONObject()
        o.put("mode", mode)
        o.put("primary", pr)
        o.put("accent", ac)
        o.put("font", font)
        o.put("textScale", scale)
        o.put("corner", corner)
        val d = Dsg()
        d.catStyle = cat
        d.coverShape = shape
        d.playBtn = play
        o.put("dsg", d.toJson())
        return T(name, null, o)
    }

    fun builtins(): List<T> = listOf(
        mk("أخضر ذهبي", "dark", "#0B6E4F", "#F2C14E", "sans", 1.0, 16, "list", "rounded", "circle"),
        mk("ليلي أزرق", "dark", "#1565C0", "#80D8FF", "sans", 1.0, 24, "grid", "rounded", "circle"),
        mk("فاتح هادئ", "light", "#00695C", "#F9A825", "sans", 1.0, 12, "list", "rounded", "rounded"),
        mk("كلاسيكي", "light", "#5D4037", "#C9A227", "serif", 1.15, 4, "list", "square", "flat"),
        mk("ليلي أرجواني", "dark", "#6A1B9A", "#FFD54F", "sans", 1.0, 24, "grid", "circle", "circle")
    )

    fun saved(ctx: Context): List<T> {
        val out = ArrayList<T>()
        val fs = dir(ctx).listFiles() ?: arrayOf<File>()
        for (f in fs) {
            try {
                val o = JSONObject(f.readText())
                out.add(T(o.optString("name", f.name), f, o))
            } catch (e: Exception) {
                // skip unreadable template
            }
        }
        return out.sortedBy { it.name }
    }

    fun save(ctx: Context, name: String, p: Proj) {
        val o = p.designJson()
        o.put("name", name)
        File(dir(ctx), "t_" + uuid8() + ".json").writeText(o.toString())
    }
}

class DPreview(ctx: Context) : View(ctx) {
    var proj: Proj? = null
    var screen = "home"
    private val pt = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun secOn(p: Proj, k: String): Boolean = when (k) {
        "all" -> p.secAll
        "cats" -> p.secCats
        "recent" -> p.secRecent
        "fav" -> p.secFav
        "most" -> p.secMost
        else -> p.secLists
    }

    override fun onDraw(c: Canvas) {
        val p = proj ?: return
        val d = resources.displayMetrics.density
        val dk = p.mode == "dark" || (p.mode == "system" && Th.dark)
        val bg = if (dk) 0xFF12171C.toInt() else 0xFFF4F6F5.toInt()
        val sf = if (dk) 0xFF1C242B.toInt() else 0xFFFFFFFF.toInt()
        val tx = if (dk) 0xFFFFFFFF.toInt() else 0xFF14201B.toInt()
        val sb = if (dk) 0xFF9FB0BA.toInt() else 0xFF5C6B66.toInt()
        val prim = parseCol(p.primary, Th.primary)
        val acc = parseCol(p.accent, Th.accent)
        val rtl = p.lang == "ar"
        val ds = p.dsg
        val sc = p.textScale.toFloat()
        val pw = 168 * d
        val ph = height - 10 * d
        val x0 = (width - pw) / 2f
        val y0 = 5 * d
        pt.style = Paint.Style.FILL
        pt.color = 0xFF050505.toInt()
        c.drawRoundRect(RectF(x0 - 4 * d, y0 - 4 * d, x0 + pw + 4 * d, y0 + ph + 4 * d), 24 * d, 24 * d, pt)
        pt.color = bg
        c.drawRoundRect(RectF(x0, y0, x0 + pw, y0 + ph), 20 * d, 20 * d, pt)
        val l = x0 + 10 * d
        val r = x0 + pw - 10 * d
        val ax = if (rtl) r else l
        pt.textAlign = if (rtl) Paint.Align.RIGHT else Paint.Align.LEFT
        val cardR = p.corner * d * 0.5f

        fun txt(s: String, x: Float, y: Float, sz: Float, col: Int, bold: Boolean, center: Boolean = false) {
            pt.color = col
            pt.textSize = sz * d * sc
            pt.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            val old = pt.textAlign
            if (center) pt.textAlign = Paint.Align.CENTER
            c.drawText(s, x, y, pt)
            pt.textAlign = old
        }

        fun cover(x: Float, y: Float, s: Float, col: Int) {
            pt.color = col
            val rc = RectF(x, y, x + s, y + s)
            when (ds.coverShape) {
                "circle" -> c.drawOval(rc, pt)
                "square" -> c.drawRect(rc, pt)
                else -> c.drawRoundRect(rc, s * 0.22f, s * 0.22f, pt)
            }
        }

        fun tri(cx: Float, cy: Float, s: Float, right: Boolean, col: Int) {
            val pa = Path()
            if (right) {
                pa.moveTo(cx - s / 2, cy - s / 2)
                pa.lineTo(cx + s / 2, cy)
                pa.lineTo(cx - s / 2, cy + s / 2)
            } else {
                pa.moveTo(cx + s / 2, cy - s / 2)
                pa.lineTo(cx - s / 2, cy)
                pa.lineTo(cx + s / 2, cy + s / 2)
            }
            pa.close()
            pt.color = col
            c.drawPath(pa, pt)
        }

        val titles = if (rtl) listOf("الملف الأول", "الملف الثاني", "الملف الثالث", "الملف الرابع")
        else listOf("First track", "Second track", "Third track", "Fourth track")
        val labels = if (rtl) mapOf("all" to "الكل", "cats" to "التصنيفات", "recent" to "الأخير", "fav" to "المفضلة", "most" to "الأكثر", "lists" to "القوائم")
        else mapOf("all" to "All", "cats" to "Categories", "recent" to "Recent", "fav" to "Favs", "most" to "Most", "lists" to "Lists")

        if (screen != "player") {
            txt(if (p.appName.isEmpty()) "..." else p.appName, ax, y0 + 28 * d, 14f, tx, true)
            val keys = ds.orderList().filter { secOn(p, it) }.take(4)
            val selKey = if (screen == "cats") "cats" else keys.firstOrNull()
            for ((i, k) in keys.withIndex()) {
                val w = 36 * d
                val x1 = if (rtl) r - i * (w + 4 * d) - w else l + i * (w + 4 * d)
                pt.color = if (k == selKey) prim else sf
                c.drawRoundRect(RectF(x1, y0 + 38 * d, x1 + w, y0 + 56 * d), 9 * d, 9 * d, pt)
                txt(labels[k] ?: k, x1 + w / 2, y0 + 50 * d, 6.5f, if (k == selKey) 0xFFFFFFFF.toInt() else tx, true, true)
            }
            val bottomLimit = y0 + ph - (if (ds.showMini) 52 * d else 10 * d)
            if (screen == "home") {
                val cs = when (ds.rowSize) {
                    "compact" -> 24f
                    "large" -> 38f
                    else -> 30f
                } * d
                val rh = cs + 8 * d
                var y = y0 + 64 * d
                for (i in 0 until 4) {
                    if (y + rh > bottomLimit) break
                    pt.color = sf
                    c.drawRoundRect(RectF(l, y, r, y + rh), cardR, cardR, pt)
                    val cx = if (rtl) r - 4 * d - cs else l + 4 * d
                    cover(cx, y + 4 * d, cs, prim)
                    val tx0 = if (rtl) cx - 6 * d else cx + cs + 6 * d
                    txt(titles[i], tx0, y + 4 * d + cs * 0.45f, 8f, if (i == 0) acc else tx, true)
                    txt("...", tx0, y + 4 * d + cs * 0.85f, 7f, sb, false)
                    y += rh + 4 * d
                }
            } else if (ds.catStyle == "grid") {
                val gap = 6 * d
                val cw = (pw - 20 * d - gap) / 2
                for (i in 0 until 4) {
                    val col = i % 2
                    val row = i / 2
                    val xx = if (rtl) r - cw - col * (cw + gap) else l + col * (cw + gap)
                    val yy = y0 + 64 * d + row * (cw + 20 * d)
                    if (yy + cw + 16 * d > bottomLimit) break
                    pt.color = sf
                    c.drawRoundRect(RectF(xx, yy, xx + cw, yy + cw + 16 * d), cardR, cardR, pt)
                    cover(xx + 6 * d, yy + 6 * d, cw - 12 * d, prim)
                    txt(titles[i], xx + cw / 2, yy + cw + 10 * d, 7.5f, tx, true, true)
                }
            } else {
                val cs = 30 * d
                var y = y0 + 64 * d
                for (i in 0 until 3) {
                    if (y + cs + 8 * d > bottomLimit) break
                    pt.color = sf
                    c.drawRoundRect(RectF(l, y, r, y + cs + 8 * d), cardR, cardR, pt)
                    val cx = if (rtl) r - 4 * d - cs else l + 4 * d
                    cover(cx, y + 4 * d, cs, prim)
                    val tx0 = if (rtl) cx - 6 * d else cx + cs + 6 * d
                    txt(titles[i], tx0, y + 4 * d + cs * 0.45f, 8f, tx, true)
                    txt("...", tx0, y + 4 * d + cs * 0.85f, 7f, sb, false)
                    y += cs + 12 * d
                }
            }
            if (ds.showMini) {
                val my = y0 + ph - 44 * d
                pt.color = sf
                c.drawRoundRect(RectF(x0 + 6 * d, my, x0 + pw - 6 * d, my + 36 * d), cardR, cardR, pt)
                val mc = if (rtl) r - 4 * d - 26 * d else l + 4 * d
                cover(mc, my + 5 * d, 26 * d, prim)
                val tx0 = if (rtl) mc - 6 * d else mc + 32 * d
                txt(titles[0], tx0, my + 17 * d, 8f, tx, true)
                pt.color = acc
                val pcx = if (rtl) x0 + 26 * d else x0 + pw - 26 * d
                c.drawCircle(pcx, my + 18 * d, 9 * d, pt)
            }
        } else {
            val cs = 92 * d
            cover(x0 + (pw - cs) / 2, y0 + 20 * d, cs, prim)
            txt(titles[0], x0 + pw / 2, y0 + 20 * d + cs + 18 * d, 10f, tx, true, true)
            txt("...", x0 + pw / 2, y0 + 20 * d + cs + 30 * d, 8f, sb, false, true)
            val sy = y0 + 20 * d + cs + 46 * d
            pt.color = sb
            c.drawRect(RectF(l, sy, r, sy + 2 * d), pt)
            pt.color = acc
            c.drawRect(RectF(l, sy, l + (r - l) * 0.4f, sy + 2 * d), pt)
            c.drawCircle(l + (r - l) * 0.4f, sy + d, 4 * d, pt)
            val cy = sy + 32 * d
            val mid = x0 + pw / 2
            val step = (r - l) / 5
            tri(mid - step, cy, 11 * d, false, tx)
            tri(mid + step, cy, 11 * d, true, tx)
            when (ds.playBtn) {
                "flat" -> tri(mid, cy, 16 * d, true, prim)
                "rounded" -> {
                    pt.color = prim
                    c.drawRoundRect(RectF(mid - 15 * d, cy - 15 * d, mid + 15 * d, cy + 15 * d), 8 * d, 8 * d, pt)
                    tri(mid, cy, 12 * d, true, 0xFFFFFFFF.toInt())
                }
                else -> {
                    pt.color = prim
                    c.drawCircle(mid, cy, 15 * d, pt)
                    tri(mid, cy, 12 * d, true, 0xFFFFFFFF.toInt())
                }
            }
            pt.style = Paint.Style.STROKE
            pt.strokeWidth = 1.5f * d
            pt.color = sb
            if (ds.pShuffle) c.drawCircle(mid - 2 * step, cy, 6 * d, pt)
            if (ds.pRepeat) c.drawCircle(mid + 2 * step, cy, 6 * d, pt)
            pt.style = Paint.Style.FILL
            val ex = ArrayList<String>()
            if (ds.pSpeed) ex.add("1x")
            if (ds.pSleep) ex.add("Zz")
            if (ds.pFav) ex.add("♥")
            if (ds.pAdd) ex.add("+")
            val ew = 26 * d
            val total = ex.size * ew + (ex.size - 1).coerceAtLeast(0) * 4 * d
            var ex0 = mid - total / 2
            for (s in ex) {
                pt.color = sf
                c.drawRoundRect(RectF(ex0, cy + 26 * d, ex0 + ew, cy + 44 * d), 9 * d, 9 * d, pt)
                txt(s, ex0 + ew / 2, cy + 38 * d, 7f, tx, true, true)
                ex0 += ew + 4 * d
            }
        }
    }
}

class DesignActivity : Activity() {
    private lateinit var repo: Repo
    private lateinit var p: Proj
    private lateinit var opts: LinearLayout
    private lateinit var sv: ScrollView
    private lateinit var pv: DPreview
    private var cb: ((Intent) -> Unit)? = null
    private val palette = listOf(
        "#0B6E4F", "#1B5E20", "#00695C", "#006064", "#0277BD", "#1565C0", "#283593", "#4527A0", "#6A1B9A",
        "#AD1457", "#C62828", "#E65100", "#F2C14E", "#F9A825", "#795548", "#455A64", "#212121", "#FFFFFF"
    )
    private val secNames = mapOf(
        "all" to "الكل", "cats" to "التصنيفات", "recent" to "آخر تشغيل",
        "fav" to "المفضلة", "most" to "الأكثر تشغيلاً", "lists" to "القوائم"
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
        val t = tv("المصمم: " + p.appName, 18f, Th.text, true)
        t.setPadding(dp(12), 0, 0, 0)
        head.addView(t, lp(w = 0, weight = 1f))
        root.addView(head, lp())

        val screens = chips(listOf("home" to "الرئيسية", "cats" to "التصنيفات", "player" to "المشغّل"), "home") {
            pv.screen = it
            pv.invalidate()
        }
        screens.setPadding(dp(12), dp(4), dp(12), dp(4))
        root.addView(screens, lp())
        pv = DPreview(this)
        pv.proj = p
        root.addView(pv, lp(h = dp(270)))

        sv = ScrollView(this)
        opts = vcol()
        opts.setPadding(dp(16), dp(4), dp(16), dp(32))
        sv.addView(opts)
        root.addView(sv, lp(h = 0, weight = 1f))
        setContentView(root)
        render()
    }

    override fun onPause() {
        super.onPause()
        if (::p.isInitialized) repo.save(p)
    }

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    }

    private fun changed() {
        pv.invalidate()
    }

    private fun lbl(s: String) = tv(s, 13f, Th.sub)

    private fun header(s: String) {
        opts.addView(tv(s, 16f, Th.text, true), lp(t = dp(22), b = dp(2)))
    }

    private fun addOpt(label: String, v: View) {
        opts.addView(lbl(label), lp(t = dp(12)))
        opts.addView(v, lp(t = dp(4)))
    }

    private fun colorField(label: String, cur: String, set: (String) -> Unit) {
        opts.addView(lbl(label), lp(t = dp(12)))
        val hx = edit("#RRGGBB", cur) { v ->
            if (Regex("#[0-9A-Fa-f]{6}").matches(v)) {
                set(v.uppercase())
                changed()
            }
        }
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        val row = hrow()
        hs.addView(row)
        for (c in palette) {
            val v = View(this)
            v.background = rect(parseCol(c, 0), dp(20).toFloat(), Th.sub, dp(1))
            v.setOnClickListener { hx.setText(c) }
            row.addView(v, lp(w = dp(34), h = dp(34), e = dp(8)))
        }
        opts.addView(hs, lp(t = dp(6)))
        opts.addView(hx, lp(t = dp(6)))
    }

    private fun scaleKey(): String {
        val s = p.textScale.toString()
        return if (s in listOf("0.9", "1.0", "1.15", "1.3")) s else "1.0"
    }

    private fun cornerKey(): String {
        val s = p.corner.toString()
        return if (s in listOf("4", "12", "16", "24")) s else "16"
    }

    private fun alphaKey(): String {
        val a = p.dsg.bgAlpha
        return listOf(0.12, 0.25, 0.4).minByOrNull { Math.abs(it - a) }.toString()
    }

    private fun secGet(k: String): Boolean = when (k) {
        "all" -> p.secAll
        "cats" -> p.secCats
        "recent" -> p.secRecent
        "fav" -> p.secFav
        "most" -> p.secMost
        else -> p.secLists
    }

    private fun secSet(k: String, v: Boolean) {
        when (k) {
            "all" -> p.secAll = v
            "cats" -> p.secCats = v
            "recent" -> p.secRecent = v
            "fav" -> p.secFav = v
            "most" -> p.secMost = v
            else -> p.secLists = v
        }
    }

    private fun move(list: MutableList<String>, i: Int, d: Int) {
        val j = i + d
        if (j in list.indices) {
            java.util.Collections.swap(list, i, j)
            p.dsg.order = list.joinToString(",")
            changed()
            render()
        }
    }

    private fun launch(i: Intent, f: (Intent) -> Unit) {
        cb = f
        startActivityForResult(i, 66)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(rc: Int, res: Int, data: Intent?) {
        super.onActivityResult(rc, res, data)
        if (rc == 66) {
            val f = cb
            cb = null
            if (res == RESULT_OK && data != null) f?.invoke(data)
        }
    }

    private fun bgRow() {
        val c = card()
        val r = hrow()
        val col = vcol()
        col.addView(tv("صورة الخلفية", 15f, Th.text, true))
        col.addView(tv(if (p.background.isEmpty()) "لم تُحدَّد" else "تم الاختيار", 12f, Th.sub))
        r.addView(col, lp(w = 0, weight = 1f))
        r.addView(mini("اختيار") {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "image/*"
            launch(i) { d ->
                val u = d.data ?: return@launch
                if (repo.importImage(u, File(repo.dir(p.id), "img/bg.jpg"), 1080, false, false)) {
                    p.background = "img/bg.jpg"
                    repo.save(p)
                    render()
                } else toast("تعذّرت قراءة الصورة")
            }
        })
        if (p.background.isNotEmpty()) {
            r.addView(mini("إزالة") {
                File(repo.dir(p.id), p.background).delete()
                p.background = ""
                repo.save(p)
                render()
            })
        }
        c.addView(r)
        opts.addView(c, lp(t = dp(8)))
    }

    private fun sectionsBlock() {
        val c = card()
        val list = p.dsg.orderList().toMutableList()
        for ((i, k) in list.withIndex()) {
            val r = hrow()
            r.addView(tv(secNames[k] ?: k, 15f, Th.text, true), lp(w = 0, weight = 1f))
            r.addView(mini(if (secGet(k)) "ظاهر" else "مخفي") {
                secSet(k, !secGet(k))
                changed()
                render()
            })
            r.addView(mini("↑") { move(list, i, -1) })
            r.addView(mini("↓") { move(list, i, 1) })
            c.addView(r, lp(t = dp(4)))
        }
        opts.addView(c, lp(t = dp(6)))
    }

    private fun templatesBlock() {
        opts.addView(btn("حفظ التصميم الحالي كقالب", false) {
            askText("اسم القالب", "") { n ->
                Templates.save(this, n, p)
                toast("تم حفظ القالب")
                render()
            }
        }, lp(t = dp(8)))
        for (t in Templates.builtins() + Templates.saved(this)) {
            val c = card()
            val r = hrow()
            r.addView(tv(t.name + (if (t.file == null) " (جاهز)" else ""), 15f, Th.text, true), lp(w = 0, weight = 1f))
            r.addView(mini("تطبيق") {
                confirm("تطبيق قالب «${t.name}» على هذا المشروع؟ (الصور لا تتغير)") {
                    p.applyDesign(t.json)
                    repo.save(p)
                    changed()
                    render()
                }
            })
            if (t.file != null) {
                r.addView(mini("حذف") {
                    t.file.delete()
                    render()
                })
            }
            c.addView(r)
            opts.addView(c, lp(t = dp(6)))
        }
    }

    private fun render() {
        val y = if (::sv.isInitialized) sv.scrollY else 0
        opts.removeAllViews()

        header("الألوان والنمط")
        addOpt("الوضع", chips(listOf("dark" to "داكن", "light" to "فاتح", "system" to "حسب النظام"), p.mode) {
            p.mode = it
            changed()
        })
        colorField("اللون الأساسي", p.primary) { p.primary = it }
        colorField("لون التمييز", p.accent) { p.accent = it }
        addOpt("الخط", chips(listOf("sans" to "عادي", "serif" to "Serif", "mono" to "Mono"), p.font) { p.font = it })
        addOpt("حجم النص", chips(listOf("0.9" to "صغير", "1.0" to "عادي", "1.15" to "كبير", "1.3" to "كبير جداً"), scaleKey()) {
            p.textScale = it.toDouble()
            changed()
        })
        addOpt("شكل البطاقات والأزرار", chips(listOf("4" to "حاد", "12" to "متوسط", "16" to "مدوّر", "24" to "دائري"), cornerKey()) {
            p.corner = it.toInt()
            changed()
        })

        header("الخلفية")
        bgRow()
        addOpt("شفافية الخلفية", chips(listOf("0.12" to "خفيفة", "0.25" to "متوسطة", "0.4" to "قوية"), alphaKey()) {
            p.dsg.bgAlpha = it.toDouble()
            changed()
        })

        header("التخطيط")
        addOpt("عرض التصنيفات", chips(listOf("list" to "قائمة", "grid" to "شبكة"), p.dsg.catStyle) {
            p.dsg.catStyle = it
            changed()
        })
        addOpt("حجم صور الملفات", chips(listOf("compact" to "مدمج", "normal" to "عادي", "large" to "كبير"), p.dsg.rowSize) {
            p.dsg.rowSize = it
            changed()
        })
        addOpt("شكل الصور", chips(listOf("rounded" to "مدوّر", "circle" to "دائري", "square" to "مربع"), p.dsg.coverShape) {
            p.dsg.coverShape = it
            changed()
        })

        header("الأقسام وترتيبها")
        sectionsBlock()

        header("المشغّل")
        addOpt("زر التشغيل", chips(listOf("circle" to "دائري", "rounded" to "مستدير", "flat" to "بلا خلفية"), p.dsg.playBtn) {
            p.dsg.playBtn = it
            changed()
        })
        opts.addView(lbl("العناصر الظاهرة"), lp(t = dp(12)))
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        val row = hrow()
        hs.addView(row)
        row.addView(toggleChip("المشغّل المصغّر", p.dsg.showMini) { p.dsg.showMini = it; changed() }, lp(w = -2, e = dp(8)))
        row.addView(toggleChip("السرعة", p.dsg.pSpeed) { p.dsg.pSpeed = it; changed() }, lp(w = -2, e = dp(8)))
        row.addView(toggleChip("مؤقت النوم", p.dsg.pSleep) { p.dsg.pSleep = it; changed() }, lp(w = -2, e = dp(8)))
        row.addView(toggleChip("العشوائي", p.dsg.pShuffle) { p.dsg.pShuffle = it; changed() }, lp(w = -2, e = dp(8)))
        row.addView(toggleChip("التكرار", p.dsg.pRepeat) { p.dsg.pRepeat = it; changed() }, lp(w = -2, e = dp(8)))
        row.addView(toggleChip("المفضلة", p.dsg.pFav) { p.dsg.pFav = it; changed() }, lp(w = -2, e = dp(8)))
        row.addView(toggleChip("إضافة لقائمة", p.dsg.pAdd) { p.dsg.pAdd = it; changed() }, lp(w = -2, e = dp(8)))
        opts.addView(hs, lp(t = dp(4)))

        header("القوالب")
        templatesBlock()

        sv.post { sv.scrollTo(0, y) }
    }
}
