package com.afilishop.app.data

import com.afilishop.app.model.NotificationItem
import com.afilishop.app.model.PremiumProductRow
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class RecoveredContractsTest {
    @Test
    fun `billing aliases resolve to published Play SKUs`() {
        assertEquals("empreendedor_monthly", PlayBillingSkus.forPlanCode("Empreendedor"))
        assertEquals("profissional_monthly", PlayBillingSkus.forPlanCode("professional"))
        assertEquals("profissional_monthly", PlayBillingSkus.forPlanCode("PROFISSIONAL"))
        assertEquals("dominante_monthly", PlayBillingSkus.forPlanCode("dominante"))
        assertEquals("conta_comercial_monthly", PlayBillingSkus.COMMERCIAL_MONTHLY)
        assertNull(PlayBillingSkus.forPlanCode("gratuito"))
    }

    @Test
    fun `premium product keeps affiliate and pricing fields`() {
        val product = PremiumProductRow(
            id = "premium-1",
            title = "Produto Premium",
            currentPrice = 149.9,
            originalPrice = 199.9,
            affiliateLink = "https://mercadolivre.com.br/affiliate",
            thumbnail = "https://cdn.example/item.webp",
        ).toProduct()

        assertEquals("premium-1", product.id)
        assertEquals(149.9, product.price)
        assertEquals(199.9, product.oldPrice)
        assertEquals("https://mercadolivre.com.br/affiliate", product.affiliateUrl)
        assertEquals(3, product.priorityTier)
    }

    @Test
    fun `broadcast notification state is derived without a shared is_read column`() {
        val unread = NotificationItem(id = "broadcast-1", title = "Aviso")
        assertTrue(unread.isBroadcast)
        assertFalse(unread.isRead)

        val read = unread.copy(readAt = "2026-08-24T12:00:00Z")
        assertTrue(read.isRead)
    }
}
