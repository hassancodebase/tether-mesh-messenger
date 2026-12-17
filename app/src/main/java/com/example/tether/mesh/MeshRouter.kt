package com.example.tether.mesh

/**
 * Pure Kotlin flood-routing decision engine with zero Android framework dependencies.
 *
 * Responsibilities:
 * 1. Maintain a thread-safe in-memory LRU cache (default 1000 entries) of seen packet UUIDs
 *    to prevent infinite broadcast loops on the mesh.
 * 2. Increment hopCount when a packet traverses a device.
 * 3. Decrement TTL (Time-To-Live) and decide whether the packet should be forwarded to peers:
 *    - ttl > 1 -> forward with ttl - 1
 *    - ttl <= 1 -> accept locally, do NOT forward further.
 */
class MeshRouter(private val maxCacheSize: Int = DEFAULT_CACHE_SIZE) {

    /**
     * Outcome of evaluating an incoming packet against the router's duplicate cache and TTL rules.
     */
    data class RouteDecision(
        val shouldAccept: Boolean,
        val shouldForward: Boolean,
        val nextHopCount: Int,
        val nextTtl: Int
    )

    // LinkedHashMap in access-order mode acts as a bounded LRU set
    private val seenCache = object : LinkedHashMap<String, Boolean>(maxCacheSize, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean {
            return size > maxCacheSize
        }
    }

    /**
     * Checks whether [packetId] is currently in the in-memory LRU cache.
     */
    @Synchronized
    fun isSeen(packetId: String): Boolean {
        return seenCache.containsKey(packetId)
    }

    /**
     * Marks a locally created or database-matched [packetId] as already seen.
     */
    @Synchronized
    fun markSeen(packetId: String) {
        seenCache[packetId] = true
    }

    /**
     * Evaluates an incoming packet:
     * - Drops duplicates immediately.
     * - Marks new packets seen, increments hopCount, and decrements TTL if > 1.
     */
    @Synchronized
    fun processIncoming(
        packetId: String,
        currentHopCount: Int,
        currentTtl: Int
    ): RouteDecision {
        if (seenCache.containsKey(packetId)) {
            return RouteDecision(
                shouldAccept = false,
                shouldForward = false,
                nextHopCount = currentHopCount,
                nextTtl = currentTtl
            )
        }

        seenCache[packetId] = true

        val nextHopCount = currentHopCount + 1
        val shouldForward = currentTtl > 1
        val nextTtl = if (shouldForward) currentTtl - 1 else 0

        return RouteDecision(
            shouldAccept = true,
            shouldForward = shouldForward,
            nextHopCount = nextHopCount,
            nextTtl = nextTtl
        )
    }

    /**
     * Returns the current number of packet IDs held in the LRU cache.
     */
    @Synchronized
    fun cacheSize(): Int = seenCache.size

    @Synchronized
    fun clear() {
        seenCache.clear()
    }

    companion object {
        const val DEFAULT_CACHE_SIZE = 1000
        const val DEFAULT_CHAT_TTL = 6
        const val DEFAULT_SOS_TTL = 10
    }
}
