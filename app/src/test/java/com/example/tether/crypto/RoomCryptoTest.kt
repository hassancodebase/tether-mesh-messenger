package com.example.tether.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Pure JVM unit tests for [RoomCrypto] verifying key derivation, AES-GCM round-trip,
 * wrong-passcode failure safety, and unique IV generation per encryption.
 */
class RoomCryptoTest {

    @Test
    fun encryptAndDecrypt_roundTrip_returnsOriginalPlaintext() {
        val (roomId, keyBase64) = RoomCrypto.deriveRoomCredentials("Margalla Trail 5", "hiking2026")
        assertEquals(64, roomId.length) // SHA-256 hex length

        val original = "Meet at Trail 5 viewpoint! Water low."
        val encrypted = RoomCrypto.encrypt(original, keyBase64)
        assertNotNull(encrypted)

        val decrypted = RoomCrypto.decrypt(
            ciphertextBase64 = encrypted!!.ciphertextBase64,
            ivBase64 = encrypted.ivBase64,
            derivedKeyBase64 = keyBase64
        )
        assertEquals(original, decrypted)
    }

    @Test
    fun decrypt_withWrongPasscode_returnsNullSafely() {
        val roomName = "Margalla Trail 5"
        val rightKey = RoomCrypto.deriveKeyBase64(roomName, "correctPass")
        val wrongKey = RoomCrypto.deriveKeyBase64(roomName, "wrongPass")

        val encrypted = RoomCrypto.encrypt("Secret emergency coordinates", rightKey)
        assertNotNull(encrypted)

        val decrypted = RoomCrypto.decrypt(
            ciphertextBase64 = encrypted!!.ciphertextBase64,
            ivBase64 = encrypted.ivBase64,
            derivedKeyBase64 = wrongKey
        )
        assertNull(decrypted)
    }

    @Test
    fun encrypt_sameMessageTwice_usesDifferentIvEachTime() {
        val key = RoomCrypto.deriveKeyBase64("RescueTeam", "alpha99")
        val plaintext = "Same message text"

        val first = RoomCrypto.encrypt(plaintext, key)!!
        val second = RoomCrypto.encrypt(plaintext, key)!!

        assertNotEquals(first.ivBase64, second.ivBase64)
        assertNotEquals(first.ciphertextBase64, second.ciphertextBase64)
    }

    @Test
    fun deriveRoomCredentials_sameInputsProduceSameRoomId() {
        val (id1, key1) = RoomCrypto.deriveRoomCredentials("TrailGroup", "1234")
        val (id2, key2) = RoomCrypto.deriveRoomCredentials("TrailGroup", "1234")
        val (id3, _) = RoomCrypto.deriveRoomCredentials("TrailGroup", "9999")

        assertEquals(id1, id2)
        assertEquals(key1, key2)
        assertNotEquals(id1, id3)
    }

    @Test
    fun encryptAndDecrypt_base64ImageData_roundTripSuccess() {
        val (_, keyBase64) = RoomCrypto.deriveRoomCredentials("PhotoRoom", "pass1234")
        val fakeImageBase64 = "UklGRiQAAABXRUJQVlA4IBgAAAAwAQCdASoBAAEAAQAcJaACdLoAA3AA/v38AAAA"

        val encrypted = RoomCrypto.encrypt(fakeImageBase64, keyBase64)
        assertNotNull(encrypted)

        val decrypted = RoomCrypto.decrypt(
            ciphertextBase64 = encrypted!!.ciphertextBase64,
            ivBase64 = encrypted.ivBase64,
            derivedKeyBase64 = keyBase64
        )
        assertEquals(fakeImageBase64, decrypted)
    }
}
