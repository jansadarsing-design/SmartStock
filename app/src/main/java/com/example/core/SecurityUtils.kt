package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object PasswordHasher {
    private const val ITERATIONS = 10000
    private const val KEY_LENGTH_BITS = 256
    private val random = SecureRandom()

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytes(): ByteArray {
        val len = length
        val out = ByteArray(len / 2)
        var i = 0
        while (i < len) {
            out[i / 2] = ((Character.digit(this[i], 16) shl 4) + Character.digit(this[i + 1], 16)).toByte()
            i += 2
        }
        return out
    }

    fun generateSalt(): String {
        val salt = ByteArray(16)
        random.nextBytes(salt)
        return salt.toHex()
    }

    fun hash(password: String, saltHex: String): String {
        val salt = saltHex.hexToBytes()
        return try {
            val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded.toHex()
        } catch (_: Exception) {
            val md = MessageDigest.getInstance("SHA-256")
            md.update(salt)
            md.digest(password.toByteArray(StandardCharsets.UTF_8)).toHex()
        }
    }

    fun verify(password: String, saltHex: String, expectedHash: String): Boolean {
        val computed = hash(password, saltHex)
        return MessageDigest.isEqual(
            computed.toByteArray(StandardCharsets.UTF_8),
            expectedHash.toByteArray(StandardCharsets.UTF_8)
        )
    }
}

object Sha256 {
    fun hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun hex(text: String): String = hex(text.toByteArray(StandardCharsets.UTF_8))
}

/**
 * Passphrase-derived AES-256-GCM encryption for portable encrypted local backups.
 * Output format: base64(salt[16] || iv[12] || ciphertext_with_tag)
 */
object BackupCrypto {
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val TAG_BITS = 128
    private const val ITERATIONS = 10000
    private val random = SecureRandom()

    fun encrypt(plainText: String, passphrase: String): String {
        val salt = ByteArray(SALT_LEN).also { random.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { random.nextBytes(it) }
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(SALT_LEN + IV_LEN + cipherBytes.size)
        System.arraycopy(salt, 0, combined, 0, SALT_LEN)
        System.arraycopy(iv, 0, combined, SALT_LEN, IV_LEN)
        System.arraycopy(cipherBytes, 0, combined, SALT_LEN + IV_LEN, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decrypt(encodedPayload: String, passphrase: String): String {
        val combined = Base64.decode(encodedPayload.trim(), Base64.NO_WRAP)
        require(combined.size > SALT_LEN + IV_LEN + 16) { "Invalid backup payload length" }
        val salt = combined.copyOfRange(0, SALT_LEN)
        val iv = combined.copyOfRange(SALT_LEN, SALT_LEN + IV_LEN)
        val cipherBytes = combined.copyOfRange(SALT_LEN + IV_LEN, combined.size)
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val plain = cipher.doFinal(cipherBytes)
        return String(plain, StandardCharsets.UTF_8)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, 256)
        val bytes = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } catch (_: Exception) {
            val md = MessageDigest.getInstance("SHA-256")
            md.update(salt)
            md.digest(passphrase.toByteArray(StandardCharsets.UTF_8))
        }
        return SecretKeySpec(bytes, "AES")
    }
}

/**
 * Hardware-backed Android Keystore token storage for access/refresh tokens and active session IDs.
 */
class SecureTokenStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateKey(): SecretKey? = try {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        keyGen.generateKey()
    } catch (_: Exception) {
        null
    }

    private fun encryptValue(value: String): String {
        val key = getOrCreateKey() ?: return value
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val enc = cipher.doFinal(value.toByteArray(StandardCharsets.UTF_8))
            val out = ByteArray(1 + iv.size + enc.size)
            out[0] = iv.size.toByte()
            System.arraycopy(iv, 0, out, 1, iv.size)
            System.arraycopy(enc, 0, out, 1 + iv.size, enc.size)
            ENC_PREFIX + Base64.encodeToString(out, Base64.NO_WRAP)
        } catch (_: Exception) {
            value
        }
    }

    private fun decryptValue(stored: String?): String? {
        if (stored == null) return null
        if (!stored.startsWith(ENC_PREFIX)) return stored
        val key = getOrCreateKey() ?: return null
        return try {
            val raw = Base64.decode(stored.removePrefix(ENC_PREFIX), Base64.NO_WRAP)
            val ivLen = raw[0].toInt() and 0xFF
            val iv = raw.copyOfRange(1, 1 + ivLen)
            val enc = raw.copyOfRange(1 + ivLen, raw.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(enc), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun saveSession(
        userId: String,
        deviceId: String,
        accessToken: String,
        refreshToken: String
    ) {
        prefs.edit()
            .putString(KEY_USER_ID, encryptValue(userId))
            .putString(KEY_DEVICE_ID, encryptValue(deviceId))
            .putString(KEY_ACCESS_TOKEN, encryptValue(accessToken))
            .putString(KEY_REFRESH_TOKEN, encryptValue(refreshToken))
            .apply()
    }

    fun getUserId(): String? = decryptValue(prefs.getString(KEY_USER_ID, null))
    fun getDeviceId(): String = prefs.getString(KEY_DEVICE_ID, null)?.let { decryptValue(it) }
        ?: run {
            val generated = prefs.getString(KEY_PERM_DEVICE_ID, null) ?: IdGen.uuid().also {
                prefs.edit().putString(KEY_PERM_DEVICE_ID, it).apply()
            }
            generated
        }
    fun getPersistentDeviceId(): String {
        return prefs.getString(KEY_PERM_DEVICE_ID, null) ?: IdGen.uuid().also {
            prefs.edit().putString(KEY_PERM_DEVICE_ID, it).apply()
        }
    }
    fun getAccessToken(): String? = decryptValue(prefs.getString(KEY_ACCESS_TOKEN, null))
    fun getRefreshToken(): String? = decryptValue(prefs.getString(KEY_REFRESH_TOKEN, null))

    fun clearSession() {
        prefs.edit()
            .remove(KEY_USER_ID)
            .remove(KEY_DEVICE_ID)
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "smartstock_secure_store"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "smartstock_token_master_key"
        private const val ENC_PREFIX = "KS:"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_PERM_DEVICE_ID = "perm_device_id"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
    }
}
