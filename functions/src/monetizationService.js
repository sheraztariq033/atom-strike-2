"use strict";

const crypto = require("crypto");

/**
 * Authoritative server-side SKU catalog.
 * Client requests never dictate granted Atom Cores, skins, or Remove Ads flags.
 */
const PRODUCT_CATALOG = Object.freeze({
  atom_vanguard_commander_bundle: {
    atomCores: 4000,
    skinId: "ARCTIC_AEGIS",
    removeAds: true,
    bonusDraftRerolls: 0,
    consumable: false,
  },
  atom_starter_kit: {
    atomCores: 1200,
    skinId: null,
    removeAds: false,
    bonusDraftRerolls: 3,
    consumable: true,
  },
  atom_remove_ads_pass: {
    atomCores: 0,
    skinId: null,
    removeAds: true,
    bonusDraftRerolls: 0,
    consumable: false,
  },
  atom_elite_armor_crate: {
    atomCores: 2500,
    skinId: "OBSIDIAN_STEALTH",
    removeAds: false,
    bonusDraftRerolls: 0,
    consumable: false,
  },
  atom_cores_1000: {
    atomCores: 1000,
    skinId: null,
    removeAds: false,
    bonusDraftRerolls: 0,
    consumable: true,
  },
  atom_cores_5750: {
    atomCores: 5750,
    skinId: null,
    removeAds: false,
    bonusDraftRerolls: 0,
    consumable: true,
  },
  atom_cores_13000: {
    atomCores: 13000,
    skinId: null,
    removeAds: false,
    bonusDraftRerolls: 0,
    consumable: true,
  },
});

const SKIN_CORE_PRICES = Object.freeze({
  ARCTIC_AEGIS: 1200,
  SOLAR_TITAN: 1800,
  OBSIDIAN_STEALTH: 2400,
});

function hashPurchaseToken(purchaseToken) {
  return crypto.createHash("sha256").update(String(purchaseToken)).digest("hex");
}

/**
 * Verifies a Google Play Billing v7 purchase token via the Play Developer API,
 * checks idempotency against Firestore, acknowledges the purchase server-side,
 * and atomically updates the user's wallet and entitlements.
 */
async function verifyPlayPurchase({
  uid,
  packageName,
  productId,
  purchaseToken,
  orderId,
  store,
  playApi,
  nowMs = Date.now(),
}) {
  if (!uid) {
    return { verified: false, code: "UNAUTHENTICATED", reason: "Authenticated Firebase user required." };
  }
  const sku = PRODUCT_CATALOG[productId];
  if (!sku) {
    return { verified: false, code: "INVALID_PRODUCT", reason: `Unknown productId: ${productId}` };
  }
  if (!purchaseToken || typeof purchaseToken !== "string") {
    return { verified: false, code: "INVALID_TOKEN", reason: "Missing purchaseToken." };
  }

  const tokenHash = hashPurchaseToken(purchaseToken);
  const existing = await store.getPurchaseReceipt(tokenHash);
  if (existing) {
    if (existing.status === "REFUNDED" || existing.status === "VOIDED") {
      return {
        verified: false,
        code: "REFUNDED_TOKEN",
        reason: "This purchase has been refunded or voided and cannot be re-claimed.",
      };
    }
    return {
      verified: false,
      code: "DUPLICATE_TOKEN",
      reason: "Purchase token has already been verified and fulfilled.",
    };
  }

  const playReceipt = await playApi.getProductPurchase({
    packageName,
    productId,
    purchaseToken,
  });

  // Google Play purchaseState: 0 = Purchased, 1 = Canceled, 2 = Pending
  if (!playReceipt || playReceipt.purchaseState !== 0) {
    return {
      verified: false,
      code: "PURCHASE_NOT_COMPLETED",
      reason: `Google Play purchase state is not purchased (${playReceipt ? playReceipt.purchaseState : "null"}).`,
    };
  }

  // Acknowledge server-side if not already acknowledged
  if (playReceipt.acknowledgementState !== 1) {
    await playApi.acknowledgeProductPurchase({
      packageName,
      productId,
      purchaseToken,
    });
  }

  const result = await store.applyVerifiedPurchase({
    uid,
    tokenHash,
    productId,
    orderId: orderId || playReceipt.orderId || "",
    sku,
    nowMs,
  });

  return {
    verified: true,
    code: "VERIFIED",
    message: "Purchase verified on server, acknowledged, and synced.",
    wallet: result.wallet,
    entitlements: result.entitlements,
  };
}

/**
 * Handles Google Play Real-Time Developer Notifications (RTDN) for refunded or
 * voided one-time purchases, revoking entitlements and deducting granted cores.
 */
