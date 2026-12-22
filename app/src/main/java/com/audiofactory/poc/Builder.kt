package com.audiofactory.poc

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import java.io.File
import java.io.FileNotFoundException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import javax.security.auth.x500.X500Principal

object Keys {
    fun signer(alias: String): ApkSigner.SignerConfig {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        if (!ks.containsAlias(alias)) {
            val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore")
            kpg.initialize(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                    .setKeySize(2048)
                    .setCertificateSubject(X500Principal("CN=$alias"))
                    .build()
            )
            kpg.generateKeyPair()
        }
        val key = ks.getKey(alias, null) as PrivateKey
        val chain = ks.getCertificateChain(alias).map { it as X509Certificate }
        return ApkSigner.SignerConfig.Builder("CERT", key, chain).build()
    }

    fun delete(alias: String) {
        try {
            val ks = KeyStore.getInstance("AndroidKeyStore")
            ks.load(null)
            if (ks.containsAlias(alias)) ks.deleteEntry(alias)
        } catch (e: Exception) {
            // ignore
        }
    }
}

object Tpl {
    fun file(ctx: Context): File {
        val f = File(ctx.cacheDir, "template.apk")
        val upd = try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime
        } catch (e: Exception) {
            0L
        }
        if (!f.exists() || f.length() == 0L || f.lastModified() < upd) {
            ctx.assets.open("template.apk").use { i -> f.outputStream().use { o -> i.copyTo(o) } }
        }
        return f
    }
}

object ApkBuilder {
    class Result(val file: File?, val error: String?)

