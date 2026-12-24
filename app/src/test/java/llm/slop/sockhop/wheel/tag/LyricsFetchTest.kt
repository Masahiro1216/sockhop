// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.tag

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsFetchTest {
    @Test fun messages() {
        assertEquals("Already has lyrics", LyricsFetch.Result(0, 0, 16).message())
        assertEquals("No lyrics found", LyricsFetch.Result(0, 16, 0).message())
        assertEquals("Added lyrics for 12 of 16", LyricsFetch.Result(12, 16, 0).message())
        assertEquals("Couldn't get lyrics", LyricsFetch.Result(0, 16, 0, cut = true).message())
        assertEquals("Connection lost. Added lyrics for 3 of 16", LyricsFetch.Result(3, 16, 0, cut = true).message())
    }
}
