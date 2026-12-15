package com.example.monetization

import android.app.Activity
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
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
import com.example.data.MonetizationCacheDao
import com.example.data.MonetizationCacheEntity
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Abstraction over Firebase Cloud Functions & Firestore cloud operations so
 * [CloudMonetizationRepository] can be tested deterministically without live network access.
 */
interface CloudMonetizationBackend {
    suspend fun fetchWalletAndEntitlements(uid: String): CloudWalletSnapshot?

    suspend fun verifyPlayPurchase(
        uid: String,
        productId: String,
        purchaseToken: String,
        orderId: String?,
    ): PurchaseOutcome

    suspend fun spendAtomCoresForSkin(
        uid: String,
        skinId: String,
        coreCost: Int,
    ): PurchaseOutcome

    suspend fun fetchRemoteCatalogConfig(currentCatalog: ShopCatalogConfig): ShopCatalogConfig
}

class FirebaseCloudMonetizationBackend(
    private val context: Context,
) : CloudMonetizationBackend {
    private fun isFirebaseReady(): Boolean = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    override suspend fun fetchWalletAndEntitlements(uid: String): CloudWalletSnapshot? {
        if (!isFirebaseReady() || uid.isBlank()) return null
        return runCatching {
            val firestore = FirebaseFirestore.getInstance()
            val walletDoc =
                firestore
                    .collection("users")
                    .document(uid)
                    .collection("monetization")
                    .document("wallet")
                    .get()
                    .await()
            val entitlementsDoc =
                firestore
                    .collection("users")
                    .document(uid)
                    .collection("monetization")
                    .document("entitlements")
                    .get()
                    .await()

            val cores = (walletDoc.getLong("atomCores") ?: 0L).toInt().coerceAtLeast(0)
            val bonusRerolls = (walletDoc.getLong("bonusDraftRerolls") ?: 0L).toInt().coerceAtLeast(0)
            val removeAds = entitlementsDoc.getBoolean("removeAdsOwned") ?: false
            val ownedSkins =
                (entitlementsDoc.get("ownedSkins") as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.toSet()
                    ?: emptySet()
            val displayName =
                FirebaseAuth
                    .getInstance()
                    .currentUser
                    ?.displayName
                    .orEmpty()

            CloudWalletSnapshot(
                uid = uid,
                pilotDisplayName = displayName.ifBlank { "PILOT ACCOUNT" },
                atomCores = cores,
                removeAdsOwned = removeAds,
                ownedSkins = ownedSkins,
                bonusDraftRerolls = bonusRerolls,
                lastSyncedEpochMs = System.currentTimeMillis(),
            )
        }.getOrNull()
    }

    override suspend fun verifyPlayPurchase(
        uid: String,
        productId: String,
        purchaseToken: String,
        orderId: String?,
    ): PurchaseOutcome {
        if (!isFirebaseReady()) {
            return PurchaseOutcome.Failed("Cloud verification service not initialized.")
        }
        return runCatching {
            val payload =
                hashMapOf(
                    "productId" to productId,
                    "purchaseToken" to purchaseToken,
                    "packageName" to context.packageName,
                ).apply {
                    if (!orderId.isNullOrBlank()) put("orderId", orderId)
                }
            val result =
                FirebaseFunctions
                    .getInstance()
                    .getHttpsCallable("verifyPlayPurchase")
                    .call(payload)
                    .await()

            @Suppress("UNCHECKED_CAST")
            val data = result.getData() as? Map<String, Any?> ?: emptyMap()
            val verified = data["verified"] as? Boolean ?: false
            if (!verified) {
                val reason = data["reason"] as? String ?: "Receipt verification rejected."
                PurchaseOutcome.Failed(reason, retryable = false)
            } else {
                val refreshed = fetchWalletAndEntitlements(uid)
                PurchaseOutcome.Verified(
                    productId = productId,
                    message = data["message"] as? String ?: "Purchase verified and synced to cloud.",
                    updatedWallet = refreshed,
                )
            }
        }.getOrElse { error ->
            PurchaseOutcome.Failed(
                reason = error.localizedMessage ?: "Failed to verify purchase with server. Please retry.",
                retryable = true,
            )
        }
    }

    override suspend fun spendAtomCoresForSkin(
        uid: String,
        skinId: String,
        coreCost: Int,
    ): PurchaseOutcome {
        if (!isFirebaseReady()) {
            return PurchaseOutcome.Failed("Cloud verification service not initialized.")
        }
        return runCatching {
            val payload =
                hashMapOf(
                    "skinId" to skinId,
                    "coreCost" to coreCost,
                )
            val result =
                FirebaseFunctions
                    .getInstance()
                    .getHttpsCallable("spendAtomCores")
                    .call(payload)
                    .await()

            @Suppress("UNCHECKED_CAST")
            val data = result.getData() as? Map<String, Any?> ?: emptyMap()
            val verified = data["verified"] as? Boolean ?: false
            if (!verified) {
                PurchaseOutcome.Failed(
                    reason = data["reason"] as? String ?: "Insufficient Atom Cores or skin already owned.",
                    retryable = false,
                )
            } else {
                val refreshed = fetchWalletAndEntitlements(uid)
                PurchaseOutcome.Verified(
                    productId = skinId,
                    message = "Skin unlocked and synced across devices.",
                    updatedWallet = refreshed,
                )
            }
        }.getOrElse { error ->
            PurchaseOutcome.Failed(
                reason = error.localizedMessage ?: "Unable to verify skin purchase. Please retry.",
                retryable = true,
            )
        }
    }

    override suspend fun fetchRemoteCatalogConfig(currentCatalog: ShopCatalogConfig): ShopCatalogConfig {
        if (!isFirebaseReady()) return currentCatalog
        return runCatching {
            val remoteConfig = FirebaseRemoteConfig.getInstance()
            val settings =
                FirebaseRemoteConfigSettings
                    .Builder()
                    .setMinimumFetchIntervalInSeconds(if (BuildConfig.DEBUG) 60L else 3600L)
                    .build()
            remoteConfig.setConfigSettingsAsync(settings).await()
            remoteConfig.fetchAndActivate().await()

            val heroJsonStr = remoteConfig.getString("shop_hero_offer_json")
            val version = remoteConfig.getString("shop_catalog_version").ifBlank { "remote-v1" }
            val updatedHero =
                if (heroJsonStr.isNotBlank()) {
                    val json = JSONObject(heroJsonStr)
                    currentCatalog.heroOffer.copy(
                        productId = json.optString("productId", currentCatalog.heroOffer.productId),
                        badgeText = json.optString("badgeText", currentCatalog.heroOffer.badgeText),
                        title = json.optString("title", currentCatalog.heroOffer.title),
                        description = json.optString("description", currentCatalog.heroOffer.description),
                        originalPriceLabel = json.optString("originalPriceLabel", currentCatalog.heroOffer.originalPriceLabel),
                        displayPrice = json.optString("displayPrice", currentCatalog.heroOffer.displayPrice),
                    )
                } else {
                    currentCatalog.heroOffer
                }
            currentCatalog.copy(heroOffer = updatedHero, remoteConfigVersion = version)
        }.getOrDefault(currentCatalog)
    }
}

/**
 * Server-verified cloud monetization repository backed by Firebase Auth + Credential Manager,
 * App Check, Firestore, Remote Config, Cloud Functions, Play Billing v7, AdMob SSV mediation,
 * and local Room cache ([MonetizationCacheDao]) for offline resilience.
 */
class CloudMonetizationRepository(
    private val context: Context,
    private val cacheDao: MonetizationCacheDao,
    private val connectivityChecker: NetworkConnectivityChecker = AndroidNetworkConnectivityChecker(context),
    private val backend: CloudMonetizationBackend = FirebaseCloudMonetizationBackend(context),
    private val rewardedAdGateway: RewardedAdGateway = AdMediationManager(context),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : MonetizationGateway,
    PurchasesUpdatedListener {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val _uiState = MutableStateFlow(MonetizationUiState())
    override val uiState: StateFlow<MonetizationUiState> = _uiState.asStateFlow()

    private var billingClient: BillingClient? = null
    private val liveProductDetails = ConcurrentHashMap<String, ProductDetails>()
    private var walletListener: ListenerRegistration? = null
    private var entitlementsListener: ListenerRegistration? = null
    private val enablePlatformSdks: Boolean = backend is FirebaseCloudMonetizationBackend

    override suspend fun initializePostFirstFrame() =
        withContext(ioDispatcher) {
            // 1. Hydrate immediately from local Room cache so offline play has entitlements ready
            val cached = cacheDao.getCacheOnce()
            val online = connectivityChecker.isOnline()
            applyCachedEntity(cached, online)

            // Observe Room cache continuously
            scope.launch {
                cacheDao.observeCache().collect { entity ->
                    applyCachedEntity(entity, connectivityChecker.isOnline())
                }
            }

            // 2. Initialize Firebase App Check cleanly off-frame
            if (enablePlatformSdks) {
                initializeFirebaseAppCheck()
            }

            // 3. Initialize AdMob mediation adapters off-frame
            val adapters = if (online) rewardedAdGateway.initialize() else emptyList()

            // 4. Initialize Google Play Billing v7 client
            if (enablePlatformSdks) {
                initializePlayBilling()
            }

            // 5. Fetch Remote Config offers & sync cloud entitlements if signed in & online
            val updatedCatalog =
                if (online) {
                    backend.fetchRemoteCatalogConfig(_uiState.value.catalog)
                } else {
                    _uiState.value.catalog
                }

            _uiState.update {
                it.copy(
                    initialized = true,
                    isOnline = online,
                    catalog = updatedCatalog,
                    activeMediationAdapters = adapters,
                )
            }

            val currentUid = (if (enablePlatformSdks) resolveCurrentFirebaseUid() else null) ?: cached?.uid.orEmpty()
            if (currentUid.isNotBlank() && online) {
                if (enablePlatformSdks) {
                    attachFirestoreRealtimeListeners(currentUid)
                }
                syncCloudEntitlements()
            }
        }

    private fun applyCachedEntity(
        entity: MonetizationCacheEntity?,
        online: Boolean,
    ) {
        if (entity == null) {
            _uiState.update {
                it.copy(
                    isOnline = online,
                    syncStatus = if (online) CloudSyncStatus.GUEST_LOCAL else CloudSyncStatus.OFFLINE_CACHE,
                )
            }
            return
        }
        val status =
            when {
                !online -> CloudSyncStatus.OFFLINE_CACHE
                entity.isSignedIn && entity.uid.isNotBlank() -> CloudSyncStatus.CLOUD_SYNCED
                else -> CloudSyncStatus.GUEST_LOCAL
            }
        _uiState.update { current ->
            if (entity.uid == current.uid && entity.lastSyncedEpochMs < current.lastSyncedEpochMs) {
                current.copy(isOnline = online)
            } else {
                current.copy(
                    isOnline = online,
                    isSignedIn = entity.isSignedIn,
                    uid = entity.uid,
                    pilotDisplayName = entity.pilotDisplayName,
                    syncStatus = status,
                    atomCores = entity.atomCores,
                    removeAdsOwned = entity.removeAdsOwned,
                    ownedSkins = entity.ownedSkinsSet(),
                    bonusDraftRerolls = entity.bonusDraftRerolls,
                    lastSyncedEpochMs = entity.lastSyncedEpochMs,
                )
            }
        }
    }

    private fun initializeFirebaseAppCheck() {
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                val appCheck = FirebaseAppCheck.getInstance()
                if (BuildConfig.DEBUG) {
                    appCheck.installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance(),
                    )
                } else {
                    val siteKeyResId =
                        context.resources.getIdentifier(
                            "firebase_appcheck_recaptcha_site_key",
                            "string",
                            context.packageName,
                        )
                    val siteKey = if (siteKeyResId != 0) context.getString(siteKeyResId) else ""
                    if (siteKey.isNotBlank()) {
                        appCheck.installAppCheckProviderFactory(
                            RecaptchaAppCheckProviderFactory.getInstance(siteKey),
                        )
                    }
                }
            }
        }
    }

    private fun resolveCurrentFirebaseUid(): String? =
        runCatching {
            if (!enablePlatformSdks || FirebaseApp.getApps(context).isEmpty()) {
                null
            } else {
                FirebaseAuth.getInstance().currentUser?.uid
            }
        }.getOrNull()

    private fun initializePlayBilling() {
        runCatching {
            val client =
                BillingClient
                    .newBuilder(context)
                    .setListener(this)
                    .enablePendingPurchases(
                        PendingPurchasesParams.newBuilder().enableOneTimeProducts().build(),
                    ).build()
            billingClient = client
            client.startConnection(
                object : BillingClientStateListener {
                    override fun onBillingSetupFinished(result: BillingResult) {
                        if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                            scope.launch {
                                queryLivePlayProducts()
                                reconcileUnverifiedPlayPurchases()
                            }
                        }
                    }

                    override fun onBillingServiceDisconnected() = Unit
                },
            )
        }
    }

    private suspend fun queryLivePlayProducts() {
        val client = billingClient ?: return
        if (!client.isReady) return
        val productList =
            DefaultShopCatalog.allPlayBillingProductIds.map { sku ->
                QueryProductDetailsParams.Product
                    .newBuilder()
                    .setProductId(sku)
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build()
            }
        val params =
            QueryProductDetailsParams
                .newBuilder()
                .setProductList(productList)
                .build()

        val details =
            suspendCancellableCoroutine<List<ProductDetails>> { cont ->
                client.queryProductDetailsAsync(params) { billingResult, productDetailsList ->
                    if (cont.isActive) {
                        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                            cont.resume(productDetailsList)
                        } else {
                            cont.resume(emptyList())
                        }
                    }
                }
            }
        if (details.isEmpty()) return

        details.forEach { liveProductDetails[it.productId] = it }
        _uiState.update { state ->
            val heroPrice =
                liveProductDetails[state.catalog.heroOffer.productId]
                    ?.oneTimePurchaseOfferDetails
                    ?.formattedPrice
                    ?: state.catalog.heroOffer.displayPrice
            val updatedItems =
                state.catalog.items.map { item ->
                    val livePrice =
                        liveProductDetails[item.productId]
                            ?.oneTimePurchaseOfferDetails
                            ?.formattedPrice
                    if (livePrice != null) item.copy(displayPrice = livePrice) else item
                }
            state.copy(
                catalog =
                    state.catalog.copy(
                        heroOffer = state.catalog.heroOffer.copy(displayPrice = heroPrice),
                        items = updatedItems,
                    ),
            )
        }
    }

    private suspend fun reconcileUnverifiedPlayPurchases() {
        val client = billingClient ?: return
        if (!client.isReady || !connectivityChecker.isOnline()) return
        val params =
            QueryPurchasesParams
                .newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        val purchases =
            suspendCancellableCoroutine<List<Purchase>> { cont ->
                client.queryPurchasesAsync(params) { result, list ->
                    if (cont.isActive) {
                        if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                            cont.resume(list)
                        } else {
                            cont.resume(emptyList())
                        }
                    }
                }
            }
        for (purchase in purchases) {
            if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED && !purchase.isAcknowledged) {
                val productId = purchase.products.firstOrNull() ?: continue
                verifyPlayPurchaseToken(productId, purchase.purchaseToken, purchase.orderId)
            }
        }
    }

    override fun onPurchasesUpdated(
        billingResult: BillingResult,
        purchases: MutableList<Purchase>?,
    ) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases.orEmpty().forEach { purchase ->
                    if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                        val productId = purchase.products.firstOrNull() ?: return@forEach
                        scope.launch {
                            verifyPlayPurchaseToken(productId, purchase.purchaseToken, purchase.orderId)
                        }
                    } else if (purchase.purchaseState == Purchase.PurchaseState.PENDING) {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                statusMessage = "Purchase pending payment confirmation.",
                                isErrorMessage = false,
                            )
                        }
                    }
                }
            }

            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "Purchase cancelled.",
                        isErrorMessage = false,
                    )
                }
            }

            else -> {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "Play Billing error (${billingResult.debugMessage}). Tap to retry.",
                        isErrorMessage = true,
                    )
                }
            }
        }
    }

    override suspend fun signInOrSyncWithGoogle(activity: Activity?): Boolean =
        withContext(ioDispatcher) {
            if (!connectivityChecker.isOnline()) {
                _uiState.update {
                    it.copy(
                        isOnline = false,
                        syncStatus = CloudSyncStatus.OFFLINE_CACHE,
                        statusMessage = "Offline mode — cloud sign-in requires network connectivity.",
                        isErrorMessage = true,
                    )
                }
                return@withContext false
            }

            val existingUid = resolveCurrentFirebaseUid()
            if (!existingUid.isNullOrBlank()) {
                return@withContext syncCloudEntitlements()
            }

            if (activity == null) {
                _uiState.update {
                    it.copy(
                        statusMessage = "Sign-in requires an active window. Please retry.",
                        isErrorMessage = true,
                    )
                }
                return@withContext false
            }

            _uiState.update { it.copy(isBusy = true, syncStatus = CloudSyncStatus.SYNCING) }
            return@withContext runCatching {
                val webClientId = resolveWebClientId()
                val googleIdOption =
                    GetGoogleIdOption
                        .Builder()
                        .setFilterByAuthorizedAccounts(false)
                        .setServerClientId(webClientId)
                        .setAutoSelectEnabled(true)
                        .build()
                val request =
                    GetCredentialRequest
                        .Builder()
                        .addCredentialOption(googleIdOption)
                        .build()
                val credentialManager = CredentialManager.create(activity)
                val result =
                    withContext(Dispatchers.Main) {
                        credentialManager.getCredential(activity, request)
                    }
                val googleCred = GoogleIdTokenCredential.createFrom(result.credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                val authResult = FirebaseAuth.getInstance().signInWithCredential(firebaseCred).await()
                val user =
                    authResult.user
                        ?: throw IllegalStateException("Firebase Auth returned no user.")

                attachFirestoreRealtimeListeners(user.uid)
                val synced = syncCloudEntitlementsForUid(user.uid, user.displayName ?: "PILOT ACCOUNT")
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = if (synced) "Cloud account synced." else "Signed in. Cloud sync pending.",
                        isErrorMessage = !synced,
                    )
                }
                synced
            }.getOrElse { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        syncStatus = CloudSyncStatus.GUEST_LOCAL,
                        statusMessage = err.localizedMessage ?: "Google Sign-In failed. Please retry.",
                        isErrorMessage = true,
                    )
                }
                false
            }
        }

    private fun resolveWebClientId(): String {
        val resId =
            context.resources.getIdentifier(
                "default_web_client_id",
                "string",
                context.packageName,
            )
        return if (resId != 0) {
            context.getString(resId)
        } else {
            "100000000000-atomstrikewebclientplaceholder.apps.googleusercontent.com"
        }
    }

    override suspend fun syncCloudEntitlements(): Boolean =
        withContext(ioDispatcher) {
            if (!connectivityChecker.isOnline()) {
                _uiState.update {
                    it.copy(
                        isOnline = false,
                        syncStatus = CloudSyncStatus.OFFLINE_CACHE,
                        statusMessage = "Offline — using cached entitlements from device.",
                        isErrorMessage = false,
                    )
                }
                return@withContext false
            }

            val uid = resolveCurrentFirebaseUid() ?: _uiState.value.uid
            if (uid.isBlank()) {
                _uiState.update {
                    it.copy(
                        isOnline = true,
                        syncStatus = CloudSyncStatus.GUEST_LOCAL,
                    )
                }
                return@withContext false
            }

            val pilotName = _uiState.value.pilotDisplayName.ifBlank { "PILOT ACCOUNT" }
            syncCloudEntitlementsForUid(uid, pilotName)
        }

    internal suspend fun syncCloudEntitlementsForUid(
        uid: String,
        pilotName: String,
    ): Boolean {
        _uiState.update { it.copy(syncStatus = CloudSyncStatus.SYNCING) }
        val snapshot = backend.fetchWalletAndEntitlements(uid)
        val updatedCatalog = backend.fetchRemoteCatalogConfig(_uiState.value.catalog)
        if (snapshot == null) {
            _uiState.update {
                it.copy(
                    catalog = updatedCatalog,
                    syncStatus = if (connectivityChecker.isOnline()) CloudSyncStatus.GUEST_LOCAL else CloudSyncStatus.OFFLINE_CACHE,
                )
            }
            return false
        }
        persistSnapshotToRoom(snapshot.copy(pilotDisplayName = snapshot.pilotDisplayName.ifBlank { pilotName }))
        _uiState.update {
            it.copy(
                isOnline = true,
                isSignedIn = true,
                uid = snapshot.uid,
                pilotDisplayName = snapshot.pilotDisplayName.ifBlank { pilotName },
                syncStatus = CloudSyncStatus.CLOUD_SYNCED,
                atomCores = snapshot.atomCores,
                removeAdsOwned = snapshot.removeAdsOwned,
                ownedSkins = snapshot.ownedSkins,
                bonusDraftRerolls = snapshot.bonusDraftRerolls,
                lastSyncedEpochMs = snapshot.lastSyncedEpochMs,
                catalog = updatedCatalog,
            )
        }
        return true
    }

    private suspend fun persistSnapshotToRoom(snapshot: CloudWalletSnapshot) {
        cacheDao.upsertCache(
            MonetizationCacheEntity(
                id = 1,
                uid = snapshot.uid,
                pilotDisplayName = snapshot.pilotDisplayName,
                isSignedIn = snapshot.uid.isNotBlank(),
                atomCores = snapshot.atomCores,
                removeAdsOwned = snapshot.removeAdsOwned,
                ownedSkinsCsv = MonetizationCacheEntity.encodeSkins(snapshot.ownedSkins),
                bonusDraftRerolls = snapshot.bonusDraftRerolls,
                lastSyncedEpochMs = snapshot.lastSyncedEpochMs,
            ),
        )
    }

    private fun attachFirestoreRealtimeListeners(uid: String) {
        if (!enablePlatformSdks) return
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) return
            walletListener?.remove()
            entitlementsListener?.remove()
            val firestore = FirebaseFirestore.getInstance()
            val monetizationCol = firestore.collection("users").document(uid).collection("monetization")

            walletListener =
                monetizationCol.document("wallet").addSnapshotListener { snap, _ ->
                    if (snap != null && snap.exists()) {
                        val cores = (snap.getLong("atomCores") ?: 0L).toInt().coerceAtLeast(0)
                        val rerolls = (snap.getLong("bonusDraftRerolls") ?: 0L).toInt().coerceAtLeast(0)
                        scope.launch {
                            val current = cacheDao.getCacheOnce() ?: MonetizationCacheEntity(uid = uid, isSignedIn = true)
                            cacheDao.upsertCache(
                                current.copy(
                                    uid = uid,
                                    isSignedIn = true,
                                    atomCores = cores,
                                    bonusDraftRerolls = rerolls,
                                    lastSyncedEpochMs = System.currentTimeMillis(),
                                ),
                            )
                        }
                    }
                }

            entitlementsListener =
                monetizationCol.document("entitlements").addSnapshotListener { snap, _ ->
                    if (snap != null && snap.exists()) {
                        val removeAds = snap.getBoolean("removeAdsOwned") ?: false
                        val skins =
                            (snap.get("ownedSkins") as? List<*>)
                                ?.mapNotNull { it as? String }
                                ?: emptyList()
                        scope.launch {
                            val current = cacheDao.getCacheOnce() ?: MonetizationCacheEntity(uid = uid, isSignedIn = true)
                            cacheDao.upsertCache(
                                current.copy(
                                    uid = uid,
                                    isSignedIn = true,
                                    removeAdsOwned = removeAds,
                                    ownedSkinsCsv = MonetizationCacheEntity.encodeSkins(skins),
                                    lastSyncedEpochMs = System.currentTimeMillis(),
                                ),
                            )
                        }
                    }
                }
        }
    }

    override suspend fun purchaseProduct(
        activity: Activity?,
        productId: String,
    ): PurchaseOutcome =
        withContext(ioDispatcher) {
            if (!connectivityChecker.isOnline()) {
                val msg = "Network required to verify purchases. Reconnect and retry."
                _uiState.update {
                    it.copy(isOnline = false, syncStatus = CloudSyncStatus.OFFLINE_CACHE, statusMessage = msg, isErrorMessage = true)
                }
                return@withContext PurchaseOutcome.Failed(msg, retryable = true)
            }

            val skinOffer =
                _uiState.value.catalog.items.firstOrNull {
                    it.productId == productId && it.currency == ShopPurchaseCurrency.ATOM_CORES
                }
            if (skinOffer != null) {
                return@withContext purchaseSkinWithAtomCores(skinOffer)
            }

            val details = liveProductDetails[productId]
            val client = billingClient
            if (activity == null || client == null || !client.isReady || details == null) {
                val msg = "Google Play Billing catalog unavailable for $productId. Sign in to Play Store and retry."
                _uiState.update { it.copy(statusMessage = msg, isErrorMessage = true) }
                return@withContext PurchaseOutcome.Failed(msg, retryable = true)
            }

            _uiState.update { it.copy(isBusy = true, statusMessage = "Opening Google Play checkout...", isErrorMessage = false) }
            val flowParams =
                BillingFlowParams
                    .newBuilder()
                    .setProductDetailsParamsList(
                        listOf(
                            BillingFlowParams.ProductDetailsParams
                                .newBuilder()
                                .setProductDetails(details)
                                .build(),
                        ),
                    ).build()

            val launchResult =
                withContext(Dispatchers.Main) {
                    client.launchBillingFlow(activity, flowParams)
                }
            if (launchResult.responseCode == BillingClient.BillingResponseCode.OK) {
                PurchaseOutcome.Pending(productId, "Awaiting Google Play purchase confirmation...")
            } else {
                val msg = "Could not start purchase (${launchResult.debugMessage}). Please retry."
                _uiState.update { it.copy(isBusy = false, statusMessage = msg, isErrorMessage = true) }
                PurchaseOutcome.Failed(msg, retryable = true)
            }
        }

    private suspend fun purchaseSkinWithAtomCores(item: ShopOfferItem): PurchaseOutcome {
        val uid = resolveCurrentFirebaseUid() ?: _uiState.value.uid
        if (uid.isBlank()) {
            val msg = "Sign in to your Pilot Account to unlock cloud-synced Silo Skins."
            _uiState.update { it.copy(statusMessage = msg, isErrorMessage = true) }
            return PurchaseOutcome.Failed(msg, retryable = true)
        }
        if (_uiState.value.atomCores < item.coreCost) {
            val msg = "Insufficient Atom Cores (need ${item.coreCost}, have ${_uiState.value.atomCores})."
            _uiState.update { it.copy(statusMessage = msg, isErrorMessage = true) }
            return PurchaseOutcome.Failed(msg, retryable = false)
        }

        _uiState.update { it.copy(isBusy = true, statusMessage = "Verifying skin unlock with server...", isErrorMessage = false) }
        val outcome = backend.spendAtomCoresForSkin(uid, item.skinIdGranted ?: item.productId, item.coreCost)
        handlePurchaseOutcome(outcome)
        return outcome
    }

    override suspend fun verifyPlayPurchaseToken(
        productId: String,
        purchaseToken: String,
        orderId: String?,
    ): PurchaseOutcome =
        withContext(ioDispatcher) {
            if (!connectivityChecker.isOnline()) {
                val msg = "Offline — purchase token queued until network connectivity returns."
                _uiState.update {
                    it.copy(isOnline = false, syncStatus = CloudSyncStatus.OFFLINE_CACHE, statusMessage = msg, isErrorMessage = true)
                }
                return@withContext PurchaseOutcome.Failed(msg, retryable = true)
            }

            val uid = resolveCurrentFirebaseUid() ?: _uiState.value.uid
            if (uid.isBlank()) {
                val msg = "Sign in with Google to verify and attach purchases to your Pilot Account."
                _uiState.update { it.copy(statusMessage = msg, isErrorMessage = true) }
                return@withContext PurchaseOutcome.Failed(msg, retryable = true)
            }

            _uiState.update { it.copy(isBusy = true, statusMessage = "Verifying Play receipt on server...", isErrorMessage = false) }
            val outcome = backend.verifyPlayPurchase(uid, productId, purchaseToken, orderId)
            handlePurchaseOutcome(outcome)
            return@withContext outcome
        }

    private suspend fun handlePurchaseOutcome(outcome: PurchaseOutcome) {
        when (outcome) {
            is PurchaseOutcome.Verified -> {
                outcome.updatedWallet?.let { persistSnapshotToRoom(it) }
                _uiState.update { current ->
                    val w = outcome.updatedWallet
                    current.copy(
                        isBusy = false,
                        atomCores = w?.atomCores ?: current.atomCores,
                        removeAdsOwned = w?.removeAdsOwned ?: current.removeAdsOwned,
                        ownedSkins = w?.ownedSkins ?: current.ownedSkins,
                        bonusDraftRerolls = w?.bonusDraftRerolls ?: current.bonusDraftRerolls,
                        lastSyncedEpochMs = w?.lastSyncedEpochMs ?: current.lastSyncedEpochMs,
                        syncStatus = CloudSyncStatus.CLOUD_SYNCED,
                        statusMessage = outcome.message,
                        isErrorMessage = false,
                    )
                }
            }

            is PurchaseOutcome.Pending -> {
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = outcome.message, isErrorMessage = false)
                }
            }

            is PurchaseOutcome.Failed -> {
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = outcome.reason, isErrorMessage = true)
                }
            }
        }
    }

    override suspend fun requestRewardedPlacement(
        activity: Activity?,
        placement: RewardedPlacement,
        runId: String,
        baseDebriefCores: Int,
    ): RewardOutcome =
        withContext(ioDispatcher) {
            // Players who purchased Remove Ads Pass get instant ad-free claims on all rewarded placements
            if (_uiState.value.removeAdsOwned) {
                val awardedCores = if (placement == RewardedPlacement.DOUBLE_DEBRIEF_CORES) baseDebriefCores else 0
                val outcome =
                    RewardOutcome.Granted(
                        placement = placement,
                        atomCoresAwarded = awardedCores,
                        instantClaim = true,
                        message = "Remove Ads Pass active — ${placement.displayTitle} claimed instantly.",
                    )
                _uiState.update { it.copy(statusMessage = outcome.message, isErrorMessage = false) }
                return@withContext outcome
            }

            // Fail closed when offline so SSV rewards cannot be spoofed locally
            if (!connectivityChecker.isOnline()) {
                val reason = "Offline — connect to the internet to verify ${placement.displayTitle} and retry."
                _uiState.update {
                    it.copy(
                        isOnline = false,
                        syncStatus = CloudSyncStatus.OFFLINE_CACHE,
                        statusMessage = reason,
                        isErrorMessage = true,
                    )
                }
                return@withContext RewardOutcome.FailedClosed(placement, reason)
            }

            val uid = resolveCurrentFirebaseUid() ?: _uiState.value.uid.ifBlank { "guest" }
            val outcome =
                rewardedAdGateway.showRewardedAd(
                    activity = activity,
                    placement = placement,
                    userId = uid,
                    runId = runId,
                    baseDebriefCores = baseDebriefCores,
                )
            when (outcome) {
                is RewardOutcome.Granted -> {
                    _uiState.update { it.copy(statusMessage = outcome.message, isErrorMessage = false) }
                }

                is RewardOutcome.FailedClosed -> {
                    _uiState.update { it.copy(statusMessage = outcome.reason, isErrorMessage = true) }
                }
            }
            outcome
        }

    override fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null, isErrorMessage = false) }
    }

    override fun release() {
        walletListener?.remove()
        entitlementsListener?.remove()
        billingClient?.endConnection()
        billingClient = null
        scope.cancel()
    }
}
