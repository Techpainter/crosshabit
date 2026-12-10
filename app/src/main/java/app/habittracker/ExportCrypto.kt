package app.habittracker

import org.json.JSONObject
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * 5.8: versleutelde export (bindende specificatie 3a uit de auditinstructie van 10 december 2026). Gelijk aan src/core/crypto.ts.
 * PBKDF2WithHmacSHA256 (16 bytes zout) -> AES/GCM/NoPadding (256-bit sleutel, 12 bytes IV, 128-bit tag). De koptekst gaat mee als AAD.
 * Het wachtwoord wordt eerst NFC-genormaliseerd en nergens bewaard of gelogd. Aanroepen buiten de UI-thread (rekent ±0,5 s).
 */
object ExportCrypto {
    const val APP = "habit-tracker"
    const val FORMAT = 1
    const val KDF = "PBKDF2-SHA256"
    const val DEFAULT_ITERATIONS = 600_000
    const val MIN_ITERATIONS = 100_000
    const val MAX_ITERATIONS = 2_000_000
    const val MIN_PASSWORD = 8
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private val B64_RE = Regex("^[A-Za-z0-9+/]+={0,2}$")

    /** [code] is een vertaalsleutel: "crypt_wrong_or_damaged" (verkeerd wachtwoord of beschadigd, bewust één melding) of "crypt_bad_file". */
    class Error(val code: String) : Exception(code)

    fun aad(iterations: Int, saltB64: String) = "formaat=$FORMAT;kdf=$KDF;iteraties=$iterations;zout=$saltB64"

    /** Minimaal 8 tekens na NFC (tekens = Unicode-codepunten). */
    fun passwordOk(pw: String): Boolean { val n = nfc(pw); return n.codePointCount(0, n.length) >= MIN_PASSWORD }

    fun isEnvelope(text: String): Boolean = runCatching { JSONObject(text.trim()).opt("versleuteld") == true }.getOrDefault(false)

    private fun nfc(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC)
    private fun b64(b: ByteArray) = java.util.Base64.getEncoder().encodeToString(b)
    private fun unb64(v: Any?): ByteArray? {
        val s = v as? String ?: return null
        if (s.isEmpty() || s.length % 4 != 0 || !B64_RE.matches(s)) return null
        return runCatching { java.util.Base64.getDecoder().decode(s) }.getOrNull()
    }
    private fun key(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val chars = nfc(password).toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, 256)
        try { return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES") }
        finally { spec.clearPassword(); chars.fill('\u0000') }
    }

    /** Versleutel [plain] (de versie-2-export) tot een envelop (JSON-tekst). [salt] en [iv] alleen voor tests. */
    fun encrypt(plain: String, password: String, iterations: Int = DEFAULT_ITERATIONS, salt: ByteArray? = null, iv: ByteArray? = null): String {
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) throw Error("crypt_bad_file")
        val rnd = SecureRandom()
        val s = salt ?: ByteArray(SALT_BYTES).also { rnd.nextBytes(it) }
        val v = iv ?: ByteArray(IV_BYTES).also { rnd.nextBytes(it) }
        val zout = b64(s)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(password, s, iterations), GCMParameterSpec(128, v))
        c.updateAAD(aad(iterations, zout).toByteArray(Charsets.UTF_8))
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return JSONObject().put("app", APP).put("formaat", FORMAT).put("versleuteld", true).put("kdf", KDF).put("iteraties", iterations)
            .put("zout", zout).put("iv", b64(v)).put("data", b64(ct)).toString(2)
    }

    class Checked(val iterations: Int, val zout: String, val salt: ByteArray, val iv: ByteArray, val data: ByteArray)

    /** Controle vóór de dure sleutelafleiding (iteraties binnen 100k–2M, velden en base64 geldig); anders crypt_bad_file. */
    fun check(text: String): Checked {
        val o = runCatching { JSONObject(text.trim()) }.getOrNull() ?: throw Error("crypt_bad_file")
        if (o.opt("versleuteld") != true || o.opt("app") != APP || o.opt("formaat") != FORMAT || o.opt("kdf") != KDF) throw Error("crypt_bad_file")
        val it = when (val x = o.opt("iteraties")) { is Int -> x; is Long -> if (x in Int.MIN_VALUE..Int.MAX_VALUE) x.toInt() else -1; else -> -1 }
        if (it !in MIN_ITERATIONS..MAX_ITERATIONS) throw Error("crypt_bad_file")
        val salt = unb64(o.opt("zout")); val iv = unb64(o.opt("iv")); val data = unb64(o.opt("data"))
        if (salt == null || salt.size != SALT_BYTES || iv == null || iv.size != IV_BYTES || data == null || data.size < 16) throw Error("crypt_bad_file")
        return Checked(it, o.getString("zout"), salt, iv, data)
    }

    /** Ontsleutel tot de oorspronkelijke exporttekst. Verkeerd wachtwoord of gewijzigde inhoud: crypt_wrong_or_damaged. */
    fun decrypt(text: String, password: String): String {
        val e = check(text)
        val k = key(password, e.salt, e.iterations)
        try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, e.iv))
            c.updateAAD(aad(e.iterations, e.zout).toByteArray(Charsets.UTF_8))
            val pt = c.doFinal(e.data)
            return Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(pt)).toString()
        } catch (x: AEADBadTagException) { throw Error("crypt_wrong_or_damaged") }
        catch (x: java.nio.charset.CharacterCodingException) { throw Error("crypt_wrong_or_damaged") }
        catch (x: java.security.GeneralSecurityException) { throw Error("crypt_wrong_or_damaged") }
    }
}
