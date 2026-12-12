package com.afilishop.app.model

import org.junit.Assert.*
import org.junit.Test

class GiftPackageTest {
    @Test fun repeatsPreservePlayingIdAndPriority() {
        fun gift(id: String, price: Int, sender: String = "u") = LiveEffect(id, id, giftId = id.substringBefore("-"), senderId = sender, priceCoins = price)
        val a = gift("rose-1", 10)
        val queue = enqueueLiveGift(enqueueLiveGift(enqueueLiveGift(listOf(a), gift("cheap-1", 1)), gift("gold-1", 100)), gift("rose-2", 10))
        assertEquals(listOf("rose-1", "gold-1", "cheap-1"), queue.map { it.id })
        assertEquals(2, queue.first().quantity)
    }
    @Test fun largeUsesBottom55Percent() {
        val p = GiftPackage.parse("""{"id":"a","name":"Castelo","priceCoins":5,"durationMs":5000,"type":"grande","canvas":{"width":720,"height":704},"area":"inferior","hasAudio":true,"version":1,"animation":"gift.vap.mp4"}""")
        assertEquals(.55f, p.heightFraction, .0001f)
    }
    private val cinematic = """{"id":"a","name":"Dragão","priceCoins":0,"durationMs":10000,"type":"grande","canvas":{"width":960,"height":1280},"area":"inferior","hasAudio":true,"version":1,"animation":"gift.mp4","sha256":{"gift.mp4":"${"a".repeat(64)}","icon.png":"${"b".repeat(64)}"}}"""
    @Test fun ordinaryMp4OptsInto65PercentWithoutChangingLegacy() {
        val p = GiftPackage.parse(cinematic)
        assertTrue(p.cinematicVideo)
        assertEquals(.65f, p.heightFractionCinematic, .0001f)
        assertFalse(GiftPackage.parse(cinematic.replace("gift.mp4", "gift.vap.mp4")).cinematicVideo)
    }
    @Test(expected = IllegalArgumentException::class)
    fun rejectsCinematicWithoutHashes() {
        GiftPackage.parse(cinematic.substringBefore(",\"sha256\"") + "}")
    }
    @Test fun cinematicFadePreservesPeakAndEndsTransparent() {
        assertEquals(0f, cinematicGiftOpacity(0, 10000), .0001f)
        assertEquals(.5f, cinematicGiftOpacity(150, 10000), .0001f)
        assertEquals(1f, cinematicGiftOpacity(300, 10000), .0001f)
        assertEquals(1f, cinematicGiftOpacity(9700, 10000), .0001f)
        assertEquals(0f, cinematicGiftOpacity(10000, 10000), .0001f)
    }
    @Test(expected = IllegalArgumentException::class)
    fun rejectsFullScreenLarge() {
        GiftPackage.parse("""{"id":"a","name":"Castelo","priceCoins":5,"durationMs":5000,"type":"grande","canvas":{"width":720,"height":704},"area":"tela_inteira","hasAudio":true,"version":1,"animation":"gift.vap.mp4"}""")
    }

    @Test fun cinematicUsesFullHeightAndSymmetricCrop() {
        assertEquals(1f, cinematicScaleX(936, 1248, .75f), .0001f)
        assertEquals(1.083333f, cinematicScaleX(1080, 1560, .75f), .0001f)
        assertEquals(1f, cinematicScaleX(0, 0, .75f), .0001f)
    }

    @Test fun loadingTimeNeverConsumesPlayback() {
        assertFalse(cinematicStalled(46_000L, 45_900L, true))
        assertFalse(cinematicStalled(19_999L, 0L, false))
        assertTrue(cinematicStalled(20_000L, 0L, false))
        assertTrue(cinematicStalled(57_900L, 45_900L, true))
    }
}
