package com.example.tether.mesh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for [MeshRouter] covering duplicate packet suppression,
 * LRU cache eviction, TTL decrement, and stopping forwarding when TTL reaches 1.
 */
class MeshRouterTest {

    @Test
    fun processIncoming_duplicatePacket_isDropped() {
        val router = MeshRouter()
        val first = router.processIncoming(packetId = "pkt-1", currentHopCount = 0, currentTtl = 6)
        assertTrue(first.shouldAccept)
        assertTrue(first.shouldForward)
        assertEquals(1, first.nextHopCount)
        assertEquals(5, first.nextTtl)

        val duplicate = router.processIncoming(packetId = "pkt-1", currentHopCount = 0, currentTtl = 6)
        assertFalse(duplicate.shouldAccept)
        assertFalse(duplicate.shouldForward)
    }

    @Test
    fun processIncoming_ttlOne_acceptsLocallyButStopsForwarding() {
        val router = MeshRouter()
        val decision = router.processIncoming(packetId = "pkt-final", currentHopCount = 5, currentTtl = 1)

        assertTrue(decision.shouldAccept)
        assertFalse(decision.shouldForward)
        assertEquals(6, decision.nextHopCount)
        assertEquals(0, decision.nextTtl)
    }

    @Test
    fun processIncoming_lruEviction_evictsOldestBeyondCapacity() {
        val router = MeshRouter(maxCacheSize = 3)

        router.processIncoming("pkt-1", 0, 6)
        router.processIncoming("pkt-2", 0, 6)
        router.processIncoming("pkt-3", 0, 6)
        assertEquals(3, router.cacheSize())

        // Adding a 4th packet evicts pkt-1 (the least recently used)
        router.processIncoming("pkt-4", 0, 6)
        assertEquals(3, router.cacheSize())

        assertFalse(router.isSeen("pkt-1"))
        assertTrue(router.isSeen("pkt-2"))
        assertTrue(router.isSeen("pkt-3"))
        assertTrue(router.isSeen("pkt-4"))
    }
}
