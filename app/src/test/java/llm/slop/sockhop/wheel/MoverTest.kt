// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import llm.slop.sockhop.ui.Doc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoverTest {
    private val music = "3A2D-1D09:Music"
    private val album = Doc("$music/Strokes/Is This It", "Is This It", isDir = true)

    @Test fun cantMoveIntoItselfOrToTheSamePlace() {
        assertTrue(Mover.canMove(album, "$music/Strokes", "$music/The Strokes"))
        assertFalse(Mover.canMove(album, "$music/Strokes", "$music/Strokes"))
        assertFalse(Mover.canMove(album, "$music/Strokes", album.id))
        assertFalse(Mover.canMove(album, "$music/Strokes", album.id + "/CD1"))
        // 名前が前だけ同じフォルダ（Is This It 2）は中ではない
        assertTrue(Mover.canMove(album, "$music/Strokes", album.id + " 2"))
    }

    @Test fun mergeOnlyFoldersIntoAnotherPlace() {
        assertTrue(Mover.canMerge(album, "$music/The Strokes/Is This It"))
        assertFalse(Mover.canMerge(album, album.id))
        assertFalse(Mover.canMerge(album, album.id + "/CD1"))
        assertFalse(Mover.canMerge(Doc("$music/a.mp3", "a.mp3", isDir = false), music))
    }

    @Test fun relocatesSongsInsideAMovedFolder() {
        val pairs = listOf("/Music/Strokes/Is This It" to "/Music/The Strokes/Is This It", "/Music/a.mp3" to "/Music/x/a.mp3")
        assertEquals("/Music/The Strokes/Is This It/01 Is This It.flac", Mover.relocate("/Music/Strokes/Is This It/01 Is This It.flac", pairs))
        assertEquals("/Music/x/a.mp3", Mover.relocate("/Music/a.mp3", pairs))
        assertEquals("/Music/Strokes/Is This It 2/01.mp3", Mover.relocate("/Music/Strokes/Is This It 2/01.mp3", pairs))
    }

    @Test fun messages() {
        assertEquals("Moved", Mover.message(3, 0, 0))
        assertEquals("Moved. Left 1 file where it was:\nthe same name is already there", Mover.message(2, 1, 0))
        assertEquals("Couldn't move 2 items", Mover.message(0, 0, 2))
    }

    @Test fun folderNamesForTheCard() {
        assertEquals("AC-DC", FileNameSafe.of("AC/DC")?.replace("ACDC", "AC-DC") ?: "")
        assertEquals("What", FileNameSafe.of(" What?. "))
        assertNull(FileNameSafe.of(" .. "))
    }
}
