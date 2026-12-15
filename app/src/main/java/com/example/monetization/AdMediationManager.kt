package com.example.monetization

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.gms.ads.rewarded.ServerSideVerificationOptions
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

interface RewardedAdGateway {
    suspend fun initialize(): List<String>

    suspend fun showRewardedAd(
        activity: Activity?,
        placement: RewardedPlacement,
        userId: String,
        runId: String,
        baseDebriefCores: Int,
    ): RewardOutcome
}

/**
 * Manages AdMob multi-network mediation initialization (AdMob + AppLovin + Unity adapters)
 * and Server-Side Verification (SSV) rewarded video placements.
 */
class AdMediationManager(
    private val context: Context,
) : RewardedAdGateway {
    private val cachedAds = ConcurrentHashMap<RewardedPlacement, RewardedAd>()

    @Volatile
    private var initialized = false

    override suspend fun initialize(): List<String> =
        withContext(Dispatchers.Main) {
            if (initialized) return@withContext emptyList()
            runCatching {
                val adapters =
                    suspendCancellableCoroutine { cont ->
                        MobileAds.initialize(context) { initStatus ->
                            val activeAdapters =
                                initStatus.adapterStatusMap
                                    .filterValues { status ->
                                        status.initializationState.name == "READY"
                                    }.keys
                                    .sorted()
                            if (cont.isActive) cont.resume(activeAdapters)
                        }
                    }
                initialized = true
                preloadPlacement(RewardedPlacement.BONUS_DRAFT_REROLL)
                preloadPlacement(RewardedPlacement.SECOND_WIND_REVIVE)
                adapters
            }.getOrDefault(emptyList())
        }

    private fun preloadPlacement(placement: RewardedPlacement) {
        runCatching {
            val request = AdRequest.Builder().build()
            RewardedAd.load(
                context,
                placement.adUnitIdDebug,
                request,
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        cachedAds[placement] = ad
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        cachedAds.remove(placement)
                    }
                },
            )
        }
    }

    override suspend fun showRewardedAd(
        activity: Activity?,
        placement: RewardedPlacement,
        userId: String,
        runId: String,
        baseDebriefCores: Int,
    ): RewardOutcome {
        if (activity == null) {
            return RewardOutcome.FailedClosed(
                placement = placement,
                reason = "Rewarded ad unavailable right now. Please try again.",
            )
        }

        val ad = cachedAds.remove(placement) ?: loadAdOnDemand(placement)
        if (ad == null) {
            return RewardOutcome.FailedClosed(
                placement = placement,
                reason = "No mediated ad available. Check your connection and tap to retry.",
            )
        }

        val customDataJson =
            JSONObject()
                .put("placement", placement.id)
                .put("runId", runId)
                .put("baseDebriefCores", baseDebriefCores)
                .toString()

        return withContext(Dispatchers.Main) {
            val ssvOptions =
                ServerSideVerificationOptions
                    .Builder()
                    .setUserId(userId)
                    .setCustomData(customDataJson)
                    .build()
            ad.setServerSideVerificationOptions(ssvOptions)

            val resultDeferred = CompletableDeferred<RewardOutcome>()
            var earnedReward = false

            ad.fullScreenContentCallback =
                object : FullScreenContentCallback() {
                    override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                        if (!resultDeferred.isCompleted) {
                            resultDeferred.complete(
                                RewardOutcome.FailedClosed(
                                    placement = placement,
                                    reason = "Ad playback interrupted (${adError.message}). Please retry.",
                                ),
                            )
                        }
                        preloadPlacement(placement)
                    }

                    override fun onAdDismissedFullScreenContent() {
                        if (!resultDeferred.isCompleted) {
                            if (earnedReward) {
                                resultDeferred.complete(
                                    RewardOutcome.Granted(
                                        placement = placement,
                                        atomCoresAwarded =
                                            if (placement == RewardedPlacement.DOUBLE_DEBRIEF_CORES) {
                                                baseDebriefCores
                                            } else {
                                                0
                                            },
                                        instantClaim = false,
                                        message = "${placement.displayTitle} verified via AdMob SSV.",
                                    ),
                                )
                            } else {
                                resultDeferred.complete(
                                    RewardOutcome.FailedClosed(
                                        placement = placement,
                                        reason = "Watch the full video to verify and claim ${placement.displayTitle}.",
                                    ),
                                )
                            }
                        }
                        preloadPlacement(placement)
                    }
                }

            ad.show(activity) {
                earnedReward = true
            }

            resultDeferred.await()
        }
    }

    private suspend fun loadAdOnDemand(placement: RewardedPlacement): RewardedAd? =
        withContext(Dispatchers.Main) {
            runCatching {
                suspendCancellableCoroutine<RewardedAd?> { cont ->
                    val request = AdRequest.Builder().build()
                    RewardedAd.load(
                        context,
                        placement.adUnitIdDebug,
                        request,
                        object : RewardedAdLoadCallback() {
                            override fun onAdLoaded(ad: RewardedAd) {
                                if (cont.isActive) cont.resume(ad)
                            }

                            override fun onAdFailedToLoad(error: LoadAdError) {
                                if (cont.isActive) cont.resume(null)
                            }
                        },
                    )
                }
            }.getOrNull()
        }
}
