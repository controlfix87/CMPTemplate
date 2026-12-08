package net.controlfix.cmptemplate.app.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import com.google.android.play.core.integrity.IntegrityDialogRequest
import com.google.android.play.core.integrity.IntegrityManagerFactory
import com.google.android.play.core.integrity.IntegrityTokenRequest
import com.google.android.play.core.integrity.model.IntegrityDialogTypeCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** [PlayStore] on the Play Billing library (9.x). The worker verifies a purchase, then consumes it itself (Play's Developer
 * API), so the same amount can be bought again; the app never calls `consumeAsync` directly. */
class GooglePlayStore(context: Context) : PlayStore {
    override var onChanged: () -> Unit = {}
    override var onFailed: (Int) -> Unit = {}

    private var details: Map<String, ProductDetails> = emptyMap()

    private val client = BillingClient.newBuilder(context.applicationContext)
        .setListener { result, _ ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) onChanged() else onFailed(result.responseCode)
        }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    private suspend fun connected(): Boolean {
        if (client.isReady) return true
        val done = CompletableDeferred<Boolean>()
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                done.complete(result.responseCode == BillingClient.BillingResponseCode.OK)
            }

            override fun onBillingServiceDisconnected() {
                done.complete(false)
            }
        })
        return withTimeoutOrNull(CONNECT_TIMEOUT_MS) { done.await() } == true
    }

    override suspend fun purchase(): PlayPurchase = runCatching {
        if (!connected()) return PlayPurchase.Unknown
        val result = client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build())
        if (result.billingResult.responseCode != BillingClient.BillingResponseCode.OK) return PlayPurchase.Unknown
        val mine = result.purchasesList.filter { p -> p.products.any { it in Entitlements.PRODUCTS } }
        val first = mine.firstOrNull { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        when {
            first != null -> PlayPurchase.Purchased(
                first.purchaseToken,
                first.originalJson,
                first.signature,
                first.products.first { it in Entitlements.PRODUCTS },
            )
            mine.any { it.purchaseState == Purchase.PurchaseState.PENDING } -> PlayPurchase.Pending
            else -> PlayPurchase.None
        }
    }.getOrDefault(PlayPurchase.Unknown)

    override suspend fun prices(): Map<String, String> = runCatching {
        if (!connected()) return emptyMap()
        val products = Entitlements.PRODUCTS.map {
            QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(BillingClient.ProductType.INAPP).build()
        }
        val result = client.queryProductDetails(QueryProductDetailsParams.newBuilder().setProductList(products).build())
        if (result.billingResult.responseCode != BillingClient.BillingResponseCode.OK) return emptyMap()
        val found = result.productDetailsList.orEmpty().filter { it.productId in Entitlements.PRODUCTS }
        details = found.associateBy { it.productId }
        found.mapNotNull { d -> d.oneTimePurchaseOfferDetails?.formattedPrice?.let { d.productId to it } }.toMap()
    }.getOrDefault(emptyMap())

    override suspend fun buy(activity: Activity, productId: String): Int {
        val product = details[productId] ?: run {
            prices()
            details[productId]
        } ?: return if (client.isReady) BillingClient.BillingResponseCode.ITEM_UNAVAILABLE else BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(product).build()))
            .build()
        return runCatching { client.launchBillingFlow(activity, params).responseCode }.getOrDefault(BillingClient.BillingResponseCode.ERROR)
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 8_000L
    }
}

/** A classic Play Integrity request bound to the server's challenge (rare: at purchase and once a day for payers). */
class GoogleIntegrity(context: Context) : Integrity {
    private val app = context.applicationContext

    override suspend fun token(challenge: String): String? = runCatching {
        withTimeoutOrNull(20_000) {
            IntegrityManagerFactory.create(app).requestIntegrityToken(IntegrityTokenRequest.builder().setNonce(challenge).build()).await().token()
        }
    }.getOrNull()

    /**
     * Play's own `GET_LICENSED` remediation dialog for the genuine-install gate (an unlicensed or
     * unrecognised copy): shown over [activity] when Play can offer it. [onUnavailable] is called
     * when it cannot (older Play Store, no Play, or any other failure) so the caller can fall back
     * to opening the store listing itself.
     */
    fun showLicensedDialog(activity: Activity, onUnavailable: () -> Unit) {
        runCatching {
            IntegrityManagerFactory.create(app).showDialog(
                IntegrityDialogRequest.builder().setActivity(activity).setTypeCode(IntegrityDialogTypeCode.GET_LICENSED).build(),
            ).addOnFailureListener { onUnavailable() }
        }.onFailure { onUnavailable() }
    }
}
