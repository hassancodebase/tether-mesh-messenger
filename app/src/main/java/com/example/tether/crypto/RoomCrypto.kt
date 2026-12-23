package com.example.tether.crypto

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure Kotlin/Java cryptography helper for Tether rooms.
 *
 * Uses java.util.Base64 and standard JCA APIs so unit tests run directly on the JVM
 * without Android framework dependencies.
 *
 * Security design:
 * 1. Key Derivation: PBKDF2WithHmacSHA256 turns a human-entered passcode into a
 *    strong 256-bit AES key using the room name as the salt and 100,000 iterations.
 * 2. Room Identifier: SHA-256 hex of (roomName + ":" + SHA-256(derivedKey)) so peers
 *    can match rooms without ever sending the passcode over the air.
 * 3. Authenticated Encryption: AES-256-GCM with a fresh 12-byte random IV per message
 *    guarantees both confidentiality and tamper detection.
 */
object RoomCrypto {

    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val AES_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_LENGTH_BYTES = 12
    private const val GCM_TAG_LENGTH_BITS = 128

    private val secureRandom = SecureRandom()

    /**
     * Holds the encrypted message bytes and the random IV, both Base64-encoded for JSON transport.
     */
    data class EncryptedPayload(
        val ciphertextBase64: String,
        val ivBase64: String
    )

    /**
     * Derives a 256-bit AES key from [roomName] and [passcode] using PBKDF2WithHmacSHA256.
     *
     * @return Base64-encoded 32-byte key suitable for local storage in Room.
     */
    fun deriveKeyBase64(roomName: String, passcode: String): String {
        val salt = roomName.toByteArray(Charsets.UTF_8)
        val spec = PBEKeySpec(
            passcode.toCharArray(),
            salt,
            PBKDF2_ITERATIONS,
            KEY_LENGTH_BITS
        )
        return try {
            val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
            val keyBytes = factory.generateSecret(spec).encoded
            Base64.getEncoder().encodeToString(keyBytes)
        } finally {
            // Clear sensitive passcode characters from memory
            spec.clearPassword()
        }
    }

    /**
     * Computes a deterministic room ID from [roomName] and [derivedKeyBase64].
     *
     * Formula: SHA-256 hex of (roomName + ":" + sha256Hex(derivedKeyBytes)).
     * Because only the hash is used, the passcode is never transmitted.
     */
    fun computeRoomId(roomName: String, derivedKeyBase64: String): String {
        val keyBytes = Base64.getDecoder().decode(derivedKeyBase64)
        val derivedKeyHash = sha256Hex(keyBytes)
        val combined = "$roomName:$derivedKeyHash".toByteArray(Charsets.UTF_8)
        return sha256Hex(combined)
    }

    /**
     * Convenience helper returning Pair(roomId, derivedKeyBase64) for a room name and passcode.
     */
    fun deriveRoomCredentials(roomName: String, passcode: String): Pair<String, String> {
        val keyBase64 = deriveKeyBase64(roomName, passcode)
        val roomId = computeRoomId(roomName, keyBase64)
        return roomId to keyBase64
    }

    /**
     * Encrypts [plaintext] with AES-256-GCM using a fresh random 12-byte IV.
     */
    fun encrypt(plaintext: String, derivedKeyBase64: String): EncryptedPayload? {
        return try {
            val keyBytes = Base64.getDecoder().decode(derivedKeyBase64)
            val secretKey = SecretKeySpec(keyBytes, "AES")

            val iv = ByteArray(GCM_IV_LENGTH_BYTES)
            secureRandom.nextBytes(iv)

            val cipher = Cipher.getInstance(AES_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            val encryptedBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

            EncryptedPayload(
                ciphertextBase64 = Base64.getEncoder().encodeToString(encryptedBytes),
                ivBase64 = Base64.getEncoder().encodeToString(iv)
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Decrypts [ciphertextBase64] using [ivBase64] and [derivedKeyBase64].
     *
     * Returns null safely (without throwing) if the passcode/key is wrong,
     * the authentication tag fails, or the Base64 input is malformed.
     */
    fun decrypt(ciphertextBase64: String, ivBase64: String, derivedKeyBase64: String): String? {
        return try {
            val keyBytes = Base64.getDecoder().decode(derivedKeyBase64)
            val iv = Base64.getDecoder().decode(ivBase64)
            val ciphertext = Base64.getDecoder().decode(ciphertextBase64)

            if (iv.size != GCM_IV_LENGTH_BYTES) return null

            val secretKey = SecretKeySpec(keyBytes, "AES")
            val cipher = Cipher.getInstance(AES_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))

            val decryptedBytes = cipher.doFinal(ciphertext)
            String(decryptedBytes, Charsets.UTF_8)
        } catch (_: Exception) {
            // AEADBadTagException or IllegalArgumentException -> wrong passcode or corrupted packet
            null
        }
    }

    private fun sha256Hex(input: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input)
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    private const val ECDSA_ALGORITHM = "SHA256withECDSA"
    private const val EC_KEY_ALG = "EC"

    /**
     * Generates a 256-bit ECDSA keypair and returns Pair(privateKeyBase64, publicKeyBase64).
     */
    fun generateEcdsaKeyPair(): Pair<String, String> {
        val keyPairGen = java.security.KeyPairGenerator.getInstance(EC_KEY_ALG)
        keyPairGen.initialize(256)
        val keyPair = keyPairGen.generateKeyPair()
        val privateBase64 = Base64.getEncoder().encodeToString(keyPair.private.encoded)
        val publicBase64 = Base64.getEncoder().encodeToString(keyPair.public.encoded)
        return privateBase64 to publicBase64
    }

    /**
     * Signs [payload] using [privateKeyBase64] with SHA256withECDSA and returns Base64 signature.
     */
    fun signPayload(payload: String, privateKeyBase64: String): String? {
        return try {
            val privateKeyBytes = Base64.getDecoder().decode(privateKeyBase64)
            val keySpec = java.security.spec.PKCS8EncodedKeySpec(privateKeyBytes)
            val keyFactory = java.security.KeyFactory.getInstance(EC_KEY_ALG)
            val privateKey = keyFactory.generatePrivate(keySpec)

            val signature = java.security.Signature.getInstance(ECDSA_ALGORITHM)
            signature.initSign(privateKey)
            signature.update(payload.toByteArray(Charsets.UTF_8))
            Base64.getEncoder().encodeToString(signature.sign())
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Verifies that [signatureBase64] for [payload] was signed by [publicKeyBase64].
     */
    fun verifySignature(payload: String, signatureBase64: String, publicKeyBase64: String): Boolean {
        return try {
            val publicKeyBytes = Base64.getDecoder().decode(publicKeyBase64)
            val signatureBytes = Base64.getDecoder().decode(signatureBase64)
            val keySpec = java.security.spec.X509EncodedKeySpec(publicKeyBytes)
            val keyFactory = java.security.KeyFactory.getInstance(EC_KEY_ALG)
            val publicKey = keyFactory.generatePublic(keySpec)

            val signature = java.security.Signature.getInstance(ECDSA_ALGORITHM)
            signature.initVerify(publicKey)
            signature.update(payload.toByteArray(Charsets.UTF_8))
            signature.verify(signatureBytes)
        } catch (_: Exception) {
            false
        }
    }
}
