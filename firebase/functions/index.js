const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { onDocumentCreated, onDocumentUpdated } = require("firebase-functions/v2/firestore");
const { onCall, onRequest, HttpsError } = require("firebase-functions/v2/https");
const { setGlobalOptions } = require("firebase-functions/v2");
const { defineSecret, defineString } = require("firebase-functions/params");
const logger = require("firebase-functions/logger");
const crypto = require("node:crypto");

initializeApp();

const cashfreeAppId = defineSecret("CASHFREE_APP_ID");
const cashfreeClientSecret = defineSecret("CASHFREE_CLIENT_SECRET");
const cashfreeEnvironment = defineString("CASHFREE_ENVIRONMENT", { default: "SANDBOX" });
const CASHFREE_API_VERSION = "2025-01-01";
const CASHFREE_REGION = "asia-south2";

function withTelemetry(functionName, handler) {
  return async (request, response) => {
    const startedAt = Date.now();
    let responseLogged = false;
    if (response?.once) {
      response.once("finish", () => {
        responseLogged = true;
        logger.info("function_execution", {
          functionName,
          outcome: response.statusCode >= 500 ? "error" : "success",
          statusCode: response.statusCode,
          durationMs: Date.now() - startedAt,
        });
      });
    }

    try {
      const result = await handler(request, response);
      if (!response?.once) {
        logger.info("function_execution", {
          functionName,
          outcome: "success",
          durationMs: Date.now() - startedAt,
        });
      }
      return result;
    } catch (error) {
      if (!responseLogged && !response?.once) {
        logger.error("function_execution", {
          functionName,
          outcome: "error",
          errorCode: error.code || error.name || "unknown",
          durationMs: Date.now() - startedAt,
        });
      }
      throw error;
    }
  };
}

// Let Cloud Functions distribute bursts across instances, while keeping the
// early-stage service bounded. No warm instances are kept while idle.
setGlobalOptions({
  region: CASHFREE_REGION,
  maxInstances: 20,
  concurrency: 40,
});

function cashfreeBaseUrl() {
  return cashfreeEnvironment.value().toUpperCase() === "PRODUCTION"
    ? "https://api.cashfree.com/pg"
    : "https://sandbox.cashfree.com/pg";
}

function roundMoney(value) {
  return Math.round((value + Number.EPSILON) * 100) / 100;
}

function orderRequestHash(uid, order) {
  const payload = {
    userId: uid,
    customerName: order.customerName,
    phone: order.phone,
    address: order.address,
    items: Array.isArray(order.items) ? order.items.map((line) => line && typeof line === "object" ? {
      foodId: line.foodId,
      quantity: line.quantity,
      unitPrice: line.unitPrice,
      lineTotal: line.lineTotal,
      addonIds: line.addonIds,
      priceOptionLabel: line.priceOptionLabel,
    } : line) : order.items,
    subtotal: order.subtotal,
    discountAmount: order.discountAmount,
    appliedOffer: order.appliedOffer,
    tax: order.tax,
    deliveryFee: order.deliveryFee,
    total: order.total,
    paymentMethod: order.paymentMethod,
    deliveryLatitude: order.deliveryLatitude,
    deliveryLongitude: order.deliveryLongitude,
    deliveryMapsLink: order.deliveryMapsLink,
    branchId: order.branchId,
  };
  return crypto.createHash("sha256").update(JSON.stringify(payload)).digest("hex");
}

