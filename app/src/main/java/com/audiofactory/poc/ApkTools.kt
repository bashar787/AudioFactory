package com.audiofactory.poc

import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CountingOut(out: OutputStream) : FilterOutputStream(out) {
    var count = 0L
    override fun write(b: Int) {
        out.write(b)
        count++
    }
    override fun write(b: ByteArray, off: Int, len: Int) {
        out.write(b, off, len)
        count += len
    }
}

class AlignedZip(file: File) : Closeable {
    private val counter = CountingOut(BufferedOutputStream(FileOutputStream(file), 64 * 1024))
    private val zos = ZipOutputStream(counter)

    fun addDeflated(name: String, write: (OutputStream) -> Unit) {
        zos.putNextEntry(ZipEntry(name))
        write(zos)
        zos.closeEntry()
    }

    fun addStored(name: String, size: Long, crc: Long, write: (OutputStream) -> Unit) {
        val e = ZipEntry(name)
        e.method = ZipEntry.STORED
        e.size = size
        e.compressedSize = size
        e.crc = crc
        val base = counter.count + 30 + name.toByteArray(Charsets.UTF_8).size
        val pad = ((4 - (base % 4)) % 4).toInt()
        if (pad != 0) {
            val k = pad + 4
            val extra = ByteArray(k)
            extra[0] = 0x35
            extra[1] = 0xD9.toByte()
            extra[2] = (k - 4).toByte()
            extra[3] = 0
            e.extra = extra
        }
        zos.putNextEntry(e)
        write(zos)
        zos.closeEntry()
    }

    override fun close() {
        zos.close()
    }
}

object ManifestPatcher {
    class Result(val bytes: ByteArray, val oldPackage: String, val changed: Int)

    private fun u16(b: ByteBuffer, p: Int): Int = b.getShort(p).toInt() and 0xffff
    private fun u32(b: ByteBuffer, p: Int): Int = b.getInt(p)

    private fun ByteArrayOutputStream.w16(v: Int) {
        write(v and 0xff)
        write((v shr 8) and 0xff)
    }

    private fun ByteArrayOutputStream.w32(v: Int) {
        w16(v and 0xffff)
        w16(v ushr 16)
    }

    private fun readStr(b: ByteBuffer, start: Int, utf8: Boolean): String {
        var p = start
        if (utf8) {
            var cl = b.get(p).toInt() and 0xff
            p++
            if (cl and 0x80 != 0) {
                cl = ((cl and 0x7f) shl 8) or (b.get(p).toInt() and 0xff)
                p++
            }
            var bl = b.get(p).toInt() and 0xff
            p++
            if (bl and 0x80 != 0) {
                bl = ((bl and 0x7f) shl 8) or (b.get(p).toInt() and 0xff)
                p++
            }
            val arr = ByteArray(bl)
            for (i in 0 until bl) arr[i] = b.get(p + i)
            return String(arr, Charsets.UTF_8)
        }
        var l = u16(b, p)
        p += 2
        if (l and 0x8000 != 0) {
            l = ((l and 0x7fff) shl 16) or u16(b, p)
            p += 2
        }
        val chars = CharArray(l)
        for (i in 0 until l) chars[i] = u16(b, p + 2 * i).toChar()
        return String(chars)
    }

    private fun len8(o: ByteArrayOutputStream, n: Int) {
        require(n <= 0x7fff) { "string too long" }
        if (n > 127) {
            o.write((n shr 8) or 0x80)
            o.write(n and 0xff)
        } else {
            o.write(n)
        }
    }

    private fun writeStr(o: ByteArrayOutputStream, s: String, utf8: Boolean) {
        if (utf8) {
            val bytes = s.toByteArray(Charsets.UTF_8)
            len8(o, s.length)
            len8(o, bytes.size)
            o.write(bytes)
            o.write(0)
        } else {
            require(s.length <= 0x7fff) { "string too long" }
            o.w16(s.length)
            for (c in s) o.w16(c.code)
            o.w16(0)
        }
    }

