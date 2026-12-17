package com.katiearose.sobriety.shared

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password protection for exported data and automatic backups.
 *
 * **Format.** An encrypted file is a small JSON object (so it is still a `.json` file that the
 * system file picker offers for import):
 * ```
 * {"sobrietyNeoEncrypted":1,"cipher":"AES-256-GCM","kdf":"PBKDF2-HMAC-SHA256",
 *  "iterations":600000,"salt":"<base64>","iv":"<base64>","data":"<base64>"}
 * ```
 * `data` is the normal export JSON (the same text as an unencrypted export), encrypted.
 *
 * **Why these choices** (future-proof, owner's wish; BSI TR-02102-1 and OWASP recommendations):
 * - AES with a 256-bit key in GCM mode: encrypts and authenticates, so a wrong password or a
 *   changed file is detected instead of giving garbage.
 * - The key comes from the password with PBKDF2-HMAC-SHA256 and 600,000 iterations (OWASP 2023
 *   value for this function), with a random 16-byte salt per file: guessing passwords becomes
 *   slow, and the same password gives a different key in every file.
 * - A random 12-byte IV per encryption (the standard size for GCM). Never reused with one key.
 * - The header (format version, cipher, kdf, iterations, salt) is bound to the ciphertext as
 *   "additional authenticated data": changing for example the iteration count makes decryption
 *   fail instead of silently weakening the file.
 * Everything uses the crypto that is built into Android (API 26+), no extra library.
 *
 * Old, unencrypted export files stay readable: [isEncrypted] tells them apart.
 */
object BackupCrypto {

    /** Iterations for new files. Stored in each file, so it can be raised later. */
    const val DEFAULT_ITERATIONS = 600_000

    /**
     * Files with fewer iterations are rejected (no weakened files), files with very many are
     * rejected too (a manipulated file must not keep the phone busy for minutes).
     */
    internal const val MIN_ITERATIONS = 100_000
    internal const val MAX_ITERATIONS = 10_000_000

    const val FORMAT_VERSION = 1
    private const val CIPHER_NAME = "AES-256-GCM"
    private const val KDF_NAME = "PBKDF2-HMAC-SHA256"
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    private val json = Json { ignoreUnknownKeys = true }
    private val random = SecureRandom()

    /** The JSON object stored in an encrypted file. */
    @Serializable
    internal data class Envelope(
        @SerialName("sobrietyNeoEncrypted") val version: Int,
        val cipher: String,
        val kdf: String,
        val iterations: Int,
        val salt: String,
        val iv: String,
        val data: String
    )

    /** The password was wrong, or the file was changed or damaged after it was written. */
    class WrongPasswordException : Exception("Wrong password or damaged file")

    /** The file looks encrypted but uses a format or settings this version does not accept. */
    class UnsupportedFormatException(message: String) : Exception(message)

    /** A key derived from a password, together with the salt and iterations it was made with. */
    class DerivedKey(val key: ByteArray, val salt: ByteArray, val iterations: Int)

    /**
     * True if [text] is an encrypted file of this app (and not a normal export). Only looks at
     * the marker, so it is cheap; [decrypt] checks everything else.
     */
    fun isEncrypted(text: String): Boolean {
        val start = text.trimStart()
        if (!start.startsWith("{")) return false // normal exports are a JSON list "[...]"
        return try {
            json.decodeFromString(Envelope.serializer(), start)
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Derives a new key from [password] with a fresh random salt (slow on purpose). */
    fun deriveNewKey(password: CharArray, iterations: Int = DEFAULT_ITERATIONS): DerivedKey {
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        return DerivedKey(deriveKey(password, salt, iterations), salt, iterations)
    }

    /** Encrypts [plain] with a password (derives a new key: takes about a second on a phone). */
    fun encrypt(plain: ByteArray, password: CharArray, iterations: Int = DEFAULT_ITERATIONS): String =
        encrypt(plain, deriveNewKey(password, iterations))

    /**
     * Encrypts [plain] with a key derived earlier (automatic backups keep the derived key, so
     * they do not need the password and run fast). Every call uses a new random IV.
     */
    fun encrypt(plain: ByteArray, key: DerivedKey): String {
        require(key.key.size == KEY_BITS / 8) { "Key must be 256 bits" }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val saltText = b64(key.salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key.key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(header(FORMAT_VERSION, CIPHER_NAME, KDF_NAME, key.iterations, saltText))
        val data = cipher.doFinal(plain)
        val envelope = Envelope(FORMAT_VERSION, CIPHER_NAME, KDF_NAME, key.iterations, saltText, b64(iv), b64(data))
        return json.encodeToString(Envelope.serializer(), envelope)
    }

    /**
     * Decrypts an encrypted file.
     *
     * @throws WrongPasswordException if the password is wrong or the file was changed
     * @throws UnsupportedFormatException if the file is not a supported encrypted file
     */
    fun decrypt(text: String, password: CharArray): ByteArray {
        val envelope = try {
            json.decodeFromString(Envelope.serializer(), text.trim())
        } catch (e: Exception) {
            throw UnsupportedFormatException("Not an encrypted file")
        }
        if (envelope.version != FORMAT_VERSION || envelope.cipher != CIPHER_NAME || envelope.kdf != KDF_NAME) {
            throw UnsupportedFormatException("Unsupported format ${envelope.version}/${envelope.cipher}/${envelope.kdf}")
        }
        if (envelope.iterations !in MIN_ITERATIONS..MAX_ITERATIONS) {
            throw UnsupportedFormatException("Iteration count out of range: ${envelope.iterations}")
        }
        val salt: ByteArray
        val iv: ByteArray
        val data: ByteArray
        try {
            salt = unb64(envelope.salt)
            iv = unb64(envelope.iv)
            data = unb64(envelope.data)
        } catch (e: IllegalArgumentException) {
            throw UnsupportedFormatException("Broken base64")
        }
        if (salt.size != SALT_BYTES || iv.size != IV_BYTES || data.size < TAG_BITS / 8) {
            throw UnsupportedFormatException("Wrong field sizes")
        }
        val key = deriveKey(password, salt, envelope.iterations)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(header(envelope.version, envelope.cipher, envelope.kdf, envelope.iterations, envelope.salt))
            return cipher.doFinal(data)
        } catch (e: AEADBadTagException) {
            throw WrongPasswordException()
        } finally {
            key.fill(0)
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** The authenticated header: every value that decides how the file is decrypted. */
    private fun header(version: Int, cipher: String, kdf: String, iterations: Int, salt: String): ByteArray =
        "sobriety-neo-backup|$version|$cipher|$kdf|$iterations|$salt".toByteArray(Charsets.UTF_8)

    private fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    private fun unb64(text: String): ByteArray = Base64.getDecoder().decode(text)
}
