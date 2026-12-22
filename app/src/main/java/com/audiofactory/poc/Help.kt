package com.audiofactory.poc

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView

object Help {
    private val steps = listOf(
        "1" to "اضغط «إنشاء تطبيق جديد» واكتب اسم تطبيقك.",
        "2" to "في «الهوية» اختر الأيقونة والألوان، وفي «معلومات» راجع معرّف الحزمة (لا يتكرر بين تطبيقين).",
        "3" to "في «المحتوى» أضف التصنيفات، ثم «إضافة ملفات» أو «استيراد مجلد» (كل مجلد فرعي يصبح تصنيفاً).",
        "4" to "اختياري: «الصوت» لضغط الملفات (Opus بمعدل 48 إلى 64 للكلام)، و«المصمم» لتخصيص الشكل بمعاينة حية.",
        "5" to "في «البناء» اضغط «ابنِ APK» ثم «مشاركة» أو «حفظ في الهاتف»."
    )

    private val notes = listOf(
        "احفظ نسخة من مفتاح التوقيع («الأمان والسجل» ثم تصدير المفتاح)، فبدونه لا تستطيع تحديث التطبيق المثبّت.",
        "لتحديث تطبيق: عدّل مشروعه وابنِه ثانية، ثم ثبّته فوق القديم.",
        "للتثبيت على هاتف آخر: افتح ملف APK واسمح بـ«تثبيت التطبيقات غير المعروفة».",
        "التطبيقات الناتجة تعمل دون إنترنت.",
        "أنشئ نسخة احتياطية للمشروع قبل أي تغيير كبير."
    )

    fun content(ctx: Context): LinearLayout {
        val col = ctx.vcol()
        for ((n, s) in steps) {
            val r = ctx.hrow()
            val badge = ctx.tv(n, 13f, 0xFFFFFFFF.toInt(), true)
            badge.gravity = Gravity.CENTER
            badge.background = rect(Th.primary, ctx.dp(12).toFloat())
            r.addView(badge, lp(w = ctx.dp(24), h = ctx.dp(24), e = ctx.dp(10)))
            r.addView(ctx.tv(s, 14f, Th.text), lp(w = 0, weight = 1f))
            col.addView(r, lp(t = ctx.dp(8)))
        }
        col.addView(ctx.tv("مهم", 14f, Th.accent, true), lp(t = ctx.dp(14)))
        for (s in notes) col.addView(ctx.tv("• $s", 13f, Th.sub), lp(t = ctx.dp(4)))
        return col
    }

    fun helpCard(ctx: Context, onHide: () -> Unit): LinearLayout {
        val c = ctx.card()
        c.addView(ctx.tv("ابدأ في 5 خطوات", 16f, Th.accent, true))
        c.addView(content(ctx))
        c.addView(ctx.btn("إخفاء البطاقة", false) { onHide() }, lp(t = ctx.dp(12)))
        return c
    }

    fun dialog(ctx: Context) {
        val sv = ScrollView(ctx)
        val box = content(ctx)
        box.setPadding(ctx.dp(20), ctx.dp(8), ctx.dp(20), ctx.dp(8))
        box.layoutDirection = View.LAYOUT_DIRECTION_RTL
        sv.addView(box)
        ctx.dlg().setTitle("دليل الاستخدام").setView(sv).setPositiveButton("إغلاق", null).show()
    }
}
