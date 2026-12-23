package com.example.tether.mesh

import com.example.tether.crypto.RoomCrypto
import com.example.tether.util.CompassHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketTest {

    @Test
    fun compassCardinalDirectionCalculation() {
        assertEquals("N", CompassHelper.getCardinalDirection(0f))
        assertEquals("N", CompassHelper.getCardinalDirection(355f))
        assertEquals("NE", CompassHelper.getCardinalDirection(45f))
        assertEquals("E", CompassHelper.getCardinalDirection(90f))
        assertEquals("SE", CompassHelper.getCardinalDirection(135f))
        assertEquals("S", CompassHelper.getCardinalDirection(180f))
        assertEquals("SW", CompassHelper.getCardinalDirection(225f))
        assertEquals("W", CompassHelper.getCardinalDirection(270f))
        assertEquals("NW", CompassHelper.getCardinalDirection(315f))
    }

    @Test
    fun ecdsaSignatureSigningAndVerification() {
        val (privKey, pubKey) = RoomCrypto.generateEcdsaKeyPair()
        val payload = "pkt-100:sender-dev-1:1700000000000:Voice Memo:ciphertextBase64"

        val sig = RoomCrypto.signPayload(payload, privKey)
        assertNotNull(sig)

        val verified = RoomCrypto.verifySignature(payload, sig!!, pubKey)
        assertTrue(verified)
    }
}
