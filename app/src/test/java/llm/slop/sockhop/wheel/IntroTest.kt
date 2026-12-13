package llm.slop.sockhop.wheel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroTest {
    @Test fun showsOncePerBoot() {
        assertTrue(Intro.shouldShow(bootCount = 5, shownAtBoot = null)) // 初めて
        assertTrue(Intro.shouldShow(bootCount = 6, shownAtBoot = 5)) // 電源を入れ直した
        assertFalse(Intro.shouldShow(bootCount = 6, shownAtBoot = 6)) // 更新や落ちたあとの立ち上がり
        assertTrue(Intro.shouldShow(bootCount = null, shownAtBoot = 6)) // 数えられない端末では毎回
    }
}
