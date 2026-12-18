package com.audiofactory.poc

import java.io.ByteArrayOutputStream

object Axml {
    const val STR = 3
    const val INT = 0x10
    const val BOOL = 0x12
    private const val URI = "http://schemas.android.com/apk/res/android"
    private val IDS = mapOf(
        "label" to 0x01010001,
        "name" to 0x01010003,
        "exported" to 0x01010010,
        "versionCode" to 0x0101021b,
        "versionName" to 0x0101021c,
        "minSdkVersion" to 0x0101020c,
        "targetSdkVersion" to 0x01010270
    )

    class Attr(val name: String, val android: Boolean, val type: Int, val value: Any)
    class El(val tag: String, val attrs: List<Attr> = emptyList(), val kids: List<El> = emptyList())

    private class Out {
        val b = ByteArrayOutputStream()
        val size get() = b.size()
        fun u8(v: Int) { b.write(v and 0xff) }
        fun u16(v: Int) { u8(v); u8(v shr 8) }
        fun u32(v: Int) { u16(v and 0xffff); u16(v ushr 16) }
        fun raw(a: ByteArray) { b.write(a) }
        fun bytes(): ByteArray = b.toByteArray()
    }

    fun build(root: El): ByteArray {
        val pool = ArrayList<String>()
        fun idx(s: String): Int {
            val i = pool.indexOf(s)
            if (i >= 0) return i
            pool.add(s)
            return pool.size - 1
        }
        val idNames = LinkedHashSet<String>()
        fun scan(e: El) {
            e.attrs.filter { it.android }.forEach { idNames.add(it.name) }
            e.kids.forEach { scan(it) }
        }
        scan(root)
        val ordered = idNames.sortedBy { IDS.getValue(it) }
        ordered.forEach { idx(it) }
        val nsIdx = idx("android")
        val uriIdx = idx(URI)
        fun scan2(e: El) {
            idx(e.tag)
            for (a in e.attrs) {
                idx(a.name)
                if (a.type == STR) idx(a.value as String)
            }
            e.kids.forEach { scan2(it) }
        }
        scan2(root)

        val body = Out()
        var line = 1
        fun element(e: El) {
            val attrs = e.attrs.sortedBy { if (it.android) IDS.getValue(it.name) else 0 }
            body.u16(0x0102); body.u16(16); body.u32(36 + 20 * attrs.size)
            body.u32(line++); body.u32(-1); body.u32(-1); body.u32(idx(e.tag))
            body.u16(0x14); body.u16(0x14); body.u16(attrs.size)
            body.u16(0); body.u16(0); body.u16(0)
            for (a in attrs) {
                body.u32(if (a.android) uriIdx else -1)
                body.u32(idx(a.name))
                when (a.type) {
                    STR -> {
                        val s = idx(a.value as String)
                        body.u32(s); body.u16(8); body.u8(0); body.u8(STR); body.u32(s)
                    }
                    INT -> {
                        body.u32(-1); body.u16(8); body.u8(0); body.u8(INT); body.u32(a.value as Int)
                    }
                    else -> {
                        body.u32(-1); body.u16(8); body.u8(0); body.u8(BOOL)
                        body.u32(if (a.value as Boolean) -1 else 0)
                    }
                }
            }
            e.kids.forEach { element(it) }
            body.u16(0x0103); body.u16(16); body.u32(24)
            body.u32(line++); body.u32(-1); body.u32(-1); body.u32(idx(e.tag))
        }
        element(root)

        val strs = Out()
        val offs = ArrayList<Int>()
        for (s in pool) {
            offs.add(strs.size)
            strs.u16(s.length)
            for (ch in s) strs.u16(ch.code)
            strs.u16(0)
        }
        while (strs.size % 4 != 0) strs.u8(0)
        val stringsStart = 28 + 4 * pool.size
        val pc = Out()
        pc.u16(1); pc.u16(28); pc.u32(stringsStart + strs.size)
        pc.u32(pool.size); pc.u32(0); pc.u32(0); pc.u32(stringsStart); pc.u32(0)
        offs.forEach { pc.u32(it) }
        pc.raw(strs.bytes())

        val rm = Out()
        rm.u16(0x0180); rm.u16(8); rm.u32(8 + 4 * ordered.size)
        ordered.forEach { rm.u32(IDS.getValue(it)) }

        val nsStart = Out()
        nsStart.u16(0x0100); nsStart.u16(16); nsStart.u32(24)
        nsStart.u32(1); nsStart.u32(-1); nsStart.u32(nsIdx); nsStart.u32(uriIdx)
        val nsEnd = Out()
        nsEnd.u16(0x0101); nsEnd.u16(16); nsEnd.u32(24)
        nsEnd.u32(1); nsEnd.u32(-1); nsEnd.u32(nsIdx); nsEnd.u32(uriIdx)

        val total = 8 + pc.size + rm.size + nsStart.size + body.size + nsEnd.size
        val out = Out()
        out.u16(3); out.u16(8); out.u32(total)
        out.raw(pc.bytes()); out.raw(rm.bytes()); out.raw(nsStart.bytes())
        out.raw(body.bytes()); out.raw(nsEnd.bytes())
        return out.bytes()
    }
}
