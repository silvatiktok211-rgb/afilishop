package com.afilishop.app.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime

class ProfileSocialTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test fun readsSnakeCaseRpcStateWithoutTruncatingCounts() {
        val result = json.decodeFromString<ProfileSocialState>("""{
            "likes_count":3000000000,"liked_by_me":true,
            "history_enabled":true,"can_like":false,"future_field":"safe"
        }""")
        assertEquals(3000000000L, result.likesCount)
        assertTrue(result.likedByMe)
        assertTrue(result.historyEnabled)
        assertFalse(result.canLike)
    }

    @Test fun nullableProfileFieldsAndPostgresTimestampRemainUsable() {
        val visitor = json.decodeFromString<ProfileVisitor>("""{
            "user_id":"a","display_name":null,"avatar_url":null,
            "last_visited_at":"2026-10-10T02:30:45.123456+00:00"
        }""")
        assertEquals(null, visitor.displayName)
        assertEquals(null, visitor.avatarUrl)
        assertEquals(123456000, OffsetDateTime.parse(visitor.lastVisitedAt).nano)
        val encoded = json.encodeToString(ProfileVisitor.serializer(), visitor)
        assertEquals(visitor, json.decodeFromString<ProfileVisitor>(encoded))
    }
}