async function handlePlayRtdnNotification({ messageDataBase64, store, nowMs = Date.now() }) {
  if (!messageDataBase64) {
    return { handled: false, reason: "Missing Pub/Sub data payload." };
  }
  const decoded = JSON.parse(Buffer.from(messageDataBase64, "base64").toString("utf8"));
  const voided = decoded.voidedPurchaseNotification;
  const oneTime = decoded.oneTimeProductNotification;

  // notificationType === 2 is ONE_TIME_PRODUCT_CANCELED in Google Play RTDN
  const isRevocation = Boolean(voided) || (oneTime && oneTime.notificationType === 2);
  if (!isRevocation) {
    return { handled: true, action: "IGNORED_NON_REVOCATION" };
  }

  const purchaseToken = (voided && voided.purchaseToken) || (oneTime && oneTime.purchaseToken);
  if (!purchaseToken) {
    return { handled: false, reason: "RTDN payload missing purchaseToken." };
  }

  const tokenHash = hashPurchaseToken(purchaseToken);
  const receipt = await store.getPurchaseReceipt(tokenHash);
  if (!receipt) {
    return { handled: true, action: "UNKNOWN_RECEIPT" };
  }
  if (receipt.status === "REFUNDED") {
    return { handled: true, action: "ALREADY_REFUNDED" };
  }

  const sku = PRODUCT_CATALOG[receipt.productId];
  const revoked = await store.revokeRefundedPurchase({
    uid: receipt.uid,
    tokenHash,
    sku,
    nowMs,
  });

  return {
    handled: true,
    action: "REVOKED",
    uid: receipt.uid,
    productId: receipt.productId,
    wallet: revoked.wallet,
    entitlements: revoked.entitlements,
  };
}

/**
 * Verifies an AdMob Server-Side Verification (SSV) callback signature and grants
 * the verified reward idempotently by transaction_id.
 */
async function handleAdmobSsvCallback({
  rawQueryString,
  query,
  publicKeyPem,
  store,
  nowMs = Date.now(),
}) {
  const { signature, key_id: keyId, transaction_id: txId, user_id: uid, custom_data: customDataRaw } = query || {};
  if (!signature || !keyId || !txId || !uid) {
    return { verified: false, code: "MISSING_PARAMETERS", reason: "Missing required AdMob SSV parameters." };
  }
  if (!publicKeyPem) {
    return { verified: false, code: "UNKNOWN_KEY_ID", reason: `No AdMob public key found for key_id=${keyId}` };
  }

  const sigIndex = rawQueryString.indexOf("&signature=");
  if (sigIndex <= 0) {
    return { verified: false, code: "MALFORMED_QUERY", reason: "Signature parameter missing from query string." };
  }
  const signedContent = rawQueryString.slice(0, sigIndex);
  const signatureBytes = Buffer.from(signature.replace(/-/g, "+").replace(/_/g, "/"), "base64");

  const verifier = crypto.createVerify("SHA256");
  verifier.update(signedContent);
  verifier.end();
  const isValidSig = verifier.verify(publicKeyPem, signatureBytes);
  if (!isValidSig) {
    return { verified: false, code: "INVALID_SIGNATURE", reason: "AdMob SSV ECDSA signature check failed." };
  }

  const alreadyProcessed = await store.hasAdRewardTransaction(uid, txId);
  if (alreadyProcessed) {
    return { verified: true, code: "DUPLICATE_TRANSACTION", message: "SSV transaction already processed." };
  }

  let customData = {};
  if (customDataRaw) {
    try {
      customData = JSON.parse(customDataRaw);
    } catch (_) {
      customData = {};
    }
  }

  const placement = customData.placement || "unknown";
  const baseDebriefCores = Number(customData.baseDebriefCores) || 0;
  const coresToGrant = placement === "double_debrief_cores" ? Math.max(0, Math.min(baseDebriefCores, 2500)) : 0;

  const updated = await store.recordVerifiedAdReward({
    uid,
    txId,
    placement,
    runId: customData.runId || "",
    coresToGrant,
    nowMs,
  });

  return {
    verified: true,
    code: "REWARD_GRANTED",
    placement,
    coresAwarded: coresToGrant,
    wallet: updated.wallet,
  };
}

/**
 * Atomically spends Atom Cores on the server to unlock a Silo Skin entitlement.
 */
async function spendAtomCoresForSkin({ uid, skinId, store, nowMs = Date.now() }) {
  if (!uid) {
    return { verified: false, code: "UNAUTHENTICATED", reason: "Authentication required." };
  }
  const cost = SKIN_CORE_PRICES[skinId];
  if (!cost) {
    return { verified: false, code: "INVALID_SKIN", reason: `Unknown skinId: ${skinId}` };
  }
  return store.spendCoresForSkin({ uid, skinId, cost, nowMs });
}

module.exports = {
  PRODUCT_CATALOG,
  SKIN_CORE_PRICES,
  hashPurchaseToken,
  verifyPlayPurchase,
  handlePlayRtdnNotification,
  handleAdmobSsvCallback,
  spendAtomCoresForSkin,
};
