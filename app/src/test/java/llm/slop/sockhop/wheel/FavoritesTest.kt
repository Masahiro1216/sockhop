// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Test

class FavoritesTest {
    private fun row(name: String, plays: Int, fav: Boolean) = Favorites.Row(name, name, "d", "D", plays, fav)
    private val rows = listOf(row("10 b", 3, true), row("2 a", 0, true), row("c", 7, false), row("d", 3, false), row("e", 0, false))

    @Test fun favoritesInNaturalOrder() {
        assertEquals(listOf("2 a", "10 b"), Favorites.favorites(rows).map { it.name })
    }

    @Test fun mostPlayedByCountThenName() {
        assertEquals(listOf("c", "10 b", "d"), Favorites.mostPlayed(rows).map { it.name })
        assertEquals(listOf("c"), Favorites.mostPlayed(rows, limit = 1).map { it.name })
    }
}
