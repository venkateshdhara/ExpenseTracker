package com.rupeeorbit.app.billing

import android.app.Activity
import android.content.Context
import android.util.Log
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
import com.google.android.gms.auth.blockstore.Blockstore
import com.google.android.gms.auth.blockstore.RetrieveBytesRequest
import com.google.android.gms.auth.blockstore.StoreBytesData
import com.rupeeorbit.app.data.RupeeOrbitDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Central subscription & VIP free-forever configuration for RupeeOrbit.
 *
 * Google Play Console setup checklist:
 *  1. Monetize -> Subscriptions -> Create subscription with Product ID: "rupeeorbit_pro"
 *  2. Add Base Plan 1: ID "monthly-89"  -> ₹89 / month  (optional 7-day free trial offer)
 *  3. Add Base Plan 2: ID "yearly-299"  -> ₹299 / year  (optional 7-day free trial offer)
 *  4. Activate both base plans.
 *
 * To grant any Gmail account permanent free access (never locked), add it to FREE_FOREVER_EMAILS below.
 */
object SubscriptionConfig {
    const val PRODUCT_ID_PRO = "rupeeorbit_pro"
    const val BASE_PLAN_MONTHLY = "monthly-89"
    const val BASE_PLAN_YEARLY = "yearly-299"
    const val TRIAL_DURATION_DAYS = 7L

    const val FALLBACK_MONTHLY_PRICE = "₹89"
    const val FALLBACK_YEARLY_PRICE = "₹299"

    // Gmail accounts granted permanent Lifetime Free access (case-insensitive)
    val FREE_FOREVER_EMAILS: Set<String> = setOf(
        "venkateshvnk25@gmail.com"
    )

    fun isFreeForeverAccount(email: String): Boolean {
        val normalized = email.trim().lowercase()
        return normalized.isNotBlank() && FREE_FOREVER_EMAILS.any { it.equals(normalized, ignoreCase = true) }
    }
}

enum class SubscriptionPlanOption(
    val basePlanId: String,
    val title: String,
    val periodLabel: String,
    val fallbackPrice: String,
    val caption: String,
    val badge: String?
) {
    YEARLY(
        basePlanId = SubscriptionConfig.BASE_PLAN_YEARLY,
        title = "Yearly Pro",
        periodLabel = "/ year",
        fallbackPrice = SubscriptionConfig.FALLBACK_YEARLY_PRICE,
        caption = "Just ₹25/month • Billed annually",
        badge = "BEST VALUE • SAVE 72%"
    ),
    MONTHLY(
        basePlanId = SubscriptionConfig.BASE_PLAN_MONTHLY,
        title = "Monthly Pro",
        periodLabel = "/ month",
        fallbackPrice = SubscriptionConfig.FALLBACK_MONTHLY_PRICE,
        caption = "Flexible monthly plan • Cancel anytime",
        badge = null
    )
}

sealed class SubscriptionAccessState {
    data object LifetimeFree : SubscriptionAccessState()
    data class ActiveSubscription(val planLabel: String) : SubscriptionAccessState()
    data class TrialActive(val daysLeft: Int, val hoursLeft: Int) : SubscriptionAccessState()
    data object LockedTrialExpired : SubscriptionAccessState()

    val isAppLocked: Boolean get() = this is LockedTrialExpired
}

data class SubscriptionUiState(
    val access: SubscriptionAccessState = SubscriptionAccessState.TrialActive(7, 168),
    val monthlyPrice: String = SubscriptionConfig.FALLBACK_MONTHLY_PRICE,
    val yearlyPrice: String = SubscriptionConfig.FALLBACK_YEARLY_PRICE,
    val isBillingReady: Boolean = false,
    val isPurchaseInProgress: Boolean = false,
    val statusMessage: String? = null
)

