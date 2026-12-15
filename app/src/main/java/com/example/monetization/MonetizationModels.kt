package com.example.monetization

import androidx.annotation.DrawableRes
import com.example.R
import com.example.data.SiloSkin

enum class ShopTab(
    val label: String,
) {
    BUNDLES("BUNDLES"),
    ATOM_CORES("ATOM CORES"),
    SILO_SKINS("SILO SKINS"),
}

enum class ShopPurchaseCurrency {
    PLAY_BILLING_IAP,
    ATOM_CORES,
}

enum class CloudSyncStatus {
    OFFLINE_CACHE,
    GUEST_LOCAL,
    SYNCING,
    CLOUD_SYNCED,
}

enum class RewardedPlacement(
    val id: String,
    val displayTitle: String,
    val adUnitIdDebug: String,
) {
    SECOND_WIND_REVIVE(
        id = "second_wind_revive",
        displayTitle = "Second Wind Revive",
        adUnitIdDebug = "ca-app-pub-3940256099942544/5224354917",
    ),
    DOUBLE_DEBRIEF_CORES(
        id = "double_debrief_cores",
        displayTitle = "2x Debrief Atom Cores",
        adUnitIdDebug = "ca-app-pub-3940256099942544/5224354917",
    ),
    BONUS_DRAFT_REROLL(
        id = "bonus_draft_reroll",
        displayTitle = "Bonus Draft Reroll",
        adUnitIdDebug = "ca-app-pub-3940256099942544/5224354917",
    ),
}

data class HeroOfferConfig(
    val productId: String,
    val badgeText: String,
    val title: String,
    val description: String,
    val originalPriceLabel: String,
    val displayPrice: String,
    val atomCoresGranted: Int,
    val skinIdGranted: String? = null,
    val grantsRemoveAds: Boolean = false,
)

data class ShopOfferItem(
    val id: String,
    val productId: String,
    val tab: ShopTab,
    val title: String,
    val subtitle: String,
    val displayPrice: String,
    val currency: ShopPurchaseCurrency,
    val coreCost: Int = 0,
    val atomCoresGranted: Int = 0,
    val bonusRerollsGranted: Int = 0,
    val skinIdGranted: String? = null,
    val grantsRemoveAds: Boolean = false,
    val badgeText: String? = null,
    val isCyanAccent: Boolean = false,
    @DrawableRes val artRes: Int? = null,
)

data class ShopCatalogConfig(
    val heroOffer: HeroOfferConfig,
    val items: List<ShopOfferItem>,
    val remoteConfigVersion: String = "default-v1",
)

data class CloudWalletSnapshot(
    val uid: String,
    val pilotDisplayName: String,
    val atomCores: Int,
    val removeAdsOwned: Boolean,
    val ownedSkins: Set<String>,
    val bonusDraftRerolls: Int,
    val lastSyncedEpochMs: Long,
)

sealed interface PurchaseOutcome {
    data class Verified(
        val productId: String,
        val message: String,
        val updatedWallet: CloudWalletSnapshot? = null,
    ) : PurchaseOutcome

    data class Pending(
        val productId: String,
        val message: String,
    ) : PurchaseOutcome

    data class Failed(
        val reason: String,
        val retryable: Boolean = true,
    ) : PurchaseOutcome
}

sealed interface RewardOutcome {
    data class Granted(
        val placement: RewardedPlacement,
        val atomCoresAwarded: Int = 0,
        val instantClaim: Boolean = false,
        val message: String,
    ) : RewardOutcome

    data class FailedClosed(
        val placement: RewardedPlacement,
        val reason: String,
    ) : RewardOutcome
}

data class MonetizationUiState(
    val initialized: Boolean = false,
    val isOnline: Boolean = true,
    val isSignedIn: Boolean = false,
    val uid: String = "",
    val pilotDisplayName: String = "",
    val syncStatus: CloudSyncStatus = CloudSyncStatus.GUEST_LOCAL,
    val atomCores: Int = 0,
    val removeAdsOwned: Boolean = false,
    val ownedSkins: Set<String> = emptySet(),
    val bonusDraftRerolls: Int = 0,
    val lastSyncedEpochMs: Long = 0L,
    val catalog: ShopCatalogConfig = DefaultShopCatalog.config,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val isErrorMessage: Boolean = false,
    val activeMediationAdapters: List<String> = emptyList(),
)

object DefaultShopCatalog {
    const val PRODUCT_VANGUARD_BUNDLE = "atom_vanguard_commander_bundle"
    const val PRODUCT_STARTER_KIT = "atom_starter_kit"
    const val PRODUCT_REMOVE_ADS = "atom_remove_ads_pass"
    const val PRODUCT_ELITE_ARMOR = "atom_elite_armor_crate"
    const val PRODUCT_CORES_1000 = "atom_cores_1000"
    const val PRODUCT_CORES_5750 = "atom_cores_5750"
    const val PRODUCT_CORES_13000 = "atom_cores_13000"

    val allPlayBillingProductIds: List<String> =
        listOf(
            PRODUCT_VANGUARD_BUNDLE,
            PRODUCT_STARTER_KIT,
            PRODUCT_REMOVE_ADS,
            PRODUCT_ELITE_ARMOR,
            PRODUCT_CORES_1000,
            PRODUCT_CORES_5750,
            PRODUCT_CORES_13000,
        )

