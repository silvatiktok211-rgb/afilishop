package com.afilishop.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CreatorVideoQualityAnalytics(
    @SerialName("video_id") val videoId: String,
    val sessions: Long = 0,
    @SerialName("watch_time_ms") val watchTimeMs: Long = 0,
    @SerialName("average_watch_time_ms") val averageWatchTimeMs: Double = 0.0,
    @SerialName("average_completion_rate") val averageCompletionRate: Double = 0.0,
    val completions: Long = 0,
    @SerialName("replay_sessions") val replaySessions: Long = 0,
    @SerialName("replay_count") val replayCount: Long = 0,
    @SerialName("quick_skips") val quickSkips: Long = 0,
)
