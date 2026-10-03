package com.afilishop.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Cosmetic only: these levels never grant access to paid app features. */
data class ProfileFrame(
    val id: String,
    val name: String,
    val minimumLevel: Int,
    val color: Long,
    val style: FrameStyle,
)

enum class FrameStyle(val label: String) { MASCULINE("Masculinas"), FEMININE("Femininas") }

object ProfileFrames {
    val levelNames = listOf("Iniciante", "Aprendiz", "Veterano", "Lendário")
    val all = listOf(
        ProfileFrame("heart", "Corações", 1, 0xFFE44CD9, FrameStyle.FEMININE),
        ProfileFrame("blue_crown", "Coroa azul", 1, 0xFF259AFF, FrameStyle.MASCULINE),
        ProfileFrame("blossom", "Flores", 1, 0xFFFA76B0, FrameStyle.FEMININE),
        ProfileFrame("stars", "Estrelas", 1, 0xFFFFB52B, FrameStyle.MASCULINE),
        ProfileFrame("cat", "Gatinho", 1, 0xFF9D52EC, FrameStyle.FEMININE),
        ProfileFrame("fire", "Chamas", 2, 0xFFFF5D0A, FrameStyle.MASCULINE),
        ProfileFrame("ocean", "Ondas", 2, 0xFF119DF4, FrameStyle.MASCULINE),
        ProfileFrame("butterfly", "Borboletas", 2, 0xFFC75AFF, FrameStyle.FEMININE),
        ProfileFrame("forest", "Folhas", 2, 0xFF6DC943, FrameStyle.FEMININE),
        ProfileFrame("neon", "Coroa neon", 2, 0xFF8A43FF, FrameStyle.MASCULINE),
        ProfileFrame("dragon", "Dragão", 3, 0xFFE33138, FrameStyle.MASCULINE),
        ProfileFrame("ice", "Cristal de gelo", 3, 0xFF439DFB, FrameStyle.MASCULINE),
        ProfileFrame("angel", "Coração alado", 3, 0xFFF47FC5, FrameStyle.FEMININE),
        ProfileFrame("gold", "Realeza dourada", 3, 0xFFD79D30, FrameStyle.MASCULINE),
        ProfileFrame("moon", "Lua e estrelas", 3, 0xFFA453F2, FrameStyle.FEMININE),
        ProfileFrame("royal_dragon", "Dragão imperial", 4, 0xFFC99843, FrameStyle.MASCULINE),
        ProfileFrame("wolf", "Lobo lunar", 4, 0xFF4E91EE, FrameStyle.MASCULINE),
        ProfileFrame("legendary_heart", "Asas lendárias", 4, 0xFFED3EAC, FrameStyle.FEMININE),
        ProfileFrame("sun", "Sol lendário", 4, 0xFFE8B53C, FrameStyle.MASCULINE),
        ProfileFrame("royal_purple", "Coroa lendária", 4, 0xFF9A45F2, FrameStyle.FEMININE),
    )

    private val byId = all.associateBy(ProfileFrame::id)
    fun find(id: String?): ProfileFrame? = byId[id]
    fun levelName(level: Int): String = levelNames[level.coerceIn(1, 4) - 1]
    fun canSelect(id: String?, level: Int): Boolean =
        id == null || (level in 1..4 && find(id)?.minimumLevel?.let { it <= level } == true)

    /** Unknown IDs and out-of-range levels are not rendered as earned frames. */
    fun visibleFrame(selection: ProfileFrameSelection?): ProfileFrame? = selection?.let {
        find(it.selectedFrameId)?.takeIf { frame -> it.benefitsActive && canSelect(frame.id, it.level) }
    }
}

@Serializable
data class ProfileFrameSelection(
    @SerialName("user_id") val userId: String,
    val level: Int = 1,
    @SerialName("selected_frame_id") val selectedFrameId: String? = null,
    val xp: Long = 0,
    @SerialName("next_level_xp") val nextLevelXp: Long? = null,
    @SerialName("benefits_active") val benefitsActive: Boolean = true,
)
