package com.afilishop.app.data

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import java.util.Locale

/** SKUs reais publicados no Google Play para cada código de plano da AfiliShop. */
object PlayBillingSkus {
    /**
     * Produto de assinatura da conta comercial.
     * Crie este mesmo Product ID na Play Console quando a conta de desenvolvedor
     * estiver disponível. Até lá, a consulta retorna ITEM_UNAVAILABLE sem liberar acesso.
     */
    const val COMMERCIAL_MONTHLY = "conta_comercial_monthly"

    private val byPlanCode = mapOf(
        "empreendedor" to "empreendedor_monthly",
        "professional" to "profissional_monthly",
        "profissional" to "profissional_monthly",
        "dominante" to "dominante_monthly",
    )

    val all: List<String> = byPlanCode.values.distinct()

    fun forPlanCode(code: String): String? = byPlanCode[code.lowercase(Locale.ROOT)]
}

class PlayBillingManager(
    context: Context,
    private val onPurchaseToken: (sku: String, purchaseToken: String, acknowledge: () -> Unit) -> Unit
) {
    private val client = BillingClient.newBuilder(context)
        .setListener { result, purchases ->
            if (result.responseCode == BillingResponseCode.OK) {
                deliverPurchases(purchases.orEmpty())
            }
        }
        .enablePendingPurchases()
        .build()

    private val productCache = mutableMapOf<String, ProductDetails>()

    fun connect(onReady: (Boolean) -> Unit = {}) {
        if (client.isReady) {
            restorePurchases()
            onReady(true)
            return
        }
        client.startConnection(object : com.android.billingclient.api.BillingClientStateListener {
            override fun onBillingSetupFinished(result: com.android.billingclient.api.BillingResult) {
                val ready = result.responseCode == BillingResponseCode.OK
                if (ready) restorePurchases()
                onReady(ready)
            }

            override fun onBillingServiceDisconnected() {
                onReady(false)
            }
        })
    }

    private fun restorePurchases() {
        if (!client.isReady) return
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        client.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode == BillingResponseCode.OK) {
                deliverPurchases(purchases)
            }
        }
    }

    private fun deliverPurchases(purchases: List<Purchase>) {
        purchases
            .asSequence()
            .filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
            .forEach { purchase ->
                val acknowledgePurchase = {
                    if (!purchase.isAcknowledged) acknowledge(purchase.purchaseToken)
                }
                purchase.products.forEach { sku ->
                    onPurchaseToken(sku, purchase.purchaseToken, acknowledgePurchase)
                }
            }
    }

    fun querySubscriptions(skus: List<String>, onComplete: (List<ProductDetails>) -> Unit) {
        connect { ready ->
            if (!ready) { onComplete(emptyList()); return@connect }
            val products = skus.map { sku -> QueryProductDetailsParams.Product.newBuilder().setProductId(sku).setProductType(BillingClient.ProductType.SUBS).build() }
            client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(products).build()) { result, details ->
                if (result.responseCode == BillingResponseCode.OK) {
                    details.forEach { productCache[it.productId] = it }
                    onComplete(details)
                } else onComplete(emptyList())
            }
        }
    }

    fun launchSubscription(activity: Activity, sku: String): Int {
        val product = productCache[sku] ?: return BillingResponseCode.ITEM_UNAVAILABLE
        val offer = product.subscriptionOfferDetails?.firstOrNull() ?: return BillingResponseCode.ITEM_UNAVAILABLE
        val params = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(product)
            .setOfferToken(offer.offerToken)
            .build()
        return client.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(params)).build()).responseCode
    }

    private fun acknowledge(purchaseToken: String) {
        client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchaseToken).build()) { }
    }

    fun close() { client.endConnection() }
}
