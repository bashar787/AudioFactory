package com.audiofactory.poc

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.text.InputType
import android.util.Base64
import android.widget.EditText
import android.widget.Toast
import com.android.apksig.ApkSigner
import java.io.ByteArrayInputStream
import java.io.File
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.security.auth.x500.X500Principal
import org.json.JSONObject

object Keys {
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

object KeyVault {
    private const val MASTER = "af_master"

    private fun file(ctx: Context, pid: String) = File(ctx.filesDir, "projects/$pid/key/key.bin")
    private fun legacyAlias(pid: String) = "audiofactory_$pid"
    private fun b64(b: ByteArray): String = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String): ByteArray = Base64.decode(s, Base64.NO_WRAP)

    private fun legacyExists(pid: String): Boolean = try {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        ks.containsAlias(legacyAlias(pid))
    } catch (e: Exception) {
        false
    }

    private fun master(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        if (!ks.containsAlias(MASTER)) {
            val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            g.init(
                KeyGenParameterSpec.Builder(MASTER, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            g.generateKey()
        }
        return ks.getKey(MASTER, null) as SecretKey
    }

    private fun sealMaster(data: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, master())
        return c.iv + c.doFinal(data)
    }

    private fun openMaster(b: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, master(), GCMParameterSpec(128, b, 0, 12))
        return c.doFinal(b, 12, b.size - 12)
    }

    private fun pbkdf(pass: String, salt: ByteArray): SecretKeySpec {
        val f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
        val k = f.generateSecret(PBEKeySpec(pass.toCharArray(), salt, 120000, 256))
        return SecretKeySpec(k.encoded, "AES")
    }

    private fun len(n: Int): ByteArray = when {
        n < 128 -> byteArrayOf(n.toByte())
        n < 256 -> byteArrayOf(0x81.toByte(), n.toByte())
        else -> byteArrayOf(0x82.toByte(), (n shr 8).toByte(), n.toByte())
    }

    private fun tlv(tag: Int, v: ByteArray): ByteArray = byteArrayOf(tag.toByte()) + len(v.size) + v

    private fun seq(vararg parts: ByteArray): ByteArray {
        var all = ByteArray(0)
        for (p in parts) all += p
        return tlv(0x30, all)
    }

    private fun fmtTime(d: Date, pattern: String): ByteArray {
        val f = SimpleDateFormat(pattern, Locale.US)
        f.timeZone = TimeZone.getTimeZone("UTC")
        return f.format(d).toByteArray(Charsets.US_ASCII)
    }