class SubscriptionManager private constructor(private val appContext: Context) : PurchasesUpdatedListener {
    companion object {
        private const val TAG = "RupeeOrbitBilling"
        private const val KEY_TRIAL_START = "subscription_trial_start_ms"
        private const val KEY_MAX_SEEN_WALL = "subscription_max_seen_wall_ms"
        private const val KEY_ACTIVE_SUB = "subscription_active_cached"
        private const val KEY_ACTIVE_PLAN = "subscription_active_plan"
        private const val PREFS_TRIAL_ANCHOR = "rupeeorbit_trial_anchor"
        private const val BLOCKSTORE_TRIAL_KEY = "com.rupeeorbit.app.trial_anchor_v1"
        private const val ANCHOR_HMAC_SECRET = "RupeeOrbit::TrialAnchor::v1::2026"
        private const val MIN_VALID_EPOCH_MS = 1_700_000_000_000L

        @Volatile
        private var INSTANCE: SubscriptionManager? = null

        fun getInstance(context: Context): SubscriptionManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SubscriptionManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val db = RupeeOrbitDatabase(appContext)
    private val anchorPrefs = appContext.getSharedPreferences(PREFS_TRIAL_ANCHOR, Context.MODE_PRIVATE)
    private val blockstoreClient = Blockstore.getClient(appContext)
    private var currentEmail: String = db.getSetting("google_email", "")
    private var proProductDetails: ProductDetails? = null
    private val offerTokensByBasePlan = mutableMapOf<String, String>()

    private val _uiState = MutableStateFlow(SubscriptionUiState())
    val uiState: StateFlow<SubscriptionUiState> = _uiState.asStateFlow()

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()
        )
        .enableAutoServiceReconnection()
        .build()

    init {
        ensureTrialStartRecorded()
        advanceAndGetEffectiveNow()
        recomputeAccessState()
        syncTrialAnchorWithBlockStore()
        connectAndSync()
    }

    fun onGoogleEmailChanged(email: String) {
        currentEmail = email.trim()
        recomputeAccessState()
        if (billingClient.isReady) {
            queryActiveSubscriptions()
        } else {
            connectAndSync()
        }
    }

    fun clearStatusMessage() {
        _uiState.value = _uiState.value.copy(statusMessage = null)
    }

    fun connectAndSync() {
        syncTrialAnchorWithBlockStore()
        if (billingClient.isReady) {
            queryProductOffers()
            queryActiveSubscriptions()
            return
        }
        runCatching {
            billingClient.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        _uiState.value = _uiState.value.copy(isBillingReady = true)
                        queryProductOffers()
                        queryActiveSubscriptions()
                    } else {
                        Log.w(TAG, "Billing setup returned ${result.responseCode}: ${result.debugMessage}")
                        _uiState.value = _uiState.value.copy(isBillingReady = false)
                        recomputeAccessState()
                    }
                }