async function validateOrder(order, db) {
  if (!order || !Array.isArray(order.items) || order.items.length === 0) {
    throw new HttpsError("failed-precondition", "This order has no items.");
  }
  if (order.items.length > 30) throw new HttpsError("invalid-argument", "This order has too many items.");
  const branchId = typeof order.branchId === "string" ? order.branchId.trim() : "";
  if (!branchId || branchId.includes("/")) throw new HttpsError("invalid-argument", "The selected branch is invalid.");
  for (const line of order.items) {
    if (!line || typeof line !== "object" || Array.isArray(line) ||
        !Number.isInteger(Number(line.quantity)) || Number(line.quantity) < 1 || Number(line.quantity) > 20 ||
        typeof line.foodId !== "string" || !line.foodId || line.foodId.includes("/")) {
      throw new HttpsError("invalid-argument", "An item in this order is invalid.");
    }
  }
  const quantitiesByFoodId = new Map();
  for (const line of order.items) {
    quantitiesByFoodId.set(line.foodId, (quantitiesByFoodId.get(line.foodId) || 0) + Number(line.quantity));
  }
  const foodIds = [...new Set(order.items.map((line) => line.foodId))];
  const itemReferences = foodIds.flatMap((foodId) => [
    db.collection("foods").doc(foodId),
    db.collection("branchMenuAvailability").doc(`${branchId}_${foodId}`),
    db.collection("inventory").doc(`${branchId}_${foodId}`),
  ]);
  const [branchSnapshot, itemSnapshots] = await Promise.all([
    db.collection("branches").doc(branchId).get(),
    db.getAll(...itemReferences),
  ]);
  const snapshotsByPath = new Map(itemSnapshots.map((snapshot) => [snapshot.ref.path, snapshot]));
  const branch = branchSnapshot.data();
  if (!branch || branch.active !== true) {
    throw new HttpsError("failed-precondition", "This branch is not accepting orders.");
  }
  const latitude = Number(order.deliveryLatitude);
  const longitude = Number(order.deliveryLongitude);
  if (!Number.isFinite(latitude) || !Number.isFinite(longitude) ||
      !Number.isFinite(branch.latitude) || !Number.isFinite(branch.longitude)) {
    throw new HttpsError("failed-precondition", "The delivery pin or branch location is missing.");
  }
  if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
    throw new HttpsError("invalid-argument", "The delivery pin is invalid.");
  }
  const rad = (degrees) => degrees * Math.PI / 180;
  const dLat = rad(latitude - branch.latitude);
  const dLon = rad(longitude - branch.longitude);
  const a = Math.sin(dLat / 2) ** 2 + Math.cos(rad(branch.latitude)) *
    Math.cos(rad(latitude)) * Math.sin(dLon / 2) ** 2;
  const distanceKm = 6371 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  if (distanceKm > Number(branch.deliveryRadiusKm || 5)) {
    throw new HttpsError("failed-precondition", "This delivery address is outside the branch area.");
  }

  let subtotal = 0;
  const normalizedItems = [];
  for (const line of order.items) {
    const quantity = Number(line.quantity);
    const itemId = `${branchId}_${line.foodId}`;
    const food = snapshotsByPath.get(`foods/${line.foodId}`)?.data();
    const availability = snapshotsByPath.get(`branchMenuAvailability/${itemId}`);
    const stock = snapshotsByPath.get(`inventory/${itemId}`);
    if (!food || food.available === false || !Array.isArray(food.branchIds) || !food.branchIds.includes(branchId)) {
      throw new HttpsError("failed-precondition", "A dish is unavailable at the selected branch.");
    }
    if (availability?.exists && availability.get("available") === false) {
      throw new HttpsError("failed-precondition", "A dish is unavailable at the selected branch.");
    }
    if (stock?.exists) {
      const availablePortions = stock.get("availablePortions");
      if (!Number.isInteger(availablePortions) || availablePortions < quantitiesByFoodId.get(line.foodId)) {
        throw new HttpsError("failed-precondition", "There is not enough stock for a dish in your order.");
      }
    }
    const chosenIds = Array.isArray(line.addonIds) ? line.addonIds : [];
    if (chosenIds.length > 10 || chosenIds.some((id) => typeof id !== "string")) {
      throw new HttpsError("invalid-argument", "The selected add-ons are invalid.");
    }
    if (new Set(chosenIds).size !== chosenIds.length) {
      throw new HttpsError("invalid-argument", "An add-on was selected more than once.");
    }
    const addons = Array.isArray(food.addons) ? food.addons : [];
    const priceOptions = Array.isArray(food.priceOptions) ? food.priceOptions : [];
    const requestedLabel = typeof line.priceOptionLabel === "string" ? line.priceOptionLabel : "";
    let basePrice = Number(food.price);
    if (priceOptions.length > 0) {
      const option = priceOptions.find((candidate) => candidate.label === requestedLabel);
      if (!option) throw new HttpsError("failed-precondition", "Choose an available size for each dish.");
      basePrice = Number(option.price);
    } else if (requestedLabel) {
      throw new HttpsError("failed-precondition", "This dish no longer has the selected size.");
    }
    if (!Number.isFinite(basePrice) || basePrice < 0) {
      throw new HttpsError("failed-precondition", "A menu price is invalid.");
    }
    let unitPrice = basePrice;
    const addonNames = [];
    for (const addonId of chosenIds) {
      const addon = addons.find((candidate) => candidate.id === addonId);
      if (!addon) throw new HttpsError("failed-precondition", "A selected add-on is no longer available.");
      const addonPrice = Number(addon.price);
      if (!Number.isFinite(addonPrice) || addonPrice < 0) {
        throw new HttpsError("failed-precondition", "An add-on price is invalid.");
      }
      unitPrice += addonPrice;
      addonNames.push(addon.name);
    }
    unitPrice = roundMoney(unitPrice);
    const lineTotal = roundMoney(unitPrice * quantity);
    if (roundMoney(Number(line.unitPrice)) !== unitPrice || roundMoney(Number(line.lineTotal)) !== lineTotal) {
      throw new HttpsError("failed-precondition", "The menu price changed. Please review your cart.");
    }
    subtotal += lineTotal;
    normalizedItems.push({
      foodId: line.foodId,
      name: String(food.name || "Dish").slice(0, 100),
      quantity,
      unitPrice,
      lineTotal,
      addonIds: chosenIds,
      addonSummary: addonNames.join(", "),
      priceOptionLabel: requestedLabel,
      cookTimeMinutes: Math.max(1, Math.min(240, Number(food.cookTimeMinutes) || 20)),
    });
  }
  subtotal = roundMoney(subtotal);
  const hasOfferPricing = Object.prototype.hasOwnProperty.call(order, "discountAmount");
  const discountPercent = hasOfferPricing
    ? (subtotal > 999 ? 20 : subtotal > 399 ? 10 : 0)
    : 0;
  const discountAmount = hasOfferPricing ? roundMoney(subtotal * discountPercent / 100) : 0;
  const taxableSubtotal = roundMoney(subtotal - discountAmount);
  const tax = roundMoney(taxableSubtotal * 0.05);
  const deliveryFee = subtotal <= 0 ? 0 : (hasOfferPricing && subtotal > 299 ? 0 : 30);
  const total = roundMoney(taxableSubtotal + tax + deliveryFee);
  const appliedOffer = discountPercent === 20 ? "FLAT_20" : discountPercent === 10 ? "FLAT_10" : null;
  if (roundMoney(Number(order.subtotal)) !== subtotal || roundMoney(Number(order.tax)) !== tax ||
      roundMoney(Number(order.deliveryFee)) !== deliveryFee || roundMoney(Number(order.total)) !== total ||
      (hasOfferPricing && (roundMoney(Number(order.discountAmount)) !== discountAmount || (order.appliedOffer || null) !== appliedOffer)) ||
      total < 1) {
    throw new HttpsError("failed-precondition", "The total changed. Please review your cart.");
  }
  return {
    subtotal,
    discountAmount,
    appliedOffer,
    tax,
    deliveryFee,
    total,
    distanceKm,
    items: normalizedItems,
  };
}