    private fun selfSigned(priv: PrivateKey, spki: ByteArray, cn: String): X509Certificate {
        val oid = byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B)
        val sigAlg = seq(tlv(0x06, oid), tlv(0x05, ByteArray(0)))
        val name = seq(tlv(0x31, seq(tlv(0x06, byteArrayOf(0x55, 0x04, 0x03)), tlv(0x0C, cn.toByteArray(Charsets.UTF_8)))))
        val sn = ByteArray(8)
        SecureRandom().nextBytes(sn)
        sn[0] = ((sn[0].toInt() and 0x7f) or 0x01).toByte()
        val nb = tlv(0x17, fmtTime(Date(System.currentTimeMillis() - 86400000L), "yyMMddHHmmss'Z'"))
        val na = tlv(0x18, "21000101000000Z".toByteArray(Charsets.US_ASCII))
        val tbs = seq(
            tlv(0xA0, tlv(0x02, byteArrayOf(2))),
            tlv(0x02, sn),
            sigAlg,
            name,
            seq(nb, na),
            name,
            spki
        )
        val s = Signature.getInstance("SHA256withRSA")
        s.initSign(priv)
        s.update(tbs)
        val sig = s.sign()
        val cert = seq(tbs, sigAlg, tlv(0x03, byteArrayOf(0) + sig))
        return CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(cert)) as X509Certificate
    }

    private fun save(ctx: Context, pid: String, o: JSONObject) {
        val f = file(ctx, pid)
        f.parentFile?.mkdirs()
        f.writeBytes(sealMaster(o.toString().toByteArray(Charsets.UTF_8)))
    }

    private fun create(ctx: Context, pid: String): JSONObject {
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048, SecureRandom())
        val kp = kpg.generateKeyPair()
        val cert = selfSigned(kp.private, kp.public.encoded, "Audio App Factory $pid")
        val o = JSONObject()
        o.put("pid", pid)
        o.put("pk8", b64(kp.private.encoded))
        o.put("cert", b64(cert.encoded))
        save(ctx, pid, o)
        return o
    }

    private fun loadSoft(ctx: Context, pid: String): JSONObject? {
        val f = file(ctx, pid)
        if (!f.exists()) return null
        val o = try {
            JSONObject(String(openMaster(f.readBytes()), Charsets.UTF_8))
        } catch (e: Exception) {
            throw IllegalStateException("مفتاح التوقيع لا يُقرأ على هذا الجهاز. استورد المفتاح من نسخة احتياطية.")
        }
        return if (o.optString("pid") == pid) o else null
    }

    private fun fromJson(o: JSONObject): ApkSigner.SignerConfig {
        val pk = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(unb64(o.getString("pk8"))))
        val cert = CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(unb64(o.getString("cert")))) as X509Certificate
        return ApkSigner.SignerConfig.Builder("CERT", pk, listOf(cert)).build()
    }

    private fun legacySigner(pid: String): ApkSigner.SignerConfig {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        val key = ks.getKey(legacyAlias(pid), null) as PrivateKey
        val chain = ks.getCertificateChain(legacyAlias(pid)).map { it as X509Certificate }
        return ApkSigner.SignerConfig.Builder("CERT", key, chain).build()
    }

    fun signer(ctx: Context, pid: String): ApkSigner.SignerConfig {
        val j = loadSoft(ctx, pid)
        if (j != null) return fromJson(j)
        if (legacyExists(pid)) return legacySigner(pid)
        return fromJson(create(ctx, pid))
    }

    fun ensure(ctx: Context, pid: String) {
        signer(ctx, pid)
    }

    fun status(ctx: Context, pid: String): String {
        val f = file(ctx, pid)
        if (f.exists()) {
            return try {
                if (JSONObject(String(openMaster(f.readBytes()), Charsets.UTF_8)).optString("pid") == pid) "soft" else "none"
            } catch (e: Exception) {
                "broken"
            }
        }
        return if (legacyExists(pid)) "legacy" else "none"
    }

    fun reset(ctx: Context, pid: String) {
        file(ctx, pid).delete()
        Keys.delete(legacyAlias(pid))
    }

    fun exportEncrypted(ctx: Context, pid: String, pass: String): ByteArray? {
        val j = loadSoft(ctx, pid) ?: return null
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, pbkdf(pass, salt))
        val ct = c.doFinal(j.toString().toByteArray(Charsets.UTF_8))
        val o = JSONObject()
        o.put("v", 1)
        o.put("salt", b64(salt))
        o.put("iv", b64(c.iv))
        o.put("ct", b64(ct))
        return o.toString().toByteArray(Charsets.UTF_8)
    }

    fun importEncrypted(ctx: Context, pid: String, blob: ByteArray, pass: String): String? {
        return try {
            val o = JSONObject(String(blob, Charsets.UTF_8))
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, pbkdf(pass, unb64(o.getString("salt"))), GCMParameterSpec(128, unb64(o.getString("iv"))))
            val plain = JSONObject(String(c.doFinal(unb64(o.getString("ct"))), Charsets.UTF_8))
            plain.put("pid", pid)
            fromJson(plain)
            save(ctx, pid, plain)
            Keys.delete(legacyAlias(pid))
            null
        } catch (e: AEADBadTagException) {
            "كلمة المرور خاطئة"
        } catch (e: Exception) {
            "ملف المفتاح غير صالح: $e"
        }
    }
}

fun Context.askPass(title: String, twice: Boolean, ok: (String) -> Unit) {
    val box = vcol()
    box.setPadding(dp(20), dp(8), dp(20), dp(8))
    val a = EditText(this)
    a.hint = "كلمة المرور"
    a.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
    box.addView(a)
    val e2: EditText? = if (twice) EditText(this) else null
    if (e2 != null) {
        e2.hint = "أعد كتابة كلمة المرور"
        e2.inputType = a.inputType
        box.addView(e2)
    }
    dlg().setTitle(title).setView(box)
        .setPositiveButton("موافق") { _, _ ->
            val s = a.text.toString()
            if (s.length < 6) {
                Toast.makeText(this, "كلمة المرور أقصر من 6 أحرف", Toast.LENGTH_LONG).show()
            } else if (e2 != null && e2.text.toString() != s) {
                Toast.makeText(this, "كلمتا المرور غير متطابقتين", Toast.LENGTH_LONG).show()
            } else {
                ok(s)
            }
        }
        .setNegativeButton("إلغاء", null)
        .show()
}
