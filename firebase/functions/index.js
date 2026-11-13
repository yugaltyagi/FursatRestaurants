const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const logger = require("firebase-functions/logger");

initializeApp();

exports.notifyStaffOfNewOrder = onDocumentCreated("orders/{orderId}", async (event) => {
  const order = event.data?.data();
  if (!order || order.status !== "RECEIVED") return;

  const staff = await getFirestore()
    .collection("users")
    .where("role", "==", "STAFF")
    .get();

  const messages = [];
  for (const user of staff.docs) {
    const tokens = user.get("staffFcmTokens");
    if (!Array.isArray(tokens)) continue;
    for (const token of new Set(tokens.filter((value) => typeof value === "string" && value))) {
      messages.push({
        token,
        data: {
          type: "NEW_ORDER",
          orderId: event.params.orderId,
          staffUid: user.id,
        },
        android: {
          priority: "high",
          ttl: 60 * 60 * 1000,
        },
      });
    }
  }

  if (messages.length === 0) {
    logger.info("No registered Staff devices for new order", { orderId: event.params.orderId });
    return;
  }

  for (let offset = 0; offset < messages.length; offset += 500) {
    const batch = messages.slice(offset, offset + 500);
    const result = await getMessaging().sendEach(batch);
    logger.info("New-order alerts sent", {
      orderId: event.params.orderId,
      successCount: result.successCount,
      failureCount: result.failureCount,
    });
  }
});
