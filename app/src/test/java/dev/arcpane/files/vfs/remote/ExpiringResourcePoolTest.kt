package dev.arcpane.files.vfs.remote

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class ExpiringResourcePoolTest {
    private class FakeConn(val id: Int, var alive: Boolean = true, var closed: Boolean = false)

    @Test
    fun reusesHealthyEvictsStaleAndExpiresIdle() {
        var now = 1_000L
        val nextId = AtomicInteger(1)
        val closedIds = mutableListOf<Int>()

        val pool = ExpiringResourcePool<String, FakeConn>(
            idleTtlMillis = 10_000L,
            clock = { now },
            isAlive = { it.alive && !it.closed },
            onClose = {
                it.closed = true
                closedIds += it.id
            }
        )

        val id1 = pool.withResource("s1", { FakeConn(nextId.getAndIncrement()) }) { it.id }
        val id2 = pool.withResource("s1", { FakeConn(nextId.getAndIncrement()) }) { it.id }
        assertEquals(1, id1)
        assertEquals(1, id2)

        // Advance past TTL -> old connection evicted & recreated
        now = 15_000L
        val id3 = pool.withResource("s1", { FakeConn(nextId.getAndIncrement()) }) { it.id }
        assertEquals(2, id3)
        assertEquals(listOf(1), closedIds)

        // Mark dead -> health check evicts & recreates
        val current = pool.getOrCreate("s1") { FakeConn(nextId.getAndIncrement()) }
        current.alive = false
        val id4 = pool.withResource("s1", { FakeConn(nextId.getAndIncrement()) }) { it.id }
        assertEquals(3, id4)
        assertEquals(listOf(1, 2), closedIds)

        pool.closeAll()
        assertEquals(0, pool.size())
        assertEquals(listOf(1, 2, 3), closedIds)
    }
}