exports.createOrder = onCall({
  region: CASHFREE_REGION,
  // Cloud Run must allow the Firebase client SDK to reach the callable
  // protocol handler. Firebase Auth and customer role checks gate every order;
  // App Check is required below for online payment orders, but not COD.
  invoker: "public",
  enforceAppCheck: false,
}, withTelemetry("createOrder", async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Please sign in again.");
  const source = request.data?.order;
  const requestedOrderId = String(request.data?.orderId || "");
  if (!/^[A-Za-z0-9_-]{3,45}$/.test(requestedOrderId) || !source || typeof source !== "object" || Array.isArray(source)) {
    throw new HttpsError("invalid-argument", "The order details are invalid.");
  }
  const paymentMethod = source.paymentMethod;
  if (paymentMethod !== "Cashfree" && paymentMethod !== "Pay on delivery") {
    throw new HttpsError("invalid-argument", "Choose a supported payment method.");
  }
  if (paymentMethod === "Cashfree" && !request.app) {
    throw new HttpsError("failed-precondition", "App verification is required for online payments.");
  }
  if (typeof source.customerName !== "string" || typeof source.phone !== "string" || typeof source.address !== "string") {
    throw new HttpsError("invalid-argument", "Check the customer name, phone number, and delivery address.");
  }
  const customerName = source.customerName.trim();
  const phone = source.phone.replace(/\D/g, "").slice(-10);
  const address = source.address.trim();
  if (customerName.length < 2 || customerName.length > 80 || phone.length !== 10 || address.length < 8 || address.length > 500) {
    throw new HttpsError("invalid-argument", "Check the customer name, phone number, and delivery address.");
  }

  const db = getFirestore();
  const profile = await db.collection("users").doc(uid).get();
  if (!profile.exists || profile.get("role") !== "CUSTOMER") {
    throw new HttpsError("permission-denied", "Only customer accounts can place orders.");
  }
  const requestHash = orderRequestHash(uid, source);
  const orderRef = db.collection("orders").doc(requestedOrderId);
  const existingOrder = await orderRef.get();
  if (existingOrder.exists) {
    if (existingOrder.get("userId") === uid && existingOrder.get("requestHash") === requestHash) {
      return { orderId: requestedOrderId };
    }
    throw new HttpsError("already-exists", "This order ID has already been used.");
  }
  const pricing = await validateOrder(source, db);
  const now = Date.now();
  const estimatedTravelMinutes = Math.max(1, Math.ceil((pricing.distanceKm * 1.3 / 20) * 60));
  const data = {
    userId: uid,
    customerName,
    phone,
    address,
    items: pricing.items,
    subtotal: pricing.subtotal,
    discountAmount: pricing.discountAmount,
    ...(pricing.appliedOffer ? { appliedOffer: pricing.appliedOffer } : {}),
    tax: pricing.tax,
    deliveryFee: pricing.deliveryFee,
    total: pricing.total,
    status: paymentMethod === "Cashfree" ? "PAYMENT_PENDING" : "RECEIVED",
    paymentStatus: paymentMethod === "Cashfree" ? "PENDING" : "UNPAID",
    paymentMethod,
    createdAt: now,
    updatedAt: now,
    deliveryLatitude: Number(source.deliveryLatitude),
    deliveryLongitude: Number(source.deliveryLongitude),
    estimatedPrepMinutes: 12,
    distanceKm: pricing.distanceKm,
    estimatedDeliveryMinutes: estimatedTravelMinutes,
    estimatedArrivalAt: now + (12 + estimatedTravelMinutes) * 60_000,
    branchId: String(source.branchId),
  };
  if (typeof source.deliveryMapsLink === "string" && /^https:\/\//i.test(source.deliveryMapsLink)) {
    data.deliveryMapsLink = source.deliveryMapsLink.slice(0, 500);
  }
  data.requestHash = requestHash;

  await db.runTransaction(async (transaction) => {
    const existing = await transaction.get(orderRef);
    if (existing.exists) {
      if (existing.get("userId") === uid && existing.get("requestHash") === requestHash) return;
      throw new HttpsError("already-exists", "This order ID has already been used.");
    }
    transaction.create(orderRef, data);
  });
  return { orderId: requestedOrderId };
}));

