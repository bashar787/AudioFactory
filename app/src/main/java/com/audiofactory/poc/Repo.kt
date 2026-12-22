package com.audiofactory.poc

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import org.json.JSONObject

class Repo(val ctx: Context) {
    class Doc(val id: String, val uri: Uri, val name: String, val isDir: Boolean)

    val root: File = File(ctx.filesDir, "projects").also { it.mkdirs() }
    val outDir: File = File(ctx.filesDir, "out").also { it.mkdirs() }

    fun dir(id: String) = File(root, id)

    fun load(id: String): Proj? {
        val f = File(dir(id), "project.json")
        if (!f.exists()) return null
        return try {
            Proj.fromJson(id, JSONObject(f.readText()))
        } catch (e: Exception) {
            null
        }
    }

    fun save(p: Proj) {
        p.modified = System.currentTimeMillis()
        val d = dir(p.id)
        d.mkdirs()
        val tmp = File(d, "project.json.tmp")
        tmp.writeText(p.toJson().toString())
        val f = File(d, "project.json")
        if (!tmp.renameTo(f)) {
            f.delete()
            tmp.renameTo(f)
        }
    }

    fun list(): List<Proj> {
        val out = ArrayList<Proj>()
        val fs = root.listFiles() ?: return out
        for (f in fs) {
            if (f.isDirectory) {
                val p = load(f.name)
                if (p != null) out.add(p)
            }
        }
        out.sortByDescending { it.modified }
        return out
    }

    private fun freePkg(): String {
        val used = list().map { it.pkg }.toSet()
        while (true) {
            val c = "com.audiofactory.app" + uuid8().substring(0, 4)
            if (c !in used) return c
        }
    }

    fun create(name: String): Proj {
        val p = Proj("p" + uuid8())
        p.appName = name
        p.pkg = freePkg()
        p.created = System.currentTimeMillis()
        save(p)
        return p
    }

    fun delete(id: String) {
        dir(id).deleteRecursively()
        Keys.delete("audiofactory_$id")
    }

    fun duplicate(id: String): Proj? {
        val src = load(id) ?: return null
        val nid = "p" + uuid8()
        dir(id).copyRecursively(dir(nid), true)
        val n = load(nid) ?: return null
        val copy = Proj.fromJson(nid, n.toJson())
        copy.appName = src.appName + " (نسخة)"
        copy.pkg = freePkg()
        copy.versionCode = 0
        copy.builds = 0
        copy.lastBuild = ""
        save(copy)
        return copy
    }

    fun size(p: Proj): Long {
        var s = 0L
        dir(p.id).walkTopDown().forEach { if (it.isFile) s += it.length() }
        return s
    }

    fun addAudio(p: Proj, uri: Uri, name: String, cat: String): Trk? {
        val ext = name.substringAfterLast('.', "mp3").lowercase()
        val id = "t" + uuid8()
        val rel = "media/$id.$ext"
        val dest = File(dir(p.id), rel)
        dest.parentFile?.mkdirs()
        val inp = ctx.contentResolver.openInputStream(uri) ?: return null
        inp.use { i -> dest.outputStream().use { o -> i.copyTo(o, 64 * 1024) } }
        val t = Trk(id, name.substringBeforeLast('.'), "", cat, rel, "", 0, dest.length(), name)
        meta(dest, t)
        return t
    }

    fun replaceAudio(p: Proj, t: Trk, uri: Uri, name: String): Boolean {
        val ext = name.substringAfterLast('.', "mp3").lowercase()
        val rel = "media/${t.id}.$ext"
        val dest = File(dir(p.id), rel)
        val tmp = File(dir(p.id), "media/${t.id}.new")
        tmp.parentFile?.mkdirs()
        val inp = ctx.contentResolver.openInputStream(uri) ?: return false
        inp.use { i -> tmp.outputStream().use { o -> i.copyTo(o, 64 * 1024) } }
        File(dir(p.id), t.file).delete()
        dest.delete()
        tmp.renameTo(dest)
        t.file = rel
        t.size = dest.length()
        t.orig = name
        meta(dest, t)
        return true
    }

    private fun meta(f: File, t: Trk) {
        val m = MediaMetadataRetriever()
        try {
            m.setDataSource(f.absolutePath)
            m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { t.durMs = it }
            m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }?.let { t.artist = it }
        } catch (e: Exception) {
            // metadata is optional
        } finally {
            try {
                m.release()
            } catch (e: Exception) {
                // ignore
            }
        }
    }

    fun children(tree: Uri, docId: String): List<Doc> {
        val out = ArrayList<Doc>()
        val cu = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        ctx.contentResolver.query(cu, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val name = c.getString(1) ?: ""
                val mime = c.getString(2) ?: ""
                out.add(Doc(id, DocumentsContract.buildDocumentUriUsingTree(tree, id), name, mime == DocumentsContract.Document.MIME_TYPE_DIR))
            }
        }
        return out
    }

    fun collect(tree: Uri, docId: String, out: MutableList<Doc>) {
        for (d in children(tree, docId)) {
            if (d.isDir) collect(tree, d.id, out) else out.add(d)
        }
    }

    fun importImage(uri: Uri, dest: File, maxPx: Int, square: Boolean, png: Boolean): Boolean {
        try {
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            var s = 1
            while (o.outWidth / (s * 2) >= maxPx && o.outHeight / (s * 2) >= maxPx) s *= 2
            o.inJustDecodeBounds = false
            o.inSampleSize = s
            var b: Bitmap = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
                ?: return false
            if (square) {
                val m = Math.min(b.width, b.height)
                b = Bitmap.createBitmap(b, (b.width - m) / 2, (b.height - m) / 2, m, m)
                b = Bitmap.createScaledBitmap(b, maxPx, maxPx, true)
            } else if (Math.max(b.width, b.height) > maxPx) {
                val k = maxPx.toFloat() / Math.max(b.width, b.height)
                b = Bitmap.createScaledBitmap(b, Math.max(1, (b.width * k).toInt()), Math.max(1, (b.height * k).toInt()), true)
            }
            dest.parentFile?.mkdirs()
            dest.outputStream().use {
                b.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 90, it)
            }
            return true
        } catch (e: Exception) {
            return false
        }
    }

    companion object {
        private val exts = setOf("mp3", "wav", "flac", "aac", "m4a", "ogg", "opus")
        fun isAudio(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in exts
    }
}
