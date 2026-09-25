package com.afilishop.app.data

import com.afilishop.app.model.NotificationItem
import com.afilishop.app.model.Product
import com.afilishop.app.model.Profile
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabasePayloadCompatibilityTest {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        coerceInputValues = true
    }

    @Test
    fun nullableSupabaseColumnsDoNotEraseProductList() {
        val payload = """
            [
              {
                "id":"p1",
                "title":"Produto",
                "price":10.0,
                "currency":"BRL",
                "free_shipping":null,
                "images":null,
                "priority_tier":0
              }
            ]
        """.trimIndent()

        val products = json.decodeFromString<List<Product>>(payload)

        assertTrue(products.size == 1)
        assertFalse(products.first().freeShipping)
        assertTrue(products.first().images.isEmpty())
    }

    @Test
    fun nullablePrivateProfileFlagsUseSafeDefaults() {
        val payload = """
            [
              {
                "id":"u1",
                "display_name":"Usuário",
                "avatar_url":"https://example.com/avatar.jpg",
                "is_admin":null
              }
            ]
        """.trimIndent()

        val profiles = json.decodeFromString<List<Profile>>(payload)

        assertTrue(profiles.size == 1)
        assertFalse(profiles.first().isAdmin)
    }

    @Test
    fun nullableNotificationFlagsDoNotEraseNotifications() {
        val payload = """
            [
              {
                "id":"n1",
                "title":"Aviso",
                "is_system_protected":null,
                "count":1
              }
            ]
        """.trimIndent()

        val notifications = json.decodeFromString<List<NotificationItem>>(payload)

        assertTrue(notifications.size == 1)
        assertFalse(notifications.first().isSystemProtected)
    }
}