async function cashfreeRequest(path, method, body) {
  const response = await fetch(`${cashfreeBaseUrl()}${path}`, {
    method,
    signal: AbortSignal.timeout(20_000),
    headers: {
      "x-client-id": cashfreeAppId.value(),
      "x-client-secret": cashfreeClientSecret.value(),
      "x-api-version": CASHFREE_API_VERSION,
      "content-type": "application/json",
      accept: "application/json",
    },
    ...(body ? { body: JSON.stringify(body) } : {}),
  });
  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    logger.error("Cashfree API request failed", { status: response.status, code: payload.code });
    throw new HttpsError("internal", "Cashfree could not start the payment. Please try again.");
  }
  return payload;
}

exports.createCashfreePaymentSession = onCall({
  region: CASHFREE_REGION,
  secrets: [cashfreeAppId, cashfreeClientSecret],
  enforceAppCheck: true,
}, withTelemetry("createCashfreePaymentSession", async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Please sign in again.");
  const orderId = String(request.data?.orderId || "");
  if (!/^[A-Za-z0-9_-]{3,45}$/.test(orderId)) throw new HttpsError("invalid-argument", "Invalid order.");
  const db = getFirestore();
  const ref = db.collection("orders").doc(orderId);
  const snapshot = await ref.get();
  const order = snapshot.data();
  if (!snapshot.exists || order.userId !== uid) {
    throw new HttpsError("permission-denied", "This pending order is not available for payment.");
  }
  if (order.status === "RECEIVED" && order.paymentStatus === "PAID") {
    return { alreadyPaid: true, environment: cashfreeEnvironment.value().toUpperCase() === "PRODUCTION" ? "PRODUCTION" : "SANDBOX" };
  }
  if (order.status !== "PAYMENT_PENDING") {
    throw new HttpsError("failed-precondition", "This order is no longer awaiting payment.");
  }
  const { total } = await validateOrder(order, db);
  const environment = cashfreeEnvironment.value().toUpperCase() === "PRODUCTION" ? "PRODUCTION" : "SANDBOX";
  if (order.cashfreePaymentSessionId && order.cashfreeOrderId) {
    return { orderId: order.cashfreeOrderId, paymentSessionId: order.cashfreePaymentSessionId, environment };
  }
  const phone = String(order.phone || "").replace(/\D/g, "").slice(-10);
  if (phone.length !== 10) throw new HttpsError("failed-precondition", "Add a valid phone number before paying.");
  const created = await cashfreeRequest("/orders", "POST", {
    order_id: orderId,
    order_amount: total,
    order_currency: "INR",
    customer_details: {
      customer_id: uid.replace(/[^A-Za-z0-9_-]/g, "").slice(0, 50) || "customer",
      customer_name: String(order.customerName || "Customer").slice(0, 100),
      customer_phone: phone,
    },
    order_meta: {
      notify_url: `https://${CASHFREE_REGION}-${process.env.GCLOUD_PROJECT}.cloudfunctions.net/cashfreePaymentWebhook`,
    },
    order_note: `Fursat order ${orderId}`,
  });
  if (!created.payment_session_id || !created.order_id) {
    throw new HttpsError("internal", "Cashfree did not return a payment session.");
  }
  await ref.update({
    cashfreeOrderId: created.order_id,
    cashfreePaymentSessionId: created.payment_session_id,
  });
  return { orderId: created.order_id, paymentSessionId: created.payment_session_id, environment };
}));

