package com.sudharai.app.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.*
import com.sudharai.app.BuildConfig
import com.sudharai.app.data.local.SessionStore
import com.sudharai.app.data.remote.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class ProPlan(val productId: String, val title: String, val price: String, val details: ProductDetails?, val offerToken: String?)

sealed interface BillingState {
    data object Idle : BillingState
    data object Working : BillingState
    data class Success(val expiresAt: String?) : BillingState
    data class Failed(val message: String) : BillingState
}

/**
 * Google Play Billing for Pro Pass subscriptions.
 * Flow: server /billing/prepare (idempotent pending order) -> Play purchase sheet ->
 * server /billing/verify (validates with Google Play Developer API and acknowledges).
 * The client never grants Pro by itself.
 */
class BillingManager(
    context: Context,
    private val api: ApiService,
    private val session: SessionStore,
) : PurchasesUpdatedListener {

    companion object {
        val PRODUCT_IDS = listOf("pro_monthly_99", "pro_quarterly_249")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val pendingTxn = mutableMapOf<String, String>() // productId -> transactionId
    private val _state = MutableStateFlow<BillingState>(BillingState.Idle)
    val state: StateFlow<BillingState> = _state
    var onEntitlementChanged: (() -> Unit)? = null

    private val client = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    private suspend fun ensureConnected(): Boolean {
        if (client.isReady) return true
        return suspendCancellableCoroutine { cont ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (cont.isActive) cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
                }
                override fun onBillingServiceDisconnected() {}
            })
        }
    }

    suspend fun loadPlans(): List<ProPlan> {
        if (BuildConfig.DEMO_MODE) return listOf(
            ProPlan("pro_monthly_99", "Pro Pass – Monthly (Demo)", "₹99", null, null),
            ProPlan("pro_quarterly_249", "Pro Pass – Quarterly (Demo)", "₹249", null, null),
        )
        if (!ensureConnected()) return emptyList()
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            PRODUCT_IDS.map {
                QueryProductDetailsParams.Product.newBuilder().setProductId(it)
                    .setProductType(BillingClient.ProductType.SUBS).build()
            }
        ).build()
        val res = client.queryProductDetails(params)
        return res.productDetailsList.orEmpty().mapNotNull { pd ->
            val offer = pd.subscriptionOfferDetails?.firstOrNull() ?: return@mapNotNull null
            val price = offer.pricingPhases.pricingPhaseList.lastOrNull()?.formattedPrice ?: ""
            ProPlan(pd.productId, pd.name, price, pd, offer.offerToken)
        }.sortedBy { PRODUCT_IDS.indexOf(it.productId) }
    }

    fun buy(activity: Activity, plan: ProPlan) {
        scope.launch {
            _state.value = BillingState.Working
            if (BuildConfig.DEMO_MODE || plan.details == null) {
                // Simulated purchase: same prepare -> verify calls, no Play sheet, no money.
                apiCall {
                    val prep = api.billingPrepare("demo_${plan.productId}", BillingPrepareRequest(plan.productId))
                    api.billingVerify("demo_verify_${prep.transactionId}", BillingVerifyRequest(prep.transactionId, plan.productId, "demo_token"))
                }.onSuccess { _state.value = BillingState.Success(it.proExpiresAt); onEntitlementChanged?.invoke() }
                 .onFailure { _state.value = BillingState.Failed(it.appError.userMessage) }
                return@launch
            }
            val prep = apiCall {
                // Same key for retries of this tap; new key per new purchase attempt.
                api.billingPrepare("prep_${session.deviceId}_${plan.productId}_${System.currentTimeMillis() / 60000}",
                    BillingPrepareRequest(plan.productId))
            }.getOrElse { _state.value = BillingState.Failed(it.appError.userMessage); return@launch }
            pendingTxn[plan.productId] = prep.transactionId

            val flow = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(plan.details).setOfferToken(plan.offerToken!!).build()
                ))
                .setObfuscatedAccountId(prep.obfuscatedAccountId)
                .setObfuscatedProfileId(prep.transactionId)
                .build()
            val r = client.launchBillingFlow(activity, flow)
            if (r.responseCode != BillingClient.BillingResponseCode.OK) {
                _state.value = BillingState.Failed("Play Billing open nahi hua (${r.responseCode}).")
            }
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> purchases?.forEach { scope.launch { verify(it) } }
            BillingClient.BillingResponseCode.USER_CANCELED -> _state.value = BillingState.Idle
            else -> _state.value = BillingState.Failed("Payment complete nahi hua (${result.responseCode}).")
        }
    }

    private suspend fun verify(p: Purchase) {
        if (p.purchaseState != Purchase.PurchaseState.PURCHASED) {
            _state.value = BillingState.Failed("Payment pending hai. Complete hote hi Pro activate ho jayega.")
            return
        }
        val productId = p.products.firstOrNull() ?: return
        val txn = p.accountIdentifiers?.obfuscatedProfileId ?: pendingTxn[productId] ?: ""
        apiCall {
            api.billingVerify(
                key = "verify_${p.purchaseToken.takeLast(32)}",
                body = BillingVerifyRequest(txn, productId, p.purchaseToken),
            )
        }.onSuccess {
            _state.value = BillingState.Success(it.proExpiresAt)
            onEntitlementChanged?.invoke()
        }.onFailure {
            _state.value = BillingState.Failed("Verification fail: ${it.appError.userMessage} Payment safe hai, app restart pe dobara verify hoga.")
        }
    }

    /** On app start: re-verify any purchase the server hasn't acknowledged yet (e.g. app killed mid-flow). */
    fun restorePending() {
        scope.launch {
            if (BuildConfig.DEMO_MODE || !session.isLoggedIn() || !ensureConnected()) return@launch
            val res = client.queryPurchasesAsync(
                QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
            )
            res.purchasesList.filter { !it.isAcknowledged && it.purchaseState == Purchase.PurchaseState.PURCHASED }
                .forEach { verify(it) }
        }
    }

    fun resetState() { _state.value = BillingState.Idle }
}
