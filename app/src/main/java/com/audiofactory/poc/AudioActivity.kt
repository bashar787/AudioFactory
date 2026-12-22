package com.audiofactory.poc

import android.app.Activity
import android.app.AlertDialog
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.util.zip.CRC32

class AudioActivity : Activity() {
    private lateinit var repo: Repo
    private lateinit var p: Proj
    private lateinit var col: LinearLayout
    private var opus = true
    private var kbps = 64
    private var mono = false
    private val selected = HashSet<String>()
    @Volatile private var cancel = false
    private var prog: AlertDialog? = null
    private var progTv: TextView? = null
    private var report = ""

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
        val t = tv("الصوت: " + p.appName, 18f, Th.text, true)
        t.setPadding(dp(12), 0, 0, 0)
        head.addView(t, lp(w = 0, weight = 1f))
        root.addView(head, lp())
        val sv = ScrollView(this)
        col = vcol()
        col.setPadding(dp(16), dp(4), dp(16), dp(32))
        sv.addView(col)
        root.addView(sv, lp(h = 0, weight = 1f))
        setContentView(root)
        opus = Compress.opusOk()
        if (!opus && !Compress.aacOk()) opus = false
        render()
    }

    private fun toast(s: String) {
        runOnUiThread { Toast.makeText(this, s, Toast.LENGTH_LONG).show() }
    }

    private fun showProgress(msg: String, cancellable: Boolean) {
        runOnUiThread {
            val t = tv(msg)
            t.setPadding(dp(24), dp(20), dp(24), dp(20))
            progTv = t
            val b = dlg().setView(t).setCancelable(false)
            if (cancellable) b.setNegativeButton("إيقاف") { _, _ -> cancel = true }
            prog = b.show()
        }
    }

    private fun setProg(s: String) {
        runOnUiThread { progTv?.text = s }
    }

    private fun hideProgress() {
        runOnUiThread {
            prog?.dismiss()
            prog = null
        }
    }

    private fun dirOf() = repo.dir(p.id)

    private fun origOf(t: Trk): File? = File(dirOf(), "orig").listFiles()?.firstOrNull { it.name.startsWith(t.id + ".") }

    private fun origSize(): Long {
        var s = 0L
        File(dirOf(), "orig").walkTopDown().forEach { if (it.isFile) s += it.length() }
        return s
    }

    private fun render() {
        col.removeAllViews()
        val total = p.tracks.sumOf { it.size }
        val osz = origSize()
        val scope = p.tracks.filter { selected.isEmpty() || it.id in selected }
        val est = scope.sumOf { Compress.estimate(it.durMs, kbps) }
        val cur = scope.sumOf { it.size }

        val c1 = card()
        c1.addView(tv("ملخص الصوتيات", 16f, Th.text, true))
        c1.addView(tv("${p.tracks.size} ملف · ${fmtSize(total)}", 14f, Th.text), lp(t = dp(6)))
        val fm = p.tracks.groupingBy { File(it.file).extension.lowercase() }.eachCount()
        c1.addView(tv("الصيغ: " + fm.entries.joinToString(" · ") { "${it.key} ×${it.value}" }, 13f, Th.sub), lp(t = dp(2)))
        c1.addView(tv("الأصول المحفوظة: ${fmtSize(osz)}", 13f, Th.sub), lp(t = dp(2)))
        col.addView(c1, lp(t = dp(8)))

        val c2 = card()
        c2.addView(tv("ضغط الصوت", 16f, Th.text, true))
        val codecs = ArrayList<Pair<String, String>>()
        if (Compress.opusOk()) codecs.add("opus" to "Opus (موصى به)")
        if (Compress.aacOk()) codecs.add("aac" to "AAC")
        if (codecs.isEmpty()) {
            c2.addView(tv("لا يوجد مرمّز صوت مناسب على هذا الجهاز.", 14f, Th.danger), lp(t = dp(8)))
        } else {
            if (opus && !Compress.opusOk()) opus = false
            if (!opus && !Compress.aacOk()) opus = true
            c2.addView(tv("الصيغة", 13f, Th.sub), lp(t = dp(10)))
            c2.addView(chips(codecs, if (opus) "opus" else "aac") {
                opus = it == "opus"
                render()
            }, lp(t = dp(4)))
            c2.addView(tv("معدل البت", 13f, Th.sub), lp(t = dp(10)))
            c2.addView(
                chips(listOf(32, 48, 64, 96, 128, 192).map { it.toString() to "$it kbps" }, kbps.toString()) {
                    kbps = it.toInt()
                    render()
                },
                lp(t = dp(4))
            )
            c2.addView(toggleChip("أحادي (Mono): توفير أكبر", mono) {
                mono = it
                render()
            }, lp(t = dp(10)))
            c2.addView(tv("AAC بأقل من 64 kbps يُحوَّل تلقائياً إلى أحادي. Opus للكلام والتلاوة عادةً 48 إلى 64.", 12f, Th.sub), lp(t = dp(6)))
            val sc = hrow()
            sc.addView(btn(if (selected.isEmpty()) "النطاق: كل الملفات" else "النطاق: ${selected.size} ملف", false) { pickScope() }, lp(w = 0, weight = 1f, e = dp(8)))
            if (selected.isNotEmpty()) sc.addView(btn("الكل", false) {
                selected.clear()
                render()
            })
            c2.addView(sc, lp(t = dp(10)))
            val save = if (cur > 0) 100 - (est * 100 / cur).toInt() else 0
            c2.addView(tv("الحالي ${fmtSize(cur)} ← التقدير ${fmtSize(est)} (توفير نحو $save%)", 14f, Th.accent, true), lp(t = dp(10)))
            c2.addView(btn("بدء الضغط (${scope.size} ملف)") {
                val name = if (opus) "Opus" else "AAC"
                confirm("سيُضغط ${scope.size} ملف إلى $name بمعدل $kbps kbps${if (mono) " أحادي" else ""}. الأصول تُحفظ ويمكن استعادتها. متابعة؟") { startCompress(scope) }
            }, lp(t = dp(10)))
        }
        col.addView(c2, lp(t = dp(12)))

        if (report.isNotEmpty()) {
            val rc = card()
            rc.addView(tv("تقرير آخر عملية", 15f, Th.text, true))
            val t = tv(report, 13f, Th.text)
            t.setTextIsSelectable(true)
            rc.addView(t, lp(t = dp(6)))
            col.addView(rc, lp(t = dp(12)))
        }

        val c3 = card()
        c3.addView(tv("الأصول والمقارنة", 16f, Th.text, true))
        c3.addView(btn("مقارنة الأصل بالمضغوط (استماع)", false) { pickCompare() }, lp(t = dp(10)))
        c3.addView(btn("استعادة كل الأصول", false) {
            confirm("إرجاع كل الملفات إلى أصولها وإلغاء الضغط؟") { restoreAll() }
        }, lp(t = dp(8)))
        c3.addView(btn("حذف الأصول لتوفير المساحة (${fmtSize(osz)})", false) {
            confirm("حذف الأصول نهائياً؟ لن تستطيع استعادة الجودة الأصلية بعدها.") {
                File(dirOf(), "orig").deleteRecursively()
                render()
            }
        }, lp(t = dp(8)))
        col.addView(c3, lp(t = dp(12)))

        val c4 = card()
        c4.addView(tv("تحليل المشروع", 16f, Th.text, true))
        c4.addView(tv("يفحص الملفات المفقودة والتالفة والمكررة.", 13f, Th.sub), lp(t = dp(4)))
        c4.addView(btn("ابدأ التحليل", false) { analyze() }, lp(t = dp(10)))
        col.addView(c4, lp(t = dp(12)))
    }

    private fun pickScope() {
        val names = p.tracks.map { it.title }.toTypedArray<CharSequence>()
        val checked = BooleanArray(p.tracks.size) { p.tracks[it].id in selected }
        dlg().setTitle("اختر الملفات")
            .setMultiChoiceItems(names, checked) { _, i, on -> checked[i] = on }
            .setPositiveButton("موافق") { _, _ ->
                selected.clear()
                for (i in p.tracks.indices) if (checked[i]) selected.add(p.tracks[i].id)
                render()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun startCompress(list: List<Trk>) {
        if (list.isEmpty()) return
        cancel = false
        showProgress("جارٍ البدء...", true)
        val useOpus = opus
        val rate = kbps
        val mn = mono
        Thread {
            var before = 0L
            var after = 0L
            var ok = 0
            var skipped = 0
            var failed = 0
            val sb = StringBuilder()
            val dir = dirOf()
            val origDir = File(dir, "orig")
            origDir.mkdirs()
            for ((i, t) in list.withIndex()) {
                if (cancel) break
                val curF = File(dir, t.file)
                val origExisting = origOf(t)
                val src = origExisting ?: curF
                if (!src.exists()) {
                    failed++
                    sb.append("✗ ${t.title}: الملف مفقود\n")
                    continue
                }
                val label = "${i + 1}/${list.size}\n${t.title}"
                setProg(label + "\n0%")
                val tmp = File(dir, "media/${t.id}.cmp")
                tmp.parentFile?.mkdirs()
                tmp.delete()
                val err = Compress.encode(src, tmp, Compress.Opt(useOpus, rate, mn), { cancel }) { f ->
                    setProg(label + "\n" + (f * 100).toInt() + "%")
                }
                if (err != null) {
                    tmp.delete()
                    if (err != "أُوقف") {
                        failed++
                        sb.append("✗ ${t.title}: $err\n")
                    }
                    continue
                }
                val d1 = Compress.duration(src)
                val d2 = Compress.duration(tmp)
                if (d2 <= 0 || (d1 > 0 && Math.abs(d1 - d2) > Math.max(1500L, d1 / 25))) {
                    tmp.delete()
                    failed++
                    sb.append("✗ ${t.title}: فشل التحقق من المدة\n")
                    continue
                }
                val oldSize = src.length()
                if (origExisting == null && tmp.length() >= oldSize * 0.98) {
                    tmp.delete()
                    skipped++
                    before += oldSize
                    after += oldSize
                    continue
                }
                val ext = if (useOpus) "opus" else "m4a"
                val fin = File(dir, "media/${t.id}.$ext")
                if (origExisting == null) {
                    if (!curF.renameTo(File(origDir, curF.name))) {
                        tmp.delete()
                        failed++
                        sb.append("✗ ${t.title}: تعذّر حفظ الأصل\n")
                        continue
                    }
                } else {
                    curF.delete()
                }
                fin.delete()
                if (!tmp.renameTo(fin)) {
                    failed++
                    sb.append("✗ ${t.title}: تعذّر حفظ المضغوط\n")
                    continue
                }
                t.file = "media/${t.id}.$ext"
                t.size = fin.length()
                t.durMs = d2
                before += oldSize
                after += fin.length()
                ok++
                repo.save(p)
            }
            repo.save(p)
            hideProgress()
            val saved = if (before > 0) 100 - (after * 100 / before).toInt() else 0
            val head = (if (cancel) "أُوقفت العملية يدوياً.\n" else "") +
                "ضُغط $ok · بلا توفير $skipped · فشل $failed\n" +
                "قبل ${fmtSize(before)} ← بعد ${fmtSize(after)} (توفير $saved%)\n" +
                (if (useOpus) "Opus" else "AAC") + " $rate kbps" + (if (mn) " أحادي" else "") + "\n"
            report = head + sb.toString()
            runOnUiThread { render() }
        }.start()
    }

    private fun restoreAll() {
        val dir = dirOf()
        var n = 0
        for (t in p.tracks) {
            val o = origOf(t) ?: continue
            val cur = File(dir, t.file)
            val back = File(dir, "media/" + o.name)
            cur.delete()
            if (o.renameTo(back)) {
                t.file = "media/" + o.name
                t.size = back.length()
                n++
            }
        }
        repo.save(p)
        report = "تمت استعادة $n ملف إلى أصله"
        render()
    }

    private fun pickCompare() {
        val list = p.tracks.filter { origOf(it) != null }
        if (list.isEmpty()) {
            toast("لا توجد ملفات مضغوطة للمقارنة")
            return
        }
        choose("اختر ملفاً", list.map { it.title }) { compare(list[it]) }
    }

    private fun compare(t: Trk) {
        val o = origOf(t) ?: return
        val cur = File(dirOf(), t.file)
        var mp: MediaPlayer? = null
        fun stop() {
            try {
                mp?.stop()
            } catch (e: Exception) {
                // ignore
            }
            mp?.release()
            mp = null
        }
        fun play(f: File) {
            stop()
            try {
                val m = MediaPlayer()
                m.setDataSource(f.absolutePath)
                m.prepare()
                m.start()
                mp = m
            } catch (e: Exception) {
                toast("تعذّر التشغيل")
            }
        }
        val box = vcol()
        box.setPadding(dp(20), dp(8), dp(20), dp(8))
        box.layoutDirection = View.LAYOUT_DIRECTION_RTL
        box.addView(btn("الأصل ▶  (${fmtSize(o.length())})") { play(o) })
        box.addView(btn("المضغوط ▶  (${fmtSize(cur.length())})") { play(cur) }, lp(t = dp(8)))
        box.addView(btn("إيقاف", false) { stop() }, lp(t = dp(8)))
        dlg().setTitle(t.title).setView(box).setOnDismissListener { stop() }.show()
    }

    private fun crc(f: File): Long {
        val c = CRC32()
        f.inputStream().use { i ->
            val buf = ByteArray(65536)
            while (true) {
                val n = i.read(buf)
                if (n < 0) break
                c.update(buf, 0, n)
            }
        }
        return c.value
    }

    private fun analyze() {
        showProgress("جارٍ التحليل...", false)
        Thread {
            val dir = dirOf()
            val missing = ArrayList<Trk>()
            val corrupt = ArrayList<Trk>()
            val bySize = HashMap<Long, MutableList<Trk>>()
            for ((i, t) in p.tracks.withIndex()) {
                setProg("فحص ${i + 1}/${p.tracks.size}")
                val f = File(dir, t.file)
                if (!f.exists()) {
                    missing.add(t)
                    continue
                }
                if (Compress.duration(f) <= 0) corrupt.add(t)
                bySize.getOrPut(f.length()) { ArrayList() }.add(t)
            }
            val dups = ArrayList<Trk>()
            for ((_, g) in bySize) {
                if (g.size < 2) continue
                val seen = HashSet<Long>()
                for (t in g) {
                    val c = crc(File(dir, t.file))
                    if (!seen.add(c)) dups.add(t)
                }
            }
            hideProgress()
            val msg = "الملفات: ${p.tracks.size}\n" +
                "مفقودة: ${missing.size}\n" +
                "تالفة أو غير مقروءة: ${corrupt.size}\n" +
                "مكررة: ${dups.size}" +
                (if (dups.isNotEmpty()) "\n(يبقى الأول من كل مجموعة)" else "")
            runOnUiThread {
                val b = dlg().setTitle("نتيجة التحليل").setMessage(msg).setNegativeButton("إغلاق", null)
                if (dups.isNotEmpty()) b.setPositiveButton("حذف المكرر") { _, _ -> removeTracks(dups) }
                if (missing.isNotEmpty() || corrupt.isNotEmpty()) {
                    b.setNeutralButton("حذف التالف والمفقود") { _, _ -> removeTracks(missing + corrupt) }
                }
                b.show()
            }
        }.start()
    }

    private fun removeTracks(list: List<Trk>) {
        for (t in list) {
            File(dirOf(), t.file).delete()
            origOf(t)?.delete()
            p.tracks.remove(t)
        }
        repo.save(p)
        report = "حُذف ${list.size} ملف"
        render()
    }
}
