package app.habittracker

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** 5.8: de verplichte tests uit specificatie 3a, met dezelfde testvector als de web-app (audit/vectoren, crypto.test.ts). */
class ExportCryptoTest {
    private fun res(n: String) = javaClass.getResource("/vectoren/$n")!!.readText(Charsets.UTF_8)
    private val env = res("export-versleuteld.json")
    private val plain = res("export-plain.json")
    private val vec = JSONObject(res("vector.json"))
    private val pw = vec.getString("wachtwoord")
    private val fast = ExportCrypto.MIN_ITERATIONS

    private fun code(f: () -> Unit): String = try { f(); "geen fout" } catch (e: ExportCrypto.Error) { e.code } catch (e: Exception) { "andere fout: $e" }
    private fun edit(text: String, f: (JSONObject) -> Unit): String = JSONObject(text).also(f).toString()
    private fun flip(b64: String, i: (ByteArray) -> Int, mask: Int): String {
        val b = Base64.getDecoder().decode(b64); val k = i(b); b[k] = (b[k].toInt() xor mask).toByte(); return Base64.getEncoder().encodeToString(b)
    }

    @Test fun testvector_vanWeb_ontsleuteltNfcEnNfd_enImporteert() {
        assertTrue(ExportCrypto.isEnvelope(env))
        assertEquals(plain, ExportCrypto.decrypt(env, pw))
        assertEquals(plain, ExportCrypto.decrypt(env, vec.getString("wachtwoord_nfd")))
        val d = Json.parseImport(plain)!!
        assertEquals("Testvector: één glas water ☕", d.habit(vec.getString("habit"))!!.name("nl"))
    }
    @Test fun androidVersleutelt_zoalsWeb_metVastZoutEnIv() {
        // zelfde invoer als de vector (zout 01..10, IV a0..ab, 600k): dezelfde ciphertext als de web-app
        val salt = ByteArray(16) { (it + 1).toByte() }; val iv = ByteArray(12) { (0xa0 + it).toByte() }
        val mine = JSONObject(ExportCrypto.encrypt(plain, pw, ExportCrypto.DEFAULT_ITERATIONS, salt, iv)); val web = JSONObject(env)
        for (k in listOf("app", "formaat", "versleuteld", "kdf", "iteraties", "zout", "iv", "data")) assertEquals(k, web.get(k), mine.get(k))
    }
    @Test fun roundtrip_exportEnImport_gevenDezelfdeData() {
        val db = Db.seeded("nl"); db.addTask("Roundtrip-taak", "2026-12-10", "09:30")
        val text = Json.exportText(db)
        val back = Json.parseImport(ExportCrypto.decrypt(ExportCrypto.encrypt(text, "een goed wachtwoord", fast), "een goed wachtwoord"))!!
        assertEquals(Json.writeV2(Json.parseImport(text)!!).toString(), Json.writeV2(back).toString())
        assertEquals("09:30", back.tasks.first { it.text == "Roundtrip-taak" }.dueTime)
    }
    @Test fun elkeExport_eigenZoutEnIv() {
        val a = JSONObject(ExportCrypto.encrypt("x", "wachtwoord1", fast)); val b = JSONObject(ExportCrypto.encrypt("x", "wachtwoord1", fast))
        assertNotEquals(a.getString("zout"), b.getString("zout")); assertNotEquals(a.getString("iv"), b.getString("iv"))
        assertEquals(fast, a.getInt("iteraties")); assertEquals(true, a.get("versleuteld"))
    }
    @Test fun verkeerdWachtwoord_eenNetteFout() { assertEquals("crypt_wrong_or_damaged", code { ExportCrypto.decrypt(env, "verkeerd wachtwoord") }) }
    @Test fun gewijzigdByte_ofTag_wordtGeweigerd() {
        assertEquals("crypt_wrong_or_damaged", code { ExportCrypto.decrypt(edit(env) { it.put("data", flip(it.getString("data"), { 5 }, 1)) }, pw) })
        assertEquals("crypt_wrong_or_damaged", code { ExportCrypto.decrypt(edit(env) { it.put("data", flip(it.getString("data"), { b -> b.size - 1 }, 0x80)) }, pw) })
    }
    @Test fun gewijzigdeKoptekst_wordtGeweigerd() {
        val e = ExportCrypto.encrypt("geheim", "wachtwoord1", fast)
        assertEquals("crypt_wrong_or_damaged", code { ExportCrypto.decrypt(edit(e) { it.put("iteraties", fast + 1) }, "wachtwoord1") })
        assertEquals("formaat=1;kdf=PBKDF2-SHA256;iteraties=100000;zout=AAAA", ExportCrypto.aad(fast, "AAAA"))
    }
    @Test fun iteratiesBuitenBereik_geweigerdVoorDeSleutelafleiding() {
        for (v in listOf<Any?>(99_999, 2_000_001, 0, -1, 1.5, "600000", JSONObject.NULL, 5_000_000_000L)) {
            val t0 = System.nanoTime()
            assertEquals("$v", "crypt_bad_file", code { ExportCrypto.decrypt(edit(env) { it.put("iteraties", v) }, pw) })
            assertTrue("$v snel", (System.nanoTime() - t0) / 1_000_000 < 50)
        }
        assertEquals("crypt_bad_file", code { ExportCrypto.encrypt("x", "wachtwoord1", 50_000) })
    }
    @Test fun onversleuteldeExport_importeertNogSteeds() {
        assertFalse(ExportCrypto.isEnvelope(plain)); assertNotNull(Json.parseImport(plain)?.habit(vec.getString("habit")))
    }
    @Test fun ongeldigeBase64OfOntbrekendeVelden_netteFout() {
        val cases = listOf(edit(env) { it.put("data", "niet base64!") }, edit(env) { it.remove("zout") }, edit(env) { it.put("iv", "AAAA") },
            edit(env) { it.put("zout", "AQID") }, edit(env) { it.put("kdf", "scrypt") }, edit(env) { it.put("formaat", 2) },
            edit(env) { it.put("app", "iets-anders") }, edit(env) { it.put("data", "") }, "{\"versleuteld\": true}", "geen json", "[]")
        for (c in cases) assertEquals(c.take(40), "crypt_bad_file", code { ExportCrypto.decrypt(c, pw) })
    }
    @Test fun wachtwoord_minimaal8Tekens_naNfc() {
        assertFalse(ExportCrypto.passwordOk("1234567")); assertTrue(ExportCrypto.passwordOk("12345678"))
        assertFalse(ExportCrypto.passwordOk("éééé"))      // 8 codepunten in NFD, 4 in NFC
    }
}
