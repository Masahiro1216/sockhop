// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.tagger

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NetTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun acoustIdAllowsThreeASecond() {
        var now = 0L
        val p = Pacer(334) { now }
        // 1秒の間に取れる枠は 3 つ（0, 334, 668）で、4つ目は 1 秒を過ぎる
        val waits = (1..4).map { p.reserve() }
        assertEquals(listOf(0L, 334L, 668L, 1002L), waits)
        now = 5000
        assertEquals(0L, p.reserve())
    }

    @Test fun musicBrainzAllowsOneASecond() {
        val p = Pacer(1000) { 0L }
        assertEquals(listOf(0L, 1000L, 2000L), (1..3).map { p.reserve() })
    }

    @Test fun busyWidensTheGapAndSuccessRestoresIt() {
        var now = 0L
        val p = Pacer(1000, maxGapMs = 4000) { now }
        p.reserve()
        p.backoff()
        assertEquals(2000L, p.gapMs)
        p.backoff(); p.backoff()
        assertEquals(4000L, p.gapMs) // 上限で止まる
        assertTrue(p.reserve() >= 4000L)
        p.ok()
        assertEquals(1000L, p.gapMs)
    }

    @Test fun retriesOn503ThenSucceedsAndCaches() = runBlocking {
        var calls = 0
        val net = Net("t", tmp.root, clock = { 0L }) { _, _ ->
            calls++
            if (calls < 3) Net.Response(503, ByteArray(0), null) else Net.Response(200, "ok".toByteArray(), null)
        }
        val url = Api.releaseUrl("x")
        assertArrayEquals("ok".toByteArray(), net.get(url))
        assertEquals(3, calls)
        assertArrayEquals("ok".toByteArray(), net.get(url)) // キャッシュから
        assertEquals(3, calls)
    }

    @Test fun givesUpAfterRetries() = runBlocking {
        var calls = 0
        val net = Net("t", null, clock = { 0L }) { _, _ -> calls++; Net.Response(429, ByteArray(0), null) }
        try {
            net.get(Api.releaseUrl("x")); fail()
        } catch (e: Net.Failed) {
            assertEquals(503, e.code)
        }
        assertEquals(Net.RETRIES, calls)
    }

    @Test fun notFoundIsNullAndRemembered() = runBlocking {
        var calls = 0
        val net = Net("t", tmp.root, clock = { 0L }) { _, _ -> calls++; Net.Response(404, ByteArray(0), null) }
        assertNull(net.get(Api.coverUrl("release", "x")))
        assertNull(net.get(Api.coverUrl("release", "x")))
        assertEquals(1, calls)
    }

    @Test fun onlyAllowedHosts() = runBlocking {
        val net = Net("t", null, clock = { 0L }) { _, _ -> Net.Response(200, ByteArray(1), null) }
        try {
            net.get("https://example.com/x"); fail()
        } catch (e: Net.Failed) {
            assertTrue(e.message!!.contains("not allowed"))
        }
        assertTrue(Net.redirectAllowed("ia800.us.archive.org"))
        assertTrue(!Net.redirectAllowed("archive.org.evil.com"))
    }
}