async function verifyCashfreeOrder(orderId, uid) {
  const db = getFirestore();
  const ref = db.collection("orders").doc(orderId);
  const snapshot = await ref.get();
  const order = snapshot.data();
  if (!snapshot.exists || (uid && order.userId !== uid)) {
    throw new HttpsError("not-found", "Payment order not found.");
  }
  // Payment state is independent of the kitchen workflow. The kitchen may
  // advance RECEIVED to PREPARING (or beyond) before the customer app verifies
  // the Cashfree callback, so never treat an advanced order as unpaid solely
  // because its operational status is no longer PAYMENT_PENDING.
  if (order.paymentStatus === "PAID") return true;
  if (order.status !== "PAYMENT_PENDING" || !order.cashfreeOrderId) return false;
  const payment = await cashfreeRequest(`/orders/${encodeURIComponent(order.cashfreeOrderId)}`, "GET");
  const paymentAttempts = await cashfreeRequest(`/orders/${encodeURIComponent(order.cashfreeOrderId)}/payments`, "GET");
  const attempts = Array.isArray(paymentAttempts) ? paymentAttempts : [];
  const successfulPayments = attempts
    .filter((attempt) => String(attempt.payment_status || "").toUpperCase() === "SUCCESS")
    .sort((left, right) => Date.parse(right.payment_completion_time || right.payment_time || "") -
      Date.parse(left.payment_completion_time || left.payment_time || ""));
  if (payment.order_status !== "PAID" || successfulPayments.length === 0) {
    const terminalFailureStates = new Set(["FAILED", "USER_DROPPED", "CANCELLED"]);
    const allAttemptsFailed = attempts.length > 0 && attempts.every((attempt) =>
      terminalFailureStates.has(String(attempt.payment_status || "").toUpperCase()));
    if (allAttemptsFailed) {
      await db.runTransaction(async (transaction) => {
        const latest = await transaction.get(ref);
        if (latest.get("status") === "PAYMENT_PENDING" && latest.get("paymentStatus") !== "PAID") {
          transaction.update(ref, { paymentStatus: "FAILED", updatedAt: Date.now() });
        }
      });
    }
    return false;
  }
  const paidPayment = successfulPayments[0];
  if (roundMoney(Number(payment.order_amount)) !== roundMoney(Number(order.total)) || payment.order_currency !== "INR" ||
      roundMoney(Number(paidPayment.payment_amount)) !== roundMoney(Number(order.total)) || paidPayment.payment_currency !== "INR") {
    logger.error("Cashfree order amount mismatch", { orderId });
    throw new HttpsError("failed-precondition", "The confirmed payment does not match this order.");
  }
  const paymentGroup = String(paidPayment.payment_group || "").toLowerCase();
  const paymentMethod = paymentGroup === "upi" ? "UPI"
    : paymentGroup === "credit_card" || paymentGroup === "debit_card" || paymentGroup === "card" ? "Card"
      : paymentGroup === "netbanking" ? "Net Banking"
        : paymentGroup === "wallet" || paymentGroup === "app" ? "Wallet"
          : "Online";
  await db.runTransaction(async (transaction) => {
    const latest = await transaction.get(ref);
    if (latest.get("paymentStatus") === "PAID") return;
    const updates = {
      paymentStatus: "PAID",
      paymentMethod,
      updatedAt: Date.now(),
    };
    if (latest.get("status") === "PAYMENT_PENDING") updates.status = "RECEIVED";
    transaction.update(ref, updates);
  });
  return true;
}

