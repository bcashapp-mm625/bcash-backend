package com.example.expenses

import android.content.Context
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONObject

/** Only app pairing credentials. Bank/SMS OTPs are never read here. */
object Pairing {
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey("bcash_pair", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("bcash_pair", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    private fun sp(c: Context) = c.getSharedPreferences("pairing_private", Context.MODE_PRIVATE)
    private fun secret(c: Context): String {
        val p=sp(c)
        val ci=Cipher.getInstance("AES/GCM/NoPadding")
        ci.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,Base64.decode(p.getString("iv", ""),Base64.NO_WRAP)))
        return String(ci.doFinal(Base64.decode(p.getString("secret", ""),Base64.NO_WRAP)),Charsets.UTF_8)
    }
    fun enrolled(c: Context) = sp(c).getString("email", "") == Prefs.email(c) && sp(c).getString("origin", "") == Prefs.baseUrl(c) && sp(c).contains("id")
    fun enroll(c: Context) {
        check(Prefs.baseUrl(c).startsWith("https://")) { "الربط محتاج اتصال HTTPS" }
        val r=Api.raw(c,"/api/v1/pair/enroll","POST",JSONObject().put("label",Prefs.deviceLabel(c)).put("phone",Prefs.phone(c)))
        val ci=Cipher.getInstance("AES/GCM/NoPadding"); ci.init(Cipher.ENCRYPT_MODE,key())
        val enc=ci.doFinal(r.getString("secret").toByteArray(Charsets.UTF_8))
        sp(c).edit().putString("id",r.getString("id")).putString("email",Prefs.email(c)).putString("origin",Prefs.baseUrl(c)).putString("secret",Base64.encodeToString(enc,Base64.NO_WRAP)).putString("iv",Base64.encodeToString(ci.iv,Base64.NO_WRAP)).apply()
    }
    fun revoke(c: Context) { call(c,"revoke"); sp(c).edit().clear().apply() }
    fun call(c: Context,path: String,body: JSONObject=JSONObject()): JSONObject {
        check(Prefs.baseUrl(c).startsWith("https://")) { "الربط محتاج اتصال HTTPS" }
        check(enrolled(c)) { "فعّل الجهاز ده الأول" }
        body.put("device_id",sp(c).getString("id", "")).put("device_secret",secret(c))
        return Api.raw(c,"/api/v1/pair/$path","POST",body)
    }
}
