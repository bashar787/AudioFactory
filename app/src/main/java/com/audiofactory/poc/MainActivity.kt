package com.audiofactory.poc

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import java.io.File
import java.io.FileOutputStream
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.security.auth.x500.X500Principal

class MainActivity : Activity() {
    private val action = "com.audiofactory.poc.INSTALL_RESULT"
    private val pickCode = 11
    private lateinit var logView: TextView
    private lateinit var pkgEdit: EditText
    private lateinit var labelEdit: EditText
    private lateinit var pickBtn: Button
    private var audioUri: Uri? = null
    private var audioName = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = View.LAYOUT_DIRECTION_LTR
        root.setPadding(48, 160, 48, 48)

        val t1 = TextView(this)
        t1.text = "Package: com.audiofactory.<name>"
        pkgEdit = EditText(this)
        pkgEdit.setText("gen1")
        val t2 = TextView(this)
        t2.text = "App label"
        labelEdit = EditText(this)
        labelEdit.setText("Gen App")
        pickBtn = Button(this)
        pickBtn.text = "1) Pick an MP3 file"
        val buildBtn = Button(this)
        buildBtn.text = "2) Build + sign + install"
        logView = TextView(this)
        logView.textSize = 15f
        logView.setTextIsSelectable(true)

        root.addView(t1)
        root.addView(pkgEdit)
        root.addView(t2)
        root.addView(labelEdit)
        root.addView(pickBtn)
        root.addView(buildBtn)
        root.addView(logView)
        val sv = ScrollView(this)
        sv.addView(root)
        setContentView(sv)

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        @Suppress("DEPRECATION")
                        val conf = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                        if (conf != null) startActivity(conf)
                    }
                    PackageInstaller.STATUS_SUCCESS ->
                        log("INSTALLED OK. Open the new app from the app drawer.")
                    else ->
                        log("Install result: " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
                }
            }
        }
        val filter = IntentFilter(action)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }

        pickBtn.setOnClickListener {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "audio/*"
            startActivityForResult(i, pickCode)
        }

        buildBtn.setOnClickListener {
            val suffix = pkgEdit.text.toString().trim()
            val label = labelEdit.text.toString().trim()
            val uri = audioUri
            if (!Regex("[a-z][a-z0-9]{1,15}").matches(suffix)) {
                log("Package name must be 2-16 chars: a-z and 0-9, starting with a letter.")
                return@setOnClickListener
            }
            if (label.isEmpty()) {
                log("Enter an app label.")
                return@setOnClickListener
            }
            if (uri == null) {
                log("Pick an audio file first.")
                return@setOnClickListener
            }
            if (!packageManager.canRequestPackageInstalls()) {
                log("Allow 'Install unknown apps' for this app in the screen that opens, then come back and press the button again.")
                startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
                )
                return@setOnClickListener
            }
            buildBtn.isEnabled = false
            Thread {
                buildAll(suffix, label, uri)
                runOnUiThread { buildBtn.isEnabled = true }
            }.start()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == pickCode && resultCode == RESULT_OK) {
            val u = data?.data ?: return
            audioUri = u
            var name = "audio"
            var size = -1L
            contentResolver.query(u, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0) name = c.getString(ni)
                    if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                }
            }
            audioName = name
            pickBtn.text = "Audio: $name (${size / 1024} KB)"
        }
    }

    private fun log(s: String) {
        runOnUiThread { logView.append(s + "\n\n") }
    }

    private fun manifest(pkg: String, label: String, vc: Int): ByteArray {
        val a = true
        val root = Axml.El(
            "manifest",
            listOf(
                Axml.Attr("versionCode", a, Axml.INT, vc),
                Axml.Attr("versionName", a, Axml.STR, "1.$vc"),
                Axml.Attr("package", false, Axml.STR, pkg)
            ),
            listOf(
                Axml.El(
                    "uses-sdk",
                    listOf(
                        Axml.Attr("minSdkVersion", a, Axml.INT, 24),
                        Axml.Attr("targetSdkVersion", a, Axml.INT, 34)
                    )
                ),
                Axml.El(
                    "application",
                    listOf(Axml.Attr("label", a, Axml.STR, label)),
                    listOf(
                        Axml.El(
                            "activity",
                            listOf(
                                Axml.Attr("name", a, Axml.STR, "com.audiofactory.template.PlayerActivity"),
                                Axml.Attr("exported", a, Axml.BOOL, true)
                            ),
                            listOf(
                                Axml.El(
                                    "intent-filter",
                                    emptyList(),
                                    listOf(
                                        Axml.El("action", listOf(Axml.Attr("name", a, Axml.STR, "android.intent.action.MAIN"))),
                                        Axml.El("category", listOf(Axml.Attr("name", a, Axml.STR, "android.intent.category.LAUNCHER")))
                                    )
                                )
                            )
                        )
                    )
                )
            )
        )
        return Axml.build(root)
    }

    private fun signerConfig(alias: String): ApkSigner.SignerConfig {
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

    private fun buildAll(suffix: String, label: String, uri: Uri) {
        val tmp = File(filesDir, "audio-tmp.bin")
        val tf = File(filesDir, "template.apk")
        val unsigned = File(filesDir, "gen-unsigned.apk")
        val signed = File(filesDir, "gen-signed.apk")
        try {
            val pkg = "com.audiofactory.$suffix"
            val prefs = getSharedPreferences("poc", MODE_PRIVATE)
            val vc = prefs.getInt("vc_$pkg", 0) + 1
            tmp.delete()
            tf.delete()
            unsigned.delete()
            signed.delete()

            log("1) Copying audio and computing checksum")
            val crc = CRC32()
            val ins = contentResolver.openInputStream(uri)
            if (ins == null) {
                log("FAILED: cannot open the audio file")
                return
            }
            ins.use { input ->
                FileOutputStream(tmp).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        crc.update(buf, 0, n)
                    }
                }
            }
            val audioSize = tmp.length()
            val need = audioSize * 3 + 8L * 1024 * 1024
            if (filesDir.usableSpace < need) {
                log("FAILED: not enough free space. Need about ${need / 1048576} MB.")
                return
            }
            log("   Audio: $audioName, ${audioSize / 1024} KB")

            log("2) Manifest for $pkg version $vc, code from the separate template")
            val mf = manifest(pkg, label, vc)
            assets.open("template.apk").use { i ->
                tf.outputStream().use { o -> i.copyTo(o) }
            }
            var dexCount = 0
            var dexBytes = 0L
            ZipOutputStream(FileOutputStream(unsigned)).use { zos ->
                zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
                zos.write(mf)
                zos.closeEntry()
                ZipFile(tf).use { z ->
                    for (e in z.entries().asSequence()) {
                        if (Regex("classes\\d*\\.dex").matches(e.name)) {
                            zos.putNextEntry(ZipEntry(e.name))
                            z.getInputStream(e).use { it.copyTo(zos) }
                            zos.closeEntry()
                            dexCount++
                            dexBytes += e.size
                        }
                    }
                }
                val cfg = "Built on-device by Audio App Factory\nversion $vc\ndevice ${Build.MODEL}\naudio $audioName (${audioSize / 1024} KB)\ntime ${java.util.Date()}"
                zos.putNextEntry(ZipEntry("assets/config.txt"))
                zos.write(cfg.toByteArray())
                zos.closeEntry()

                val ae = ZipEntry("assets/audio/track.mp3")
                ae.method = ZipEntry.STORED
                ae.size = audioSize
                ae.compressedSize = audioSize
                ae.crc = crc.value
                zos.putNextEntry(ae)
                tmp.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
            tmp.delete()
            tf.delete()
            log("3) Unsigned APK: ${unsigned.length() / 1024} KB. Template code: ${dexBytes / 1024} KB in $dexCount dex file(s)")
            if (dexCount == 0) {
                log("FAILED: no dex found in the template")
                return
            }

            log("4) Signing (v2) with this app's own key")
            ApkSigner.Builder(listOf(signerConfig("audiofactory_$suffix")))
                .setInputApk(unsigned)
                .setOutputApk(signed)
                .setMinSdkVersion(24)
                .setV1SigningEnabled(false)
                .setV2SigningEnabled(true)
                .setV3SigningEnabled(false)
                .build()
                .sign()
            unsigned.delete()

            val res = ApkVerifier.Builder(signed).setMinCheckedPlatformVersion(24).build().verify()
            log("5) Signed APK: ${signed.length() / 1024} KB. Verify: ok=${res.isVerified} v2=${res.isVerifiedUsingV2Scheme}")
            res.errors.forEach { log("ERR: $it") }
            if (!res.isVerified) return

            prefs.edit().putInt("vc_$pkg", vc).apply()
            log("6) Installing... confirm the system dialogs")
            install(signed)
        } catch (t: Throwable) {
            log("FAILED: $t\n" + t.stackTrace.take(6).joinToString("\n"))
        } finally {
            tmp.delete()
            tf.delete()
        }
    }

    private fun install(file: File) {
        val pi = packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("gen.apk", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                s.fsync(out)
            }
            val intent = Intent(action).setPackage(packageName)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pend = PendingIntent.getBroadcast(this, id, intent, flags)
            s.commit(pend.intentSender)
        }
    }
}