exports.verifyCashfreePayment = onCall({
  region: CASHFREE_REGION,
  secrets: [cashfreeAppId, cashfreeClientSecret],
  enforceAppCheck: true,
}, withTelemetry("verifyCashfreePayment", async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Please sign in again.");
  const orderId = String(request.data?.orderId || "");
  if (!/^[A-Za-z0-9_-]{3,45}$/.test(orderId)) throw new HttpsError("invalid-argument", "Invalid order.");
  return { paid: await verifyCashfreeOrder(orderId, uid) };
}));

exports.cashfreePaymentWebhook = onRequest({
  region: CASHFREE_REGION,
  secrets: [cashfreeAppId, cashfreeClientSecret],
}, withTelemetry("cashfreePaymentWebhook", async (request, response) => {
  const signature = request.get("x-webhook-signature") || "";
  const timestamp = request.get("x-webhook-timestamp") || "";
  const rawBody = request.rawBody;
  if (!signature || !timestamp || !rawBody) return response.status(400).send("Invalid webhook");
  const expected = crypto.createHmac("sha256", cashfreeClientSecret.value())
    .update(Buffer.concat([Buffer.from(timestamp), rawBody]))
    .digest("base64");
  const expectedBuffer = Buffer.from(expected);
  const receivedBuffer = Buffer.from(signature);
  if (receivedBuffer.length !== expectedBuffer.length || !crypto.timingSafeEqual(receivedBuffer, expectedBuffer)) {
    return response.status(401).send("Invalid signature");
  }
  const event = request.body;
  if (event?.type === "PAYMENT_SUCCESS_WEBHOOK") {
    const orderId = String(event.data?.order?.order_id || "");
    if (/^[A-Za-z0-9_-]{3,45}$/.test(orderId)) {
      try {
        await verifyCashfreeOrder(orderId, null);
      } catch (error) {
        logger.error("Could not reconcile Cashfree webhook", { orderId, message: error.message });
        return response.status(500).send("Payment reconciliation failed");
      }
    }
  }
  return response.status(200).send("OK");
}));

