package com.afilishop.app.ui.components

import com.afilishop.app.R

/** Individually generated transparent overlays, decoded by Coil at the displayed size. */
internal data class ProfileFrameAsset(
    val drawable: Int,
    val photoCenterX: Float,
    val photoCenterY: Float,
    val photoFraction: Float,
)

internal val profileFrameAssets = mapOf(
    "heart" to ProfileFrameAsset(R.drawable.profile_frame_heart, 0.5119f, 0.5005f, 0.769f),
    "blue_crown" to ProfileFrameAsset(R.drawable.profile_frame_blue_crown, 0.5001f, 0.5373f, 0.705f),
    "blossom" to ProfileFrameAsset(R.drawable.profile_frame_blossom, 0.5111f, 0.5065f, 0.7595f),
    "stars" to ProfileFrameAsset(R.drawable.profile_frame_stars, 0.4973f, 0.5222f, 0.7904f),
    "cat" to ProfileFrameAsset(R.drawable.profile_frame_cat, 0.4955f, 0.534f, 0.78f),
    "fire" to ProfileFrameAsset(R.drawable.profile_frame_fire, 0.5113f, 0.4982f, 0.6944f),
    "ocean" to ProfileFrameAsset(R.drawable.profile_frame_ocean, 0.5311f, 0.4671f, 0.691f),
    "butterfly" to ProfileFrameAsset(R.drawable.profile_frame_butterfly, 0.5253f, 0.4921f, 0.7272f),
    "forest" to ProfileFrameAsset(R.drawable.profile_frame_forest, 0.5077f, 0.5132f, 0.7291f),
    "neon" to ProfileFrameAsset(R.drawable.profile_frame_neon, 0.4997f, 0.5378f, 0.7214f),
    "dragon" to ProfileFrameAsset(R.drawable.profile_frame_dragon, 0.5045f, 0.5299f, 0.6703f),
    "ice" to ProfileFrameAsset(R.drawable.profile_frame_ice, 0.5005f, 0.5288f, 0.6557f),
    "angel" to ProfileFrameAsset(R.drawable.profile_frame_angel, 0.4993f, 0.5438f, 0.6762f),
    "gold" to ProfileFrameAsset(R.drawable.profile_frame_gold, 0.4996f, 0.5384f, 0.7227f),
    "moon" to ProfileFrameAsset(R.drawable.profile_frame_moon, 0.5038f, 0.5219f, 0.6996f),
    "royal_dragon" to ProfileFrameAsset(R.drawable.profile_frame_royal_dragon, 0.4838f, 0.5261f, 0.6533f),
    "wolf" to ProfileFrameAsset(R.drawable.profile_frame_wolf, 0.5026f, 0.5025f, 0.6732f),
    "legendary_heart" to ProfileFrameAsset(R.drawable.profile_frame_legendary_heart, 0.5001f, 0.4973f, 0.633f),
    "sun" to ProfileFrameAsset(R.drawable.profile_frame_sun, 0.4998f, 0.5275f, 0.6623f),
    "royal_purple" to ProfileFrameAsset(R.drawable.profile_frame_royal_purple, 0.5001f, 0.5242f, 0.6363f),
)

/** Space for the largest ornament while keeping the feed photo diameter unchanged. */
internal val minimumProfileFramePhotoFraction = profileFrameAssets.values.minOf { it.photoFraction }
