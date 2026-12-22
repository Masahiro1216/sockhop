// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardTest {
    @Test fun nearIsCloserThanMaxRangeOr5cm() {
        // 「近い・遠い」だけを返すセンサー（0 か 最大の距離）
        assertTrue(Guard.isNear(0f, 5f))
        assertFalse(Guard.isNear(5f, 5f))
        // 距離を返すセンサーは 5 cm で分ける
        assertTrue(Guard.isNear(3f, 10f))
        assertFalse(Guard.isNear(8f, 10f))
    }

    @Test fun lyingFaceUpIsNotAPocket() {
        assertTrue(Guard.isLyingFaceUp(0f, 0f, 9.8f)) // 机の上
        assertTrue(Guard.isLyingFaceUp(2f, 1f, 9.5f)) // 少し傾いた机
        assertFalse(Guard.isLyingFaceUp(0f, 9.8f, 0f)) // 立っている（ポケット）
        assertFalse(Guard.isLyingFaceUp(0f, 0f, -9.8f)) // 画面が下
        assertFalse(Guard.isLyingFaceUp(0f, 6f, 7f)) // 斜め
        assertFalse(Guard.isLyingFaceUp(0f, 0f, 0f))
    }
}

class GuardSleepTest {
    @org.junit.Test fun sleepsSoonButNotOnABriefWave() {
        // 一瞬手が近づいただけ（1秒ほど）では眠らせず、ポケットに入れたら数秒で眠らせる
        assertTrue(Guard.POCKET_SLEEP_MS in 2_000L..5_000L)
    }

    @Test fun screenStaysOnFiveMinutesOrWhilePlayingWithoutPocketGuard() {
        val m = 60_000L
        org.junit.Assert.assertTrue(Guard.keepScreenOn(4 * m, playing = false, pocketGuard = true, near = false))
        org.junit.Assert.assertFalse(Guard.keepScreenOn(5 * m, playing = false, pocketGuard = true, near = false))
        org.junit.Assert.assertFalse(Guard.keepScreenOn(30 * m, playing = true, pocketGuard = true, near = false))
        org.junit.Assert.assertTrue(Guard.keepScreenOn(30 * m, playing = true, pocketGuard = false, near = false))
        org.junit.Assert.assertFalse(Guard.keepScreenOn(30 * m, playing = false, pocketGuard = false, near = false))
        org.junit.Assert.assertFalse(Guard.keepScreenOn(0, playing = true, pocketGuard = false, near = true))
    }

    @Test fun landscapeClockKeepsScreenOnUnlessCovered() {
        val m = 60_000L
        assertTrue(Guard.keepScreenOn(30 * m, playing = false, pocketGuard = true, near = false, clock = true))
        assertFalse(Guard.keepScreenOn(30 * m, playing = false, pocketGuard = true, near = true, clock = true))
    }

    // CD の取り込み中・目覚ましの間は、触らなくても画面を消さない（覆われていても）
    @Test fun importOrAlarmKeepsScreenOnEvenCovered() {
        val m = 60_000L
        assertTrue(Guard.keepScreenOn(30 * m, playing = false, pocketGuard = true, near = false, busy = true))
        assertTrue(Guard.keepScreenOn(30 * m, playing = false, pocketGuard = true, near = true, busy = true))
        assertFalse(Guard.keepScreenOn(30 * m, playing = false, pocketGuard = true, near = false, busy = false))
    }

    @Test fun visualizerKeepsScreenOnOnlyWhilePlayingAndUncovered() {
        val m = 60_000L
        assertTrue(Guard.keepScreenOn(30 * m, playing = true, pocketGuard = true, near = false, visualizer = true))
        assertFalse(Guard.keepScreenOn(30 * m, playing = false, pocketGuard = true, near = false, visualizer = true))
        assertFalse(Guard.keepScreenOn(30 * m, playing = true, pocketGuard = true, near = true, visualizer = true))
    }
}
