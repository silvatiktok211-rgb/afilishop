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
    @Test(expected = IllegalArgumentException::class)
    fun rejectsFullScreenLarge() {
        GiftPackage.parse("""{"id":"a","name":"Castelo","priceCoins":5,"durationMs":5000,"type":"grande","canvas":{"width":720,"height":704},"area":"tela_inteira","hasAudio":true,"version":1,"animation":"gift.vap.mp4"}""")
    }
}
