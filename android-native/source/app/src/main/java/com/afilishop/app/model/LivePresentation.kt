package com.afilishop.app.model

enum class LiveVideoQuality(val title: String, val detail: String, val width: Int, val height: Int, val fps: Int) {
    AUTOMATIC("Automática", "Ajusta à conexão e à economia de dados", 540, 960, 24),
    ECONOMY("Econômica", "360p · usa menos internet", 360, 640, 15),
    BALANCED("Equilibrada", "540p · qualidade e fluidez", 540, 960, 24),
    HD("Alta", "720p · para uma conexão estável", 720, 1280, 30),
}

data class LiveBroadcastSettings(
    val micOn: Boolean = true,
    val frontCamera: Boolean = true,
    val quality: LiveVideoQuality = LiveVideoQuality.AUTOMATIC,
)

fun LiveVideoQuality.forConnection(metered: Boolean, dataSaver: Boolean): LiveVideoQuality =
    if (this != LiveVideoQuality.AUTOMATIC) this else when {
        dataSaver -> LiveVideoQuality.ECONOMY
        metered -> LiveVideoQuality.BALANCED
        else -> LiveVideoQuality.HD
    }

fun liveFrontCamera(initialFront: Boolean, switchCount: Int): Boolean =
    if (switchCount % 2 == 0) initialFront else !initialFront

data class LiveEntranceNotice(val id: String, val person: LivePerson, val follow: Boolean = false)
data class LiveGiftReceipt(val id: String, val name: String, val quantity: Int)

fun LiveGift.totalCost(quantity: Int): Long = costPoints.toLong() * quantity
