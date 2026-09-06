package com.afilishop.app.data

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams

/**
 * Compra consumível do destaque patrocinado. A compra nunca concede campanha
 * localmente: o token é enviado ao backend, que consulta a Google Play Developer
 * API e só então ativa a campanha.
 */
class SponsoredBillingManager(
    context: Context,
    private val onVerifiedPurchaseRequired: (
        campaignId: String,
        productId: String,
        purchaseToken: String,
    ) -> Unit,
    private val onPendingPurchase: () -> Unit = {},
) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "afilishop_sponsored_billing",
        Context.MODE_PRIVATE,
    )
    private val productCache = mutableMapOf<String, ProductDetails>()
    private val client = BillingClient.newBuilder(context.applicationContext)
        .setListener { result, purchases ->
            if (result.responseCode == BillingResponseCode.OK) process(purchases.orEmpty())
        }
        .enablePendingPurchases()
        .build()

    fun connect(onReady: (Boolean) -> Unit = {}) {
        if (client.isReady) {
            restorePendingPurchase()
            onReady(true)
            return
        }
        client.startConnection(object : com.android.billingclient.api.BillingClientStateListener {
            override fun onBillingSetupFinished(result: com.android.billingclient.api.BillingResult) {
                val ready = result.responseCode == BillingResponseCode.OK
                if (ready) restorePendingPurchase()
                onReady(ready)
            }

            override fun onBillingServiceDisconnected() = Unit
        })
    }

    fun queryProducts(productIds: List<String>, onComplete: (List<ProductDetails>) -> Unit) {
        connect { ready ->
            if (!ready || productIds.isEmpty()) {
                onComplete(emptyList())
                return@connect
            }
            val products = productIds.distinct().map { productId ->
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(productId)
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build()
            }
            client.queryProductDetailsAsync(
                QueryProductDetailsParams.newBuilder().setProductList(products).build(),
            ) { result, details ->
                if (result.responseCode == BillingResponseCode.OK) {
                    details.forEach { productCache[it.productId] = it }
                    onComplete(details)
                } else {
                    onComplete(emptyList())
                }
            }
        }
    }

    fun launch(
        activity: Activity,
        campaignId: String,
        userId: String,
        productId: String,
    ): Int {
        val details = productCache[productId] ?: return BillingResponseCode.ITEM_UNAVAILABLE
        preferences.edit()
            .putString(KEY_CAMPAIGN_ID, campaignId)
            .putString(KEY_PRODUCT_ID, productId)
            .apply()
        val detailsParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .build()
        val flow = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(detailsParams))
            .setObfuscatedAccountId(userId.take(64))
            .setObfuscatedProfileId(campaignId.take(64))
            .build()
        val code = client.launchBillingFlow(activity, flow).responseCode
        if (code == BillingResponseCode.ITEM_ALREADY_OWNED) restorePendingPurchase()
        return code
    }

    private fun restorePendingPurchase() {
        client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .build(),
        ) { result, purchases ->
            if (result.responseCode == BillingResponseCode.OK) process(purchases)
        }
    }

    private fun process(purchases: List<Purchase>) {
        val campaignId = preferences.getString(KEY_CAMPAIGN_ID, null) ?: return
        val expectedProductId = preferences.getString(KEY_PRODUCT_ID, null) ?: return
        purchases.forEach { purchase ->
            val productId = purchase.products.firstOrNull { it == expectedProductId } ?: return@forEach
            when (purchase.purchaseState) {
                Purchase.PurchaseState.PURCHASED -> onVerifiedPurchaseRequired(
                    campaignId,
                    productId,
                    purchase.purchaseToken,
                )
                Purchase.PurchaseState.PENDING -> onPendingPurchase()
                else -> Unit
            }
        }
    }

    fun clearPending(campaignId: String) {
        if (preferences.getString(KEY_CAMPAIGN_ID, null) == campaignId) {
            preferences.edit().remove(KEY_CAMPAIGN_ID).remove(KEY_PRODUCT_ID).apply()
        }
    }

    fun close() = client.endConnection()

    private companion object {
        const val KEY_CAMPAIGN_ID = "campaign_id"
        const val KEY_PRODUCT_ID = "product_id"
    }
}
