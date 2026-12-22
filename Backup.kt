package com.audiofactory.poc

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONObject

object Backup {
    class Restored(val proj: Proj, val key: ByteArray?)

    fun export(repo: Repo, p: Proj, keyEnc: ByteArray?, out: OutputStream) {
        val dir = repo.dir(p.id)
        ZipOutputStream(BufferedOutputStream(out, 64 * 1024)).use { z ->
            z.setLevel(Deflater.DEFAULT_COMPRESSION)
            val meta = JSONObject()
            meta.put("id", p.id)
            meta.put("name", p.appName)
            z.putNextEntry(ZipEntry("meta.json"))
            z.write(meta.toString().toByteArray(Charsets.UTF_8))
            z.closeEntry()
            z.putNextEntry(ZipEntry("project.json"))
            z.write(p.toJson().toString().toByteArray(Charsets.UTF_8))
            z.closeEntry()
            if (keyEnc != null) {
                z.putNextEntry(ZipEntry("key.enc"))
                z.write(keyEnc)
                z.closeEntry()
            }
            z.setLevel(Deflater.NO_COMPRESSION)
            for (sub in listOf("media", "img")) {
                File(dir, sub).walkTopDown().forEach { f ->
                    if (f.isFile && !f.name.endsWith(".cmp") && !f.name.endsWith(".new")) {
                        z.putNextEntry(ZipEntry("files/" + f.relativeTo(dir).path.replace('\\', '/')))
                        f.inputStream().use { it.copyTo(z, 65536) }
                        z.closeEntry()
                    }
                }
            }
        }
    }

    fun peek(ctx: Context, uri: Uri): Pair<String, String>? {
        return try {
            ctx.contentResolver.openInputStream(uri)?.use { i ->
                val z = ZipInputStream(BufferedInputStream(i))
                val e = z.nextEntry
                if (e == null || e.name != "meta.json") {
                    null
                } else {
                    val o = JSONObject(String(z.readBytes(), Charsets.UTF_8))
                    val id = o.optString("id")
                    if (Regex("[A-Za-z0-9_]{1,40}").matches(id)) Pair(id, o.optString("name")) else null
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    fun restore(ctx: Context, repo: Repo, uri: Uri, progress: (String) -> Unit): Restored? {
        var id = ""
        var json = ""
        var key: ByteArray? = null
        val tmp = File(ctx.filesDir, "restore.tmp")
        tmp.deleteRecursively()
        tmp.mkdirs()
        val input = ctx.contentResolver.openInputStream(uri) ?: return null
        input.use { i ->
            val z = ZipInputStream(BufferedInputStream(i, 64 * 1024))
            while (true) {
                val e = z.nextEntry ?: break
                if (e.isDirectory) continue
                val name = e.name
                if (name == "meta.json") {
                    id = JSONObject(String(z.readBytes(), Charsets.UTF_8)).optString("id")
                } else if (name == "project.json") {
                    json = String(z.readBytes(), Charsets.UTF_8)
                } else if (name == "key.enc") {
                    key = z.readBytes()
                } else if (name.startsWith("files/")) {
                    val rel = name.removePrefix("files/")
                    val f = File(tmp, rel)
                    if (!f.canonicalPath.startsWith(tmp.canonicalPath + File.separator)) continue
                    f.parentFile?.mkdirs()
                    f.outputStream().use { o -> z.copyTo(o, 65536) }
                    progress(rel)
                }
            }
        }
        if (!Regex("[A-Za-z0-9_]{1,40}").matches(id) || json.isEmpty()) {
            tmp.deleteRecursively()
            return null
        }
        val proj = Proj.fromJson(id, JSONObject(json))
        val dir = repo.dir(id)
        dir.deleteRecursively()
        if (!tmp.renameTo(dir)) {
            tmp.copyRecursively(dir, true)
            tmp.deleteRecursively()
        }
        repo.save(proj)
        return Restored(proj, key)
    }
}