    fun build(ctx: Context, repo: Repo, p: Proj, log: (String) -> Unit): Result {
        val pdir = repo.dir(p.id)
        val unsigned = File(ctx.filesDir, "unsigned.tmp")
        val signedTmp = File(ctx.filesDir, "signed.tmp")
        try {
            if (p.appName.isBlank()) return Result(null, "اسم التطبيق فارغ")
            if (!p.pkgOk()) return Result(null, "معرّف الحزمة غير صالح. مثال: com.mycompany.quran")
            if (p.pkg.startsWith("com.audiofactory.poc") || p.pkg == "com.audiofactory.template") {
                return Result(null, "معرّف الحزمة محجوز، غيّره")
            }
            for (o in repo.list()) {
                if (o.id != p.id && o.pkg == p.pkg) return Result(null, "معرّف الحزمة مستخدم في مشروع آخر: ${o.appName}")
            }
            if (p.tracks.isEmpty()) return Result(null, "لا توجد ملفات صوتية")
            var total = 0L
            var missing = 0
            for (t in p.tracks) {
                val f = File(pdir, t.file)
                if (f.exists()) total += f.length() else missing++
            }
            if (missing > 0) return Result(null, "ملفات صوتية مفقودة: $missing")
            val tpl = Tpl.file(ctx)
            val need = total * 2 + tpl.length() * 2 + 30L * 1024 * 1024
            if (ctx.filesDir.usableSpace < need) return Result(null, "المساحة غير كافية. يلزم نحو ${need / 1048576} MB")

            val vc = p.versionCode + 1
            log("1) تجهيز البيان للحزمة ${p.pkg} · النسخة $vc")
            val mfBytes = ZipFile(tpl).use { z ->
                val e = z.getEntry("AndroidManifest.xml") ?: return@use null
                z.getInputStream(e).use { it.readBytes() }
            } ?: return Result(null, "القالب بلا manifest")
            val pr = ManifestPatcher.patch(mfBytes, p.pkg, p.appName, vc, "1.$vc")
            log("   ${pr.oldPackage} → ${p.pkg} (نصوص معدّلة: ${pr.changed})")

            log("2) تجميع الملفات")
            val iconFile = File(pdir, p.icon)
            var iconDone = false
            AlignedZip(unsigned).use { z ->
                z.addDeflated("AndroidManifest.xml") { it.write(pr.bytes) }
                ZipFile(tpl).use { src ->
                    for (e in src.entries().asSequence()) {
                        val n = e.name
                        if (e.isDirectory || n == "AndroidManifest.xml" || n.startsWith("META-INF/")) continue
                        if (p.icon.isNotEmpty() && iconFile.exists() &&
                            Regex("res/drawable-nodpi[^/]*/ic_launcher\\.png").matches(n)
                        ) {
                            z.addDeflated(n) { o -> iconFile.inputStream().use { it.copyTo(o) } }
                            iconDone = true
                            continue
                        }
                        if (e.method == ZipEntry.STORED) {
                            z.addStored(n, e.size, e.crc) { o -> src.getInputStream(e).use { it.copyTo(o) } }
                        } else {
                            z.addDeflated(n) { o -> src.getInputStream(e).use { it.copyTo(o) } }
                        }
                    }
                }
                if (p.icon.isNotEmpty() && !iconDone) log("   تنبيه: لم أجد أيقونة القالب، ستبقى الأيقونة الافتراضية")
                z.addDeflated("assets/appconfig.json") { it.write(p.appConfig().toByteArray(Charsets.UTF_8)) }

                val imgs = LinkedHashSet<String>()
                if (p.logo.isNotEmpty()) imgs.add(p.logo)
                if (p.background.isNotEmpty()) imgs.add(p.background)
                for (c in p.cats) if (c.cover.isNotEmpty()) imgs.add(c.cover)
                for (t in p.tracks) if (t.cover.isNotEmpty()) imgs.add(t.cover)
                for (rel in imgs) {
                    val f = File(pdir, rel)
                    if (f.exists()) z.addDeflated("assets/img/" + f.name) { o -> f.inputStream().use { it.copyTo(o) } }
                }

                var done = 0
                for (t in p.tracks) {
                    val f = File(pdir, t.file)
                    val crc = CRC32()
                    f.inputStream().use { i ->
                        val buf = ByteArray(65536)
                        while (true) {
                            val n = i.read(buf)
                            if (n < 0) break
                            crc.update(buf, 0, n)
                        }
                    }
                    z.addStored("assets/audio/" + f.name, f.length(), crc.value) { o ->
                        f.inputStream().use { it.copyTo(o, 65536) }
                    }
                    done++
                    if (done % 10 == 0 || done == p.tracks.size) log("   الصوتيات: $done/${p.tracks.size}")
                }
            }
            log("   حجم غير موقّع: ${fmtSize(unsigned.length())}")

            log("3) التوقيع (v2) بمفتاح هذا المشروع")
            signedTmp.delete()
            ApkSigner.Builder(listOf(Keys.signer("audiofactory_" + p.id)))
                .setInputApk(unsigned)
                .setOutputApk(signedTmp)
                .setMinSdkVersion(24)
                .setV1SigningEnabled(false)
                .setV2SigningEnabled(true)
                .setV3SigningEnabled(false)
                .build()
                .sign()
            unsigned.delete()

            log("4) التحقق")
            val res = ApkVerifier.Builder(signedTmp).setMinCheckedPlatformVersion(24).build().verify()
            if (!res.isVerified) {
                return Result(null, "فشل التحقق من التوقيع: " + res.errors.joinToString("; "))
            }
            val info = ctx.packageManager.getPackageArchiveInfo(signedTmp.absolutePath, 0)
            if (info == null || info.packageName != p.pkg) {
                return Result(null, "النظام لم يستطع قراءة الحزمة الناتجة. أرسل لي هذا السجل")
            }
            log("   التوقيع سليم، والنظام قرأ الحزمة: ${info.packageName}")

            val prefix = p.pkg.replace('.', '_') + "-v"
            val fin = File(repo.outDir, "$prefix$vc.apk")
            fin.delete()
            if (!signedTmp.renameTo(fin)) {
                signedTmp.copyTo(fin, true)
                signedTmp.delete()
            }
            repo.outDir.listFiles()
                ?.filter { it.name.startsWith(prefix) && it.name != fin.name }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(1)
                ?.forEach { it.delete() }
            p.versionCode = vc
            p.builds++
            p.lastBuild = fin.name
            repo.save(p)
            log("5) تم: ${fin.name} (${fmtSize(fin.length())})")
            return Result(fin, null)
        } catch (t: Throwable) {
            return Result(null, t.toString() + "\n" + t.stackTrace.take(6).joinToString("\n"))
        } finally {
            unsigned.delete()
            signedTmp.delete()
        }
    }
}

class ShareProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    private fun fileOf(uri: Uri): File? {
        val n = uri.lastPathSegment ?: return null
        val f = File(File(context!!.filesDir, "out"), n)
        return if (f.exists() && f.parentFile?.name == "out") f else null
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val f = fileOf(uri) ?: throw FileNotFoundException()
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val f = fileOf(uri) ?: return null
        val cols: Array<String> = projection?.map { it }?.toTypedArray()
            ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val c = MatrixCursor(cols)
        val row = ArrayList<Any?>()
        for (col in cols) {
            row.add(
                when (col) {
                    OpenableColumns.DISPLAY_NAME -> f.name
                    OpenableColumns.SIZE -> f.length()
                    else -> null
                }
            )
        }
        c.addRow(row)
        return c
    }

    override fun getType(uri: Uri): String = "application/vnd.android.package-archive"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
