package com.anisequel

import com.anisequel.data.repository.isCacheEntryExpired
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CacheExpiryTest {

    private val now = 1_700_000_000_000L
    private val ttl = 60_000L

    @Test
    fun `an entry is fresh up to and including its ttl`() {
        assertFalse(isCacheEntryExpired(now, now, ttl))
        assertFalse(isCacheEntryExpired(now, now - ttl, ttl))
    }

    @Test
    fun `an entry is expired one millisecond past its ttl`() {
        assertTrue(isCacheEntryExpired(now, now - ttl - 1, ttl))
    }

    @Test
    fun `a future stamp is expired rather than permanently fresh`() {
        assertTrue(isCacheEntryExpired(now, now + 1, ttl))
        assertTrue(isCacheEntryExpired(now, now + Long.MAX_VALUE / 2, ttl))
    }

    @Test
    fun `an extreme old stamp cannot overflow into freshness`() {
        assertTrue(isCacheEntryExpired(now, Long.MIN_VALUE, ttl))
    }
}