    val config: ShopCatalogConfig =
        ShopCatalogConfig(
            heroOffer =
                HeroOfferConfig(
                    productId = PRODUCT_VANGUARD_BUNDLE,
                    badgeText = "LIMITED OFFER · 14H 22M LEFT",
                    title = "VANGUARD COMMANDER BUNDLE",
                    description = "4,000 Atom Cores, Arctic Titan Skin, and Permanent Remove Ads",
                    originalPriceLabel = "$9.99",
                    displayPrice = "$4.99",
                    atomCoresGranted = 4000,
                    skinIdGranted = SiloSkin.ARCTIC_AEGIS.name,
                    grantsRemoveAds = true,
                ),
            items =
                listOf(
                    // BUNDLES TAB
                    ShopOfferItem(
                        id = "starter_kit",
                        productId = PRODUCT_STARTER_KIT,
                        tab = ShopTab.BUNDLES,
                        title = "STARTER KIT",
                        subtitle = "1,200 Atom Cores + 3 Draft Rerolls",
                        displayPrice = "$1.99",
                        currency = ShopPurchaseCurrency.PLAY_BILLING_IAP,
                        atomCoresGranted = 1200,
                        bonusRerollsGranted = 3,
                        artRes = R.drawable.img_wpn_warheads_1796907689640,
                    ),
                    ShopOfferItem(
                        id = "remove_ads_pass",
                        productId = PRODUCT_REMOVE_ADS,
                        tab = ShopTab.BUNDLES,
                        title = "REMOVE ADS PASS",
                        subtitle = "Instant Claim on All Rewarded Placements",
                        displayPrice = "$4.99",
                        currency = ShopPurchaseCurrency.PLAY_BILLING_IAP,
                        grantsRemoveAds = true,
                        isCyanAccent = true,
                        artRes = R.drawable.img_wpn_emp_1796907724945,
                    ),
                    ShopOfferItem(
                        id = "elite_armor_crate",
                        productId = PRODUCT_ELITE_ARMOR,
                        tab = ShopTab.BUNDLES,
                        title = "ELITE ARMOR CRATE",
                        subtitle = "2,500 Atom Cores + Obsidian Stealth Skin",
                        displayPrice = "$5.99",
                        currency = ShopPurchaseCurrency.PLAY_BILLING_IAP,
                        atomCoresGranted = 2500,
                        skinIdGranted = SiloSkin.OBSIDIAN_STEALTH.name,
                        badgeText = "BEST VALUE",
                        artRes = R.drawable.img_tex_armor_metal_1796816560847,
                    ),
                    // ATOM CORES TAB
                    ShopOfferItem(
                        id = "cores_1000",
                        productId = PRODUCT_CORES_1000,
                        tab = ShopTab.ATOM_CORES,
                        title = "1,000 ATOM CORES",
                        subtitle = "Direct tactical reserve top-up",
                        displayPrice = "$0.99",
                        currency = ShopPurchaseCurrency.PLAY_BILLING_IAP,
                        atomCoresGranted = 1000,
                        badgeText = "STANDARD",
                    ),
                    ShopOfferItem(
                        id = "cores_5750",
                        productId = PRODUCT_CORES_5750,
                        tab = ShopTab.ATOM_CORES,
                        title = "5,750 ATOM CORES",
                        subtitle = "Includes 750 bonus Atom Cores",
                        displayPrice = "$4.99",
                        currency = ShopPurchaseCurrency.PLAY_BILLING_IAP,
                        atomCoresGranted = 5750,
                        badgeText = "+15% BONUS",
                    ),
                    ShopOfferItem(
                        id = "cores_13000",
                        productId = PRODUCT_CORES_13000,
                        tab = ShopTab.ATOM_CORES,
                        title = "13,000 ATOM CORES",
                        subtitle = "Includes 3,000 bonus Atom Cores",
                        displayPrice = "$9.99",
                        currency = ShopPurchaseCurrency.PLAY_BILLING_IAP,
                        atomCoresGranted = 13000,
                        badgeText = "+30% BONUS",
                    ),
                    // SILO SKINS TAB
                    ShopOfferItem(
                        id = "skin_aegis_cobalt",
                        productId = SiloSkin.ARCTIC_AEGIS.name,
                        tab = ShopTab.SILO_SKINS,
                        title = "AEGIS COBALT",
                        subtitle = "High-contrast cyan tactical plating for all missile silos",
                        displayPrice = "1,200 CORES",
                        currency = ShopPurchaseCurrency.ATOM_CORES,
                        coreCost = 1200,
                        skinIdGranted = SiloSkin.ARCTIC_AEGIS.name,
                        isCyanAccent = true,
                    ),
                    ShopOfferItem(
                        id = "skin_ordnance_hazard",
                        productId = SiloSkin.SOLAR_TITAN.name,
                        tab = ShopTab.SILO_SKINS,
                        title = "ORDNANCE HAZARD",
                        subtitle = "Industrial amber-trimmed heavy defense chassis",
                        displayPrice = "1,800 CORES",
                        currency = ShopPurchaseCurrency.ATOM_CORES,
                        coreCost = 1800,
                        skinIdGranted = SiloSkin.SOLAR_TITAN.name,
                    ),
                    ShopOfferItem(
                        id = "skin_obsidian_stealth",
                        productId = SiloSkin.OBSIDIAN_STEALTH.name,
                        tab = ShopTab.SILO_SKINS,
                        title = "OBSIDIAN STEALTH",
                        subtitle = "Matte carbon-weave silo armor with low-signature vents",
                        displayPrice = "2,400 CORES",
                        currency = ShopPurchaseCurrency.ATOM_CORES,
                        coreCost = 2400,
                        skinIdGranted = SiloSkin.OBSIDIAN_STEALTH.name,
                        isCyanAccent = true,
                    ),
                ),
        )
}
