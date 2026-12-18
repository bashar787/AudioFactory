package com.audiofactory.poc

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Bundle
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.view.View
import android.widget.Button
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
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.security.auth.x500.X500Principal

class MainActivity : Activity() {
    private val action = "com.audiofactory.poc.INSTALL_RESULT"
    private val genPkg = "com.audiofactory.gen1"
    private lateinit var logView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = View.LAYOUT_DIRECTION_LTR
        root.setPadding(48, 160, 48, 48)
        val btn = Button(this)
        btn.text = "Build + sign + install generated APK"
        logView = TextView(this)
        logView.textSize = 15f
        logView.setTextIsSelectable(true)
        val sv = ScrollView(this)
        sv.addView(logView)
        root.addView(btn)
        root.addView(sv)
        setContentView(root)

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

        btn.setOnClickListener {
            btn.isEnabled = false
            Thread {
                buildAll()
                runOnUiThread { btn.isEnabled = true }
            }.start()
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

    private fun buildAll() {
        try {
            val prefs = getSharedPreferences("poc", MODE_PRIVATE)
            val vc = prefs.getInt("vc", 0) + 1
            log("1) Manifest for $genPkg version $vc")
            val mf = manifest(genPkg, "Gen App $vc", vc)

            val unsigned = File(filesDir, "gen-unsigned.apk")
            val signed = File(filesDir, "gen-signed.apk")
            unsigned.delete()
            signed.delete()
            var dexCount = 0
            ZipOutputStream(FileOutputStream(unsigned)).use { zos ->
                zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
                zos.write(mf)
                zos.closeEntry()
                ZipFile(applicationInfo.sourceDir).use { z ->
                    for (e in z.entries().asSequence()) {
                        if (Regex("classes\\d*\\.dex").matches(e.name)) {
                            zos.putNextEntry(ZipEntry(e.name))
                            z.getInputStream(e).use { it.copyTo(zos) }
                            zos.closeEntry()
                            dexCount++
                        }
                    }
                }
                val cfg = "Built on-device by Audio App Factory\nversion $vc\ndevice ${Build.MODEL}\ntime ${java.util.Date()}"
                zos.putNextEntry(ZipEntry("assets/config.txt"))
                zos.write(cfg.toByteArray())
                zos.closeEntry()
            }
            log("2) Unsigned APK: ${unsigned.length() / 1024} KB, dex files: $dexCount")
            if (dexCount == 0) {
                log("FAILED: no dex found")
                return
            }

            log("3) Signing (v2) with an on-device key")
            ApkSigner.Builder(listOf(signerConfig("audiofactory_gen1")))
                .setInputApk(unsigned)
                .setOutputApk(signed)
                .setMinSdkVersion(24)
                .setV1SigningEnabled(false)
                .setV2SigningEnabled(true)
                .setV3SigningEnabled(false)
                .build()
                .sign()
            log("4) Signed APK: ${signed.length() / 1024} KB")

            val res = ApkVerifier.Builder(signed).setMinCheckedPlatformVersion(24).build().verify()
            log("5) Verify: ok=${res.isVerified} v2=${res.isVerifiedUsingV2Scheme}")
            res.errors.forEach { log("ERR: $it") }
            if (!res.isVerified) return

            prefs.edit().putInt("vc", vc).apply()
            log("6) Installing... confirm the system dialogs")
            install(signed)
        } catch (t: Throwable) {
            log("FAILED: $t\n" + t.stackTrace.take(6).joinToString("\n"))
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
