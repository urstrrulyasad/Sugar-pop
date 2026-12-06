package com.example.monetization

import android.app.Activity
import android.content.Context
import android.os.Build
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.example.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BillingUiState(
    val isSubscribed: Boolean = false,
    val formattedPrice: String = "₹50 / month",
    val storeAvailable: Boolean = false,
    val isLoading: Boolean = false,
    val statusMessage: String? = null
)

class PlayBillingManager(
    context: Context,
    private val scope: CoroutineScope,
    private val onSubscriptionChanged: (Boolean) -> Unit
) {
    private val appContext = context.applicationContext
    private val isRobolectric = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)

    private val _state = MutableStateFlow(BillingUiState())
    val state: StateFlow<BillingUiState> = _state.asStateFlow()

    @Volatile
    private var subscriptionProductDetails: ProductDetails? = null
    @Volatile
    private var selectedOfferToken: String? = null

    private val purchasesUpdatedListener = PurchasesUpdatedListener { billingResult, purchases ->
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                if (purchases != null) {
                    processPurchases(purchases, userTriggered = true)
                }
            }

            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _state.update { it.copy(isLoading = false, statusMessage = "Subscription cancelled.") }
            }

            else -> {
                _state.update {
                    it.copy(
                        isLoading = false,
                        statusMessage = "Play Billing returned: ${billingResult.debugMessage.ifBlank { "Error ${billingResult.responseCode}" }}"
                    )
                }
            }
        }
    }

    private val billingClient: BillingClient? = if (isRobolectric || !BuildConfig.MONETIZATION_ENABLED) {
        null
    } else {
        runCatching {
            BillingClient.newBuilder(appContext)
                .setListener(purchasesUpdatedListener)
                .enablePendingPurchases(
                    PendingPurchasesParams.newBuilder()
                        .enableOneTimeProducts()
                        .build()
                )
                .enableAutoServiceReconnection()
                .build()
        }.getOrNull()
    }

    fun start() {
        if (!BuildConfig.MONETIZATION_ENABLED) return
        val client = billingClient ?: return
        _state.update { it.copy(isLoading = true) }
        runCatching {
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(billingResult: BillingResult) {
                    if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                        querySubscriptionProduct()
                        queryActiveSubscriptions(showFeedback = false)
                    } else {
                        _state.update {
                            it.copy(
                                isLoading = false,
                                storeAvailable = false,
                                statusMessage = "Google Play Billing unavailable (${billingResult.debugMessage.ifBlank { "sideloaded build or Play Store offline" }})."
                            )
                        }
                    }
                }

                override fun onBillingServiceDisconnected() {
                    // enableAutoServiceReconnection() handles reconnecting on next call
                }
            })
        }.onFailure {
            _state.update { it.copy(isLoading = false, storeAvailable = false) }
        }
    }

    private fun querySubscriptionProduct() {
        val client = billingClient ?: return
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(BuildConfig.SUBSCRIPTION_PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build()
                )
            )
            .build()

        client.queryProductDetailsAsync(params) { billingResult, queryResult ->
            val details = if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                queryResult.productDetailsList.firstOrNull()
            } else {
                null
            }
            subscriptionProductDetails = details
            val offer = details?.subscriptionOfferDetails?.firstOrNull()
            selectedOfferToken = offer?.offerToken
            val playPrice = offer?.pricingPhases?.pricingPhaseList?.firstOrNull()?.formattedPrice

            _state.update {
                it.copy(
                    isLoading = false,
                    storeAvailable = details != null && offer != null,
                    formattedPrice = playPrice ?: "₹50 / month",
                    statusMessage = if (details == null) {
                        "Product '${BuildConfig.SUBSCRIPTION_PRODUCT_ID}' is ready for Google Play Console setup (set base plan to ₹50/month)."
                    } else {
                        null
                    }
                )
            }
        }
    }

    fun queryActiveSubscriptions(showFeedback: Boolean = true) {
        val client = billingClient ?: return
        if (!client.isReady) {
            if (showFeedback) {
                _state.update {
                    it.copy(statusMessage = "Play Store connection is not active yet. Try again after installing via Play Store.")
                }
            }
            return
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        client.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                processPurchases(purchases, userTriggered = showFeedback)
            } else if (showFeedback) {
                _state.update {
                    it.copy(statusMessage = "Could not verify Play Store purchases (${billingResult.responseCode}).")
                }
            }
        }
    }

    fun launchSubscriptionFlow(activity: Activity?) {
        val client = billingClient
        val details = subscriptionProductDetails
        val offerToken = selectedOfferToken

        if (activity == null || client == null || !client.isReady || details == null || offerToken == null) {
            _state.update {
                it.copy(
                    statusMessage = "Google Play subscription '${BuildConfig.SUBSCRIPTION_PRODUCT_ID}' (₹50/mo) requires an app release linked in Google Play Console."
                )
            }
            return
        }

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .setOfferToken(offerToken)
                        .build()
                )
            )
            .build()

        val result = client.launchBillingFlow(activity, flowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _state.update {
                it.copy(statusMessage = "Unable to open Google Play checkout (${result.debugMessage}).")
            }
        }
    }

    private fun processPurchases(purchases: List<Purchase>, userTriggered: Boolean) {
        val activePurchase = purchases.firstOrNull { purchase ->
            purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
                BuildConfig.SUBSCRIPTION_PRODUCT_ID in purchase.products
        }

        if (activePurchase != null) {
            if (!activePurchase.isAcknowledged) {
                val ackParams = AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(activePurchase.purchaseToken)
                    .build()
                billingClient?.acknowledgePurchase(ackParams) { /* handled */ }
            }
            scope.launch(Dispatchers.Main) {
                onSubscriptionChanged(true)
            }
            _state.update {
                it.copy(
                    isSubscribed = true,
                    isLoading = false,
                    statusMessage = "Ad-Free Pass is active! All hidden vault ads are removed."
                )
            }
        } else {
            scope.launch(Dispatchers.Main) {
                onSubscriptionChanged(false)
            }
            _state.update {
                it.copy(
                    isSubscribed = false,
                    isLoading = false,
                    statusMessage = if (userTriggered) "No active ₹50/mo subscription found on this Google account." else it.statusMessage
                )
            }
        }
    }

    fun setStatusMessage(message: String) {
        _state.update { it.copy(statusMessage = message, isLoading = false) }
    }

    fun destroy() {
        runCatching { billingClient?.endConnection() }
    }
}
