// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 前に見つかったバグがまた起きないか。1つのテストが1つのバグ（いつ・どう壊れていたか）。
 * ほかのファイルにあるバグのテストは README の「バグとテスト」の表にまとめてある。
 */
class RegressionTest {
    // 2026-12-20（103 の回帰テスト）: プレイリストのファイル（Missing Test.m3u8）が Recently Added に曲として出ていた
    @Test fun playlistFilesAreNotSongs() {
        assertEquals(false, Catalog.isSong("Missing Test.m3u8"))
        assertEquals(false, Catalog.isSong("old.M3U"))
        assertEquals(true, Catalog.isSong("01 Ether.flac"))
    }

    // 2026-12-18（92）: 再生画面でジャケットをタップしても何も起きず、歌詞が出ないと思われた
    @Test fun tapShowsLyricsWhenThereAreSome() {
        assertEquals(WheelLyrics.Tap.SHOW, WheelLyrics.tap(showing = false, hasLyrics = true))
        assertEquals(WheelLyrics.Tap.HIDE, WheelLyrics.tap(showing = true, hasLyrics = true))
        assertEquals(WheelLyrics.Tap.NONE, WheelLyrics.tap(showing = false, hasLyrics = false))
    }

    // 2026-12-17: Auto Lock を Off にしたら、画面が消えてもロックは掛からない（自分で掛けたものは残す）
    @Test fun autoLockOffDoesNotLockWhenTheScreenGoesOff() {
        assertFalse(Guard.lockedAfterScreenOff(autoLock = false, locked = false))
        assertTrue(Guard.lockedAfterScreenOff(autoLock = false, locked = true))
        assertTrue(Guard.lockedAfterScreenOff(autoLock = true, locked = false))
    }

    // v69: 画面を離れて戻ったとき、つけておく印を付け直さず、1分で画面が消えていた
    @Test fun keepOnFlagIsPutBackAfterLeaving() {
        val f = KeepOnFlag()
        assertTrue(f.change(true)) // 最初は付ける
        assertFalse(f.change(true)) // 同じなら何もしない
        f.forget() // 画面を離れた（onPause で外した）
        assertTrue(f.change(true)) // 戻ったら付け直す
    }

    @Test fun keepOnFlagIsOffBeforeSleeping() {
        val f = KeepOnFlag()
        f.change(true)
        f.markOff() // ポケットで眠らせる前に外した
        assertTrue(f.isOff) // 触ったらすぐ付け直す
        assertTrue(f.change(true))
        assertFalse(f.isOff)
    }

    // 2026-12-16: 曲にもフォルダにも絵がないアルバムで、一覧には絵が出るのにほかの画面では ♪ だった
    @Test fun songWithoutArtUsesTheAlbumTile() {
        assertEquals("tile", ArtStore.songOrTile({ null }, { "tile" }))
        var tileRead = false
        assertEquals("song", ArtStore.songOrTile({ "song" }, { tileRead = true; "tile" }))
        assertFalse(tileRead) // 曲の絵があればタイルは読まない
        assertEquals(null, ArtStore.songOrTile<String>({ null }, { null }))
    }

    // v59: 消えた曲が再生の並びに残り、▶ やイヤホンのボタンで何も鳴らなかった
    @Test fun goneSongInTheQueueIsReplacedOnlyWhenPaused() {
        assertTrue(Catalog.replaceStaleQueue(playing = false, currentId = "a", lastId = "b", gone = true))
        assertFalse(Catalog.replaceStaleQueue(playing = true, currentId = "a", lastId = "b", gone = true))
        assertFalse(Catalog.replaceStaleQueue(playing = false, currentId = "a", lastId = "b", gone = false))
        assertFalse(Catalog.replaceStaleQueue(playing = false, currentId = "b", lastId = "b", gone = true))
        assertFalse(Catalog.replaceStaleQueue(playing = false, currentId = null, lastId = "b", gone = true))
    }

    // v26・v27: 曲を足す・消す・同じ名前で差し替える・名前を変える、のどれでも一覧を読み直す
    @Test fun librarySignatureNoticesEveryChange() {
        val base = listOf(
            WheelLibrary.dirLine("/A", 1L),
            WheelLibrary.fileLine("/A/01 x.mp3", 100L, 5L),
            WheelLibrary.fileLine("/A/02 y.mp3", 200L, 5L),
        )
        val sig = WheelLibrary.signature(base)
        assertEquals(sig, WheelLibrary.signature(base.reversed())) // 読んだ順には左右されない
        assertNotEquals(sig, WheelLibrary.signature(base + WheelLibrary.fileLine("/A/03 z.mp3", 1L, 5L)))
        assertNotEquals(sig, WheelLibrary.signature(base.dropLast(1)))
        assertNotEquals(sig, WheelLibrary.signature(base.dropLast(1) + WheelLibrary.fileLine("/A/02 y.mp3", 201L, 5L)))
        assertNotEquals(sig, WheelLibrary.signature(base.dropLast(1) + WheelLibrary.fileLine("/A/02 Y.mp3", 200L, 5L)))
    }

    // 2026-12-18: Folders が、曲がなくフォルダが1つの段を飛ばしていた（アーティストが1組だと Music もアーティストも出ず、
    // 2組目を入れると入口の形が変わる）。飛ばすのは、カードそのものを選んで中に Music だけがあるときだけ
    @Test fun foldersKeepTheRealLevels() {
        assertFalse(WheelLibrary.intoMusic(listOf("The strokes"), tracks = 0))
        assertTrue(WheelLibrary.intoMusic(listOf("Music"), tracks = 0))
        assertTrue(WheelLibrary.intoMusic(listOf("music"), tracks = 0))
        assertFalse(WheelLibrary.intoMusic(listOf("Music", "DCIM"), tracks = 0))
        assertFalse(WheelLibrary.intoMusic(listOf("Music"), tracks = 1))
    }

    @Test fun foldersHideOnlyThePlaylistFolder() {
        val a = llm.slop.sockhop.ui.Doc("v:Music/A", "A", isDir = true)
        val pl = llm.slop.sockhop.ui.Doc("v:Music/Playlists", "Playlists", isDir = true)
        assertEquals(listOf(a), WheelLibrary.withoutPlaylistDir(listOf(a, pl), "v:Music/Playlists"))
        assertEquals(listOf(a, pl), WheelLibrary.withoutPlaylistDir(listOf(a, pl), null))
    }

    // 2026-12-18: プレイリストの中の消えた曲は、一覧で見分けがつかず、選ぶと黙って次の曲へ飛ばされた
    @Test fun missingSongsAreLeftOutOfTheQueue() {
        val (kept, at) = Playlists.skipMissing(3, { it == 1 }, start = 2)
        assertEquals(listOf(0, 2), kept)
        assertEquals(1, at) // 3曲目は、飛ばしたあとの並びでは2曲目
        assertEquals(listOf(0, 1, 2) to 0, Playlists.skipMissing(3, { false }, start = 0))
        assertEquals("Skipping 1 missing song", Playlists.skippedMessage(1))
        assertEquals("Skipping 2 missing songs", Playlists.skippedMessage(2))
    }

    // カードが抜かれている（0曲）ときに、覚えていた一覧を空で上書きしない
    @Test fun emptyCardKeepsTheSavedLibrary() {
        assertFalse(WheelLibrary.keepsSaved(0))
        assertTrue(WheelLibrary.keepsSaved(1))
    }
}
