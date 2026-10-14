package com.afilishop.app.model

/** Internal encoder ceilings; the RTC SDK adapts below these limits to actual bandwidth. */
enum class LiveVideoQuality(val width: Int, val height: Int, val fps: Int) {
    ECONOMY(360, 640, 15),
    BALANCED(540, 960, 24),
    HD(720, 1280, 30),
}

data class LiveBroadcastSettings(
    val micOn: Boolean = true,
    val frontCamera: Boolean = true,
)

fun liveQualityForConnection(metered: Boolean, dataSaver: Boolean): LiveVideoQuality = when {
    dataSaver -> LiveVideoQuality.ECONOMY
    metered -> LiveVideoQuality.BALANCED
    else -> LiveVideoQuality.HD
}

fun liveFrontCamera(initialFront: Boolean, switchCount: Int): Boolean =
    if (switchCount % 2 == 0) initialFront else !initialFront

data class LiveEntranceNotice(val id: String, val person: LivePerson, val follow: Boolean = false)
data class LiveGiftReceipt(val id: String, val name: String, val quantity: Int)

fun LiveGift.totalCost(quantity: Int): Long = costPoints.toLong() * quantity