                override fun onBillingServiceDisconnected() {
                    _uiState.value = _uiState.value.copy(isBillingReady = false)
                }
            })
        }.onFailure {
            Log.w(TAG, "Could not start BillingClient: ${it.message}")
        }
    }

    fun restorePurchases() {
        _uiState.value = _uiState.value.copy(statusMessage = "Checking Google Play subscriptions...")
        if (!billingClient.isReady) {
            connectAndSync()
            return
        }
        queryActiveSubscriptions(showUserFeedback = true)
    }

    fun launchSubscriptionFlow(activity: Activity, plan: SubscriptionPlanOption) {
        if (!billingClient.isReady) {
            connectAndSync()
            _uiState.value = _uiState.value.copy(
                statusMessage = "Connecting to Google Play Store... please try again in a moment."
            )
            return
        }
        val details = proProductDetails
        val offerToken = offerTokensByBasePlan[plan.basePlanId]
        if (details == null || offerToken.isNullOrBlank()) {
            queryProductOffers()
            _uiState.value = _uiState.value.copy(
                statusMessage = "Plan '${plan.basePlanId}' is not active in Play Console yet. Activate '${SubscriptionConfig.PRODUCT_ID_PRO}' (${plan.basePlanId}) in Google Play Console."
            )
            return
        }

        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .setOfferToken(offerToken)
            .build()
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .build()

        _uiState.value = _uiState.value.copy(isPurchaseInProgress = true, statusMessage = null)
        val result = billingClient.launchBillingFlow(activity, flowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _uiState.value = _uiState.value.copy(
                isPurchaseInProgress = false,
                statusMessage = "Could not open Google Play checkout: ${result.debugMessage}"
            )
        }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        _uiState.value = _uiState.value.copy(isPurchaseInProgress = false)
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val list = purchases.orEmpty()
                handlePurchases(list, showUserFeedback = true)
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _uiState.value = _uiState.value.copy(statusMessage = "Subscription checkout cancelled.")
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                queryActiveSubscriptions(showUserFeedback = true)
            }
            else -> {
                _uiState.value = _uiState.value.copy(
                    statusMessage = "Google Play billing error (${billingResult.responseCode}): ${billingResult.debugMessage}"
                )
            }
        }
    }

    private fun queryProductOffers() {
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(SubscriptionConfig.PRODUCT_ID_PRO)
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(listOf(product))
            .build()

        billingClient.queryProductDetailsAsync(params) { result, queryResult ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                Log.w(TAG, "queryProductDetails failed: ${result.responseCode} ${result.debugMessage}")
                return@queryProductDetailsAsync
            }
            if (queryResult.unfetchedProductList.isNotEmpty()) {
                Log.w(TAG, "Unfetched products: ${queryResult.unfetchedProductList.joinToString { "${it.productId}(${it.statusCode})" }}")
            }
            val detailsList = queryResult.productDetailsList
            val details = detailsList.firstOrNull { it.productId == SubscriptionConfig.PRODUCT_ID_PRO } ?: return@queryProductDetailsAsync
            proProductDetails = details
            offerTokensByBasePlan.clear()

            var monthlyFormatted = SubscriptionConfig.FALLBACK_MONTHLY_PRICE
            var yearlyFormatted = SubscriptionConfig.FALLBACK_YEARLY_PRICE

            val offers = details.subscriptionOfferDetails.orEmpty()
            for (plan in SubscriptionPlanOption.entries) {
                val matchingOffers = offers.filter { it.basePlanId == plan.basePlanId }
                // Prefer an eligible promotional / free-trial offer if present; otherwise use the base plan offer
                val chosenOffer = matchingOffers.firstOrNull { !it.offerId.isNullOrBlank() }
                    ?: matchingOffers.firstOrNull()
                    ?: continue
                offerTokensByBasePlan[plan.basePlanId] = chosenOffer.offerToken

                // Extract recurring paid phase price (skip ₹0 trial phase for clear recurring price display)
                val paidPhase = chosenOffer.pricingPhases.pricingPhaseList
                    .lastOrNull { it.priceAmountMicros > 0L }
                    ?: chosenOffer.pricingPhases.pricingPhaseList.lastOrNull()
                val formatted = paidPhase?.formattedPrice
                if (!formatted.isNullOrBlank()) {
                    if (plan == SubscriptionPlanOption.MONTHLY) monthlyFormatted = formatted
                    if (plan == SubscriptionPlanOption.YEARLY) yearlyFormatted = formatted
                }
            }

            _uiState.value = _uiState.value.copy(
                monthlyPrice = monthlyFormatted,
                yearlyPrice = yearlyFormatted
            )
        }
    }

    private fun queryActiveSubscriptions(showUserFeedback: Boolean = false) {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        billingClient.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                if (showUserFeedback) {
                    _uiState.value = _uiState.value.copy(
                        statusMessage = "Could not verify Play subscription (${result.responseCode})."
                    )
                }
                return@queryPurchasesAsync
            }
            handlePurchases(purchases, showUserFeedback = showUserFeedback)
        }
    }

    private fun handlePurchases(purchases: List<Purchase>, showUserFeedback: Boolean) {
        val activePurchase = purchases.firstOrNull { p ->
            p.purchaseState == Purchase.PurchaseState.PURCHASED &&
                p.products.contains(SubscriptionConfig.PRODUCT_ID_PRO)
        }
        if (activePurchase != null) {
            if (!activePurchase.isAcknowledged) {
                val ackParams = AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(activePurchase.purchaseToken)
                    .build()
                billingClient.acknowledgePurchase(ackParams) { ackRes ->
                    Log.d(TAG, "Acknowledge purchase result: ${ackRes.responseCode}")
                }
            }
            db.putSetting(KEY_ACTIVE_SUB, "true")
            db.putSetting(KEY_ACTIVE_PLAN, "RupeeOrbit Pro")
            recomputeAccessState()
            if (showUserFeedback) {
                _uiState.value = _uiState.value.copy(statusMessage = "RupeeOrbit Pro subscription is active!")
            }
        } else {
            db.putSetting(KEY_ACTIVE_SUB, "false")
            recomputeAccessState()
            if (showUserFeedback) {
                val msg = if (SubscriptionConfig.isFreeForeverAccount(currentEmail)) {
                    "Your account ($currentEmail) already has Lifetime Free access!"
                } else {
                    "No active Google Play subscription found for this account."
                }
                _uiState.value = _uiState.value.copy(statusMessage = msg)
            }
        }
    }

    private fun ensureTrialStartRecorded(): Long {
        val now = System.currentTimeMillis()
        val savedDb = db.getSetting(KEY_TRIAL_START, "").toLongOrNull()?.takeIf { it >= MIN_VALID_EPOCH_MS }
        val savedPrefs = anchorPrefs.getLong(KEY_TRIAL_START, 0L).takeIf { it >= MIN_VALID_EPOCH_MS }
        val installTime = runCatching {
            appContext.packageManager.getPackageInfo(appContext.packageName, 0).firstInstallTime
        }.getOrNull()?.takeIf { it >= MIN_VALID_EPOCH_MS }

        val effectiveStart = listOfNotNull(savedDb, savedPrefs, installTime).minOrNull() ?: now
        persistLocalTrialStart(effectiveStart)
        return effectiveStart
    }

    private fun persistLocalTrialStart(startMs: Long) {
        if (startMs < MIN_VALID_EPOCH_MS) return
        val existingDb = db.getSetting(KEY_TRIAL_START, "").toLongOrNull()
        if (existingDb == null || existingDb <= 0L || startMs < existingDb) {
            db.putSetting(KEY_TRIAL_START, startMs.toString())
        }
        val existingPrefs = anchorPrefs.getLong(KEY_TRIAL_START, 0L)
        if (existingPrefs <= 0L || startMs < existingPrefs) {
            anchorPrefs.edit().putLong(KEY_TRIAL_START, startMs).apply()
        }
    }

    /**
     * Monotonic wall-clock guard: prevents extending the 7-day trial by rolling back the device clock.
     */
    private fun advanceAndGetEffectiveNow(): Long {
        val wallNow = System.currentTimeMillis()
        val maxDb = db.getSetting(KEY_MAX_SEEN_WALL, "").toLongOrNull() ?: 0L
        val maxPrefs = anchorPrefs.getLong(KEY_MAX_SEEN_WALL, 0L)
        val effectiveNow = maxOf(wallNow, maxDb, maxPrefs)
        persistLocalMaxSeenWall(effectiveNow)
        return effectiveNow
    }

    private fun persistLocalMaxSeenWall(maxWallMs: Long) {
        if (maxWallMs < MIN_VALID_EPOCH_MS) return
        val existingDb = db.getSetting(KEY_MAX_SEEN_WALL, "").toLongOrNull() ?: 0L
        if (maxWallMs > existingDb) {
            db.putSetting(KEY_MAX_SEEN_WALL, maxWallMs.toString())
        }
        val existingPrefs = anchorPrefs.getLong(KEY_MAX_SEEN_WALL, 0L)
        if (maxWallMs > existingPrefs) {
            anchorPrefs.edit().putLong(KEY_MAX_SEEN_WALL, maxWallMs).apply()
        }
    }

    /**
     * Syncs the earliest trial start timestamp and highest observed clock with Google Play Services
     * Block Store (stored outside the app's sandbox, surviving Clear Cache, Clear Storage, and
     * Uninstall + Reinstall for both Play Store builds and direct sideloaded release APKs).
     */
    private fun syncTrialAnchorWithBlockStore() {
        runCatching {
            val request = RetrieveBytesRequest.Builder()
                .setKeys(listOf(BLOCKSTORE_TRIAL_KEY))
                .build()
            blockstoreClient.retrieveBytes(request)
                .addOnSuccessListener { response ->
                    val localStart = ensureTrialStartRecorded()
                    val localMaxWall = advanceAndGetEffectiveNow()
                    val cloudPayload = response.blockstoreDataMap[BLOCKSTORE_TRIAL_KEY]
                        ?.bytes
                        ?.toString(Charsets.UTF_8)
                    val parsed = cloudPayload?.let { decodeSignedAnchor(it) }

                    val mergedStart = if (parsed != null && parsed.first >= MIN_VALID_EPOCH_MS) {
                        minOf(localStart, parsed.first)
                    } else {
                        localStart
                    }
                    val mergedMaxWall = if (parsed != null && parsed.second >= MIN_VALID_EPOCH_MS) {
                        maxOf(localMaxWall, parsed.second)
                    } else {
                        localMaxWall
                    }

                    persistLocalTrialStart(mergedStart)
                    persistLocalMaxSeenWall(mergedMaxWall)
                    recomputeAccessState()

                    // Push back to Block Store if cloud had no anchor yet or local has earlier start / newer clock
                    val needsWrite = parsed == null ||
                        mergedStart < parsed.first ||
                        mergedMaxWall > parsed.second + TimeUnit.MINUTES.toMillis(30)
                    if (needsWrite) {
                        writeTrialAnchorToBlockStore(mergedStart, mergedMaxWall)
                    }
                }
                .addOnFailureListener { e ->
                    Log.w(TAG, "Block Store retrieve skipped: ${e.message}")
                    val localStart = ensureTrialStartRecorded()
                    val localMaxWall = advanceAndGetEffectiveNow()
                    writeTrialAnchorToBlockStore(localStart, localMaxWall)
                }
        }.onFailure { e ->
            Log.w(TAG, "Block Store unavailable on device: ${e.message}")
        }
    }

    private fun writeTrialAnchorToBlockStore(trialStartMs: Long, maxWallMs: Long) {
        runCatching {
            val payload = encodeSignedAnchor(trialStartMs, maxWallMs).toByteArray(Charsets.UTF_8)
            val storeData = StoreBytesData.Builder()
                .setKey(BLOCKSTORE_TRIAL_KEY)
                .setBytes(payload)
                .setShouldBackupToCloud(true)
                .build()
            blockstoreClient.storeBytes(storeData)
                .addOnFailureListener { e ->
                    Log.w(TAG, "Block Store write failed: ${e.message}")
                }
        }
    }

    private fun encodeSignedAnchor(trialStartMs: Long, maxWallMs: Long): String {
        val body = "$trialStartMs|$maxWallMs"
        val sig = hmacSha256Hex(body)
        return "$body|$sig"
    }

    private fun decodeSignedAnchor(raw: String): Pair<Long, Long>? {
        val parts = raw.trim().split("|")
        if (parts.size != 3) return null
        val startMs = parts[0].toLongOrNull() ?: return null
        val maxWallMs = parts[1].toLongOrNull() ?: return null
        val expectedSig = hmacSha256Hex("${parts[0]}|${parts[1]}")
        if (!expectedSig.equals(parts[2], ignoreCase = true)) return null
        return startMs to maxWallMs
    }

    private fun hmacSha256Hex(message: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(ANCHOR_HMAC_SECRET.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(message.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    fun recomputeAccessState() {
        val email = currentEmail.ifBlank { db.getSetting("google_email", "") }
        val access = when {
            SubscriptionConfig.isFreeForeverAccount(email) -> SubscriptionAccessState.LifetimeFree
            db.getSetting(KEY_ACTIVE_SUB, "false") == "true" -> {
                val planName = db.getSetting(KEY_ACTIVE_PLAN, "RupeeOrbit Pro")
                SubscriptionAccessState.ActiveSubscription(planName)
            }
            else -> {
                val trialStart = ensureTrialStartRecorded()
                val effectiveNow = advanceAndGetEffectiveNow()
                val trialEnd = trialStart + TimeUnit.DAYS.toMillis(SubscriptionConfig.TRIAL_DURATION_DAYS)
                val remainingMs = trialEnd - effectiveNow
                if (remainingMs > 0L) {
                    val hoursLeft = TimeUnit.MILLISECONDS.toHours(remainingMs).toInt().coerceAtLeast(1)
                    val daysLeft = ((hoursLeft + 23) / 24).coerceIn(1, SubscriptionConfig.TRIAL_DURATION_DAYS.toInt())
                    SubscriptionAccessState.TrialActive(daysLeft = daysLeft, hoursLeft = hoursLeft)
                } else {
                    SubscriptionAccessState.LockedTrialExpired
                }
            }
        }
        _uiState.value = _uiState.value.copy(access = access)
    }
}
