package com.katiearose.sobriety.shared

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Tests of the password protection for exports and automatic backups ([BackupCrypto]).
 * They run on the JVM (host test), which has the same javax.crypto functions as Android.
 * The minimum iteration count is used to keep the tests fast.
 */
class BackupCryptoTest {

    private val iterations = BackupCrypto.MIN_ITERATIONS
    private val plain = """[{"name":"Test","priority":1}]""".toByteArray()
    private val password = "correct horse battery staple".toCharArray()

    @Test
    fun roundTripWithPassword() {
        val file = BackupCrypto.encrypt(plain, password.copyOf(), iterations)
        assertTrue(BackupCrypto.isEncrypted(file))
        assertContentEquals(plain, BackupCrypto.decrypt(file, password.copyOf()))
    }

    /** A backup with healthy habits is a JSON object, too, and must not ask for a password. */
    @Test
    fun plainBackupWithHabitsIsNotTakenForEncrypted() {
        val bundle = BackupBundle.join(String(plain), HabitJson.encodeToString(HabitData()))
        assertFalse(BackupCrypto.isEncrypted(bundle))
        val file = BackupCrypto.encrypt(bundle.toByteArray(), password.copyOf(), iterations)
        assertTrue(BackupCrypto.isEncrypted(file))
        assertContentEquals(bundle.toByteArray(), BackupCrypto.decrypt(file, password.copyOf()))
    }

    @Test
    fun roundTripWithStoredKeyUsesNewIvEachTime() {
        val key = BackupCrypto.deriveNewKey(password.copyOf(), iterations)
        val first = BackupCrypto.encrypt(plain, key)
        val second = BackupCrypto.encrypt(plain, key)
        assertNotEquals(field(first, "iv"), field(second, "iv"))
        assertContentEquals(plain, BackupCrypto.decrypt(first, password.copyOf()))
        assertContentEquals(plain, BackupCrypto.decrypt(second, password.copyOf()))
    }

    @Test
    fun saltDiffersBetweenFiles() {
        val a = BackupCrypto.encrypt(plain, password.copyOf(), iterations)
        val b = BackupCrypto.encrypt(plain, password.copyOf(), iterations)
        assertNotEquals(field(a, "salt"), field(b, "salt"))
    }

    @Test
    fun wrongPasswordIsRejected() {
        val file = BackupCrypto.encrypt(plain, password.copyOf(), iterations)
        assertFailsWith<BackupCrypto.WrongPasswordException> {
            BackupCrypto.decrypt(file, "wrong password".toCharArray())
        }
    }

    @Test
    fun changedDataIsRejected() {
        val file = BackupCrypto.encrypt(plain, password.copyOf(), iterations)
        val data = field(file, "data")
        val flipped = (if (data[0] == 'A') 'B' else 'A') + data.substring(1)
        assertFailsWith<BackupCrypto.WrongPasswordException> {
            BackupCrypto.decrypt(withField(file, "data", JsonPrimitive(flipped)), password.copyOf())
        }
    }

    @Test
    fun changedIterationsAreRejected() {
        // The header is authenticated: a changed iteration count must not decrypt.
        val file = BackupCrypto.encrypt(plain, password.copyOf(), iterations)
        assertFailsWith<BackupCrypto.WrongPasswordException> {
            BackupCrypto.decrypt(withField(file, "iterations", JsonPrimitive(iterations + 1)), password.copyOf())
        }
    }

    @Test
    fun tooFewOrTooManyIterationsAreRejected() {
        val file = BackupCrypto.encrypt(plain, password.copyOf(), iterations)
        assertFailsWith<BackupCrypto.UnsupportedFormatException> {
            BackupCrypto.decrypt(withField(file, "iterations", JsonPrimitive(1000)), password.copyOf())
        }
        assertFailsWith<BackupCrypto.UnsupportedFormatException> {
            BackupCrypto.decrypt(withField(file, "iterations", JsonPrimitive(BackupCrypto.MAX_ITERATIONS + 1)), password.copyOf())
        }
    }

    @Test
    fun unknownVersionIsRejected() {
        val file = BackupCrypto.encrypt(plain, password.copyOf(), iterations)
        assertFailsWith<BackupCrypto.UnsupportedFormatException> {
            BackupCrypto.decrypt(withField(file, "sobrietyNeoEncrypted", JsonPrimitive(2)), password.copyOf())
        }
    }

    @Test
    fun plainExportsAreNotTakenForEncrypted() {
        assertFalse(BackupCrypto.isEncrypted("""[{"name":"Test"}]"""))
        assertFalse(BackupCrypto.isEncrypted("[]"))
        assertFalse(BackupCrypto.isEncrypted("{\"something\":1}"))
        assertFalse(BackupCrypto.isEncrypted(""))
    }

    @Test
    fun newFilesUseTheDefaultIterations() {
        val key = BackupCrypto.deriveNewKey("x".toCharArray())
        kotlin.test.assertEquals(600_000, key.iterations)
        kotlin.test.assertEquals(32, key.key.size)
    }

    private fun field(file: String, name: String): String =
        (Json.parseToJsonElement(file).jsonObject[name] as JsonPrimitive).content

    private fun withField(file: String, name: String, value: JsonPrimitive): String {
        val obj = Json.parseToJsonElement(file).jsonObject
        return JsonObject(obj + (name to value)).toString()
    }
}