    fun patch(src: ByteArray, newPkg: String, newLabel: String, versionCode: Int, versionName: String): Result {
        val data = src.copyOf()
        val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        require(u16(b, 0) == 3) { "not a binary manifest" }
        val ps = 8
        require(u16(b, ps) == 1) { "string pool is not the first chunk" }
        val poolSize = u32(b, ps + 4)
        val count = u32(b, ps + 8)
        require(u32(b, ps + 12) == 0) { "styled strings are not supported" }
        val flags = u32(b, ps + 16)
        val utf8 = (flags and 0x100) != 0
        val stringsStart = u32(b, ps + 20)
        val strings = ArrayList<String>()
        for (i in 0 until count) {
            val off = u32(b, ps + 28 + 4 * i)
            strings.add(readStr(b, ps + stringsStart + off, utf8))
        }

        var oldPkg = ""
        var labelIdx = -1
        var vnIdx = -1
        var gotVc = false
        val protect = HashSet<Int>()
        val comps = setOf("activity", "service", "receiver", "provider", "activity-alias")
        val classAttrs = setOf("appComponentFactory", "parentActivityName", "targetActivity", "backupAgent", "manageSpaceActivity")

        var p = ps + poolSize
        while (p + 8 <= data.size) {
            val type = u16(b, p)
            val size = u32(b, p + 4)
            if (size <= 0) break
            if (type == 0x0102) {
                val el = strings[u32(b, p + 20)]
                val attrStart = u16(b, p + 24)
                val attrSize = u16(b, p + 26)
                val attrCount = u16(b, p + 28)
                for (k in 0 until attrCount) {
                    val a = p + 16 + attrStart + k * attrSize
                    val nm = u32(b, a + 4)
                    if (nm < 0 || nm >= strings.size) continue
                    val an = strings[nm]
                    val vt = b.get(a + 15).toInt() and 0xff
                    val v = u32(b, a + 16)
                    val sIdx = if (vt == 3) v else -1
                    if (el == "manifest" && an == "package" && sIdx >= 0) oldPkg = strings[sIdx]
                    if (el == "manifest" && an == "versionCode" && (vt == 0x10 || vt == 0x11)) {
                        b.putInt(a + 16, versionCode)
                        gotVc = true
                    }
                    if (el == "manifest" && an == "versionName" && sIdx >= 0) vnIdx = sIdx
                    if (el == "application" && an == "label" && sIdx >= 0) labelIdx = sIdx
                    if (an == "name" && sIdx >= 0 && (el == "application" || el in comps)) protect.add(sIdx)
                    if (an in classAttrs && sIdx >= 0) protect.add(sIdx)
                }
            }
            p += size
        }
        require(oldPkg.isNotEmpty()) { "package attribute not found" }
        require(gotVc) { "versionCode attribute not found" }
        require(labelIdx >= 0) { "application label is not a plain string" }

        var changed = 0
        val newStrings = ArrayList<String>()
        for (i in strings.indices) {
            val s = strings[i]
            val n = when {
                i == labelIdx -> newLabel
                i == vnIdx -> versionName
                i in protect -> s
                s == oldPkg -> newPkg
                s.startsWith("$oldPkg.") -> newPkg + s.substring(oldPkg.length)
                else -> s
            }
            if (n != s) changed++
            newStrings.add(n)
        }

        val pool = ByteArrayOutputStream()
        val offs = IntArray(newStrings.size)
        for (i in newStrings.indices) {
            offs[i] = pool.size()
            writeStr(pool, newStrings[i], utf8)
        }
        while (pool.size() % 4 != 0) pool.write(0)
        val newStart = 28 + 4 * newStrings.size
        val newPoolSize = newStart + pool.size()
        val restStart = ps + poolSize
        val rest = data.size - restStart

        val out = ByteArrayOutputStream()
        out.w16(3)
        out.w16(8)
        out.w32(8 + newPoolSize + rest)
        out.w16(1)
        out.w16(28)
        out.w32(newPoolSize)
        out.w32(newStrings.size)
        out.w32(0)
        out.w32(flags and 1.inv())
        out.w32(newStart)
        out.w32(0)
        for (o in offs) out.w32(o)
        out.write(pool.toByteArray())
        out.write(data, restStart, rest)
        return Result(out.toByteArray(), oldPkg, changed)
    }
}