async function notifyStaffOfOrder(order, orderId) {
  if (!order || order.status !== "RECEIVED" || !order.branchId) return;
  const isPayOnDelivery = order.paymentMethod === "Pay on delivery";
  if (isPayOnDelivery && order.paymentStatus !== "UNPAID") return;
  if (!isPayOnDelivery && order.paymentStatus !== "PAID") return;

  const users = getFirestore().collection("users");
  const [branchUsers, administrators] = await Promise.all([
    users.where("branchId", "==", order.branchId).get(),
    users.where("role", "==", "ADMIN").get(),
  ]);

  const messages = [];
  const recipients = new Map();
  for (const user of branchUsers.docs) {
    if (user.get("role") === "STAFF") recipients.set(user.id, user);
  }
  for (const admin of administrators.docs) recipients.set(admin.id, admin);

  for (const user of recipients.values()) {
    const tokens = user.get("orderAlertFcmTokens") || user.get("staffFcmTokens");
    if (!Array.isArray(tokens)) continue;
    for (const token of new Set(tokens.filter((value) => typeof value === "string" && value))) {
      messages.push({
        token,
        data: {
          type: "NEW_ORDER",
          orderId,
          recipientUid: user.id,
          staffUid: user.id,
          recipientRole: user.get("role"),
        },
        android: {
          priority: "high",
          ttl: 60 * 60 * 1000,
        },
      });
    }
  }

  if (messages.length === 0) {
    logger.info("No registered Staff or Admin devices for new order", { orderId });
    return;
  }

  for (let offset = 0; offset < messages.length; offset += 500) {
    const batch = messages.slice(offset, offset + 500);
    const result = await getMessaging().sendEach(batch);
    logger.info("New-order alerts sent", {
      orderId,
      successCount: result.successCount,
      failureCount: result.failureCount,
    });
  }
}

exports.notifyStaffOfNewOrder = onDocumentCreated("orders/{orderId}", withTelemetry("notifyStaffOfNewOrder", async (event) => {
  return notifyStaffOfOrder(event.data?.data(), event.params.orderId);
}));

exports.notifyStaffOfPaidOrder = onDocumentUpdated("orders/{orderId}", withTelemetry("notifyStaffOfPaidOrder", async (event) => {
  const before = event.data?.before.data();
  const after = event.data?.after.data();
  if (before?.status !== "PAYMENT_PENDING" || after?.status !== "RECEIVED" || after?.paymentStatus !== "PAID") return;
  return notifyStaffOfOrder(after, event.params.orderId);
}));

exports.notifyCustomerOfOrderUpdate = onDocumentUpdated("orders/{orderId}", withTelemetry("notifyCustomerOfOrderUpdate", async (event) => {
  const before = event.data?.before.data();
  const after = event.data?.after.data();
  if (!after?.userId || !after.status || before?.status === after.status) return;

  const customer = await getFirestore().collection("users").doc(after.userId).get();
  const tokens = customer.get("customerOrderFcmTokens");
  if (!Array.isArray(tokens) || tokens.length === 0) return;

  const messages = [...new Set(tokens.filter((token) => typeof token === "string" && token))].map((token) => ({
    token,
    data: {
      type: "ORDER_STATUS",
      orderId: event.params.orderId,
      recipientUid: after.userId,
      status: after.status,
    },
    android: { priority: "high", ttl: 60 * 60 * 1000 },
  }));
  for (let offset = 0; offset < messages.length; offset += 500) {
    const result = await getMessaging().sendEach(messages.slice(offset, offset + 500));
    logger.info("Customer order status alerts sent", {
      status: after.status,
      successCount: result.successCount,
      failureCount: result.failureCount,
    });
  }
}));
