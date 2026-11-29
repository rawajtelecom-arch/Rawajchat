const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue, Timestamp } = require("firebase-admin/firestore");
const { getFunctions } = require("firebase-admin/functions");
const { onDocumentCreated, onDocumentUpdated } = require("firebase-functions/v2/firestore");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { onTaskDispatched } = require("firebase-functions/v2/tasks");
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const logger = require("firebase-functions/logger");

initializeApp();

const DATABASE_ID = "ai-studio-android-rawjchat-ffaa7161-5ae6-4a5f-bb7b-6402f645af46";
const REGION = "europe-west2";
const DISPATCH_QUEUE = "deliverScheduledMessage";
const AUTO_DELETE_QUEUE = "deleteExpiredMessage";
const MAX_AUTO_DELETE_SECONDS = 30 * 24 * 60 * 60; // 30 days
const MAX_TASK_HORIZON_MS = 29 * 24 * 60 * 60 * 1000; // Cloud Tasks 30-day max horizon

const db = getFirestore(DATABASE_ID);

function buildLastMessagePreview(msg) {
  const trimmedText = typeof msg.text === "string" ? msg.text.trim() : "";
  if (trimmedText.length > 0) {
    return trimmedText.slice(0, 110);
  }
  switch (msg.mediaType) {
    case "image":
      return "📷 صورة مرفقة";
    case "video":
      return "🎬 مقطع فيديو";
    case "audio":
      return "🎤 رسالة صوتية";
    case "document": {
      const name = typeof msg.fileName === "string" && msg.fileName.trim().length > 0
        ? msg.fileName.trim()
        : "مستند مرفق";
      return `📄 ${name}`.slice(0, 110);
    }
    case "gif":
      return "🎞️ صورة متحركة GIF";
    default:
      return "رسالة مجدولة";
  }
}

/**
 * Atomically promotes a due PENDING scheduled message into rooms/{roomId}/messages/{scheduleId}.
 * Uses deterministic message ID = scheduleId so Cloud Tasks, scheduled sweeps, or fallback calls
 * are strictly idempotent (exactly-once delivery).
 */
async function deliverScheduledMessageTransaction(roomId, scheduleId) {
  const roomRef = db.collection("rooms").doc(roomId);
  const schedRef = roomRef.collection("scheduled_messages").doc(scheduleId);
  const msgRef = roomRef.collection("messages").doc(scheduleId);

  return db.runTransaction(async (tx) => {
    const schedSnap = await tx.get(schedRef);
    if (!schedSnap.exists) {
      return { outcome: "NOT_FOUND" };
    }

    const sched = schedSnap.data();
    if (!sched || sched.status !== "PENDING") {
      return { outcome: "ALREADY_PROCESSED", status: sched?.status || "UNKNOWN" };
    }

    const scheduledMillis = sched.scheduledAt?.toMillis?.() ?? 0;
    const nowMillis = Date.now();
    if (scheduledMillis > nowMillis + 5000) {
      return { outcome: "NOT_DUE_YET", scheduledMillis };
    }

    const roomSnap = await tx.get(roomRef);
    if (!roomSnap.exists) {
      tx.update(schedRef, {
        status: "FAILED",
        failureReason: "ROOM_NOT_FOUND",
        updatedAt: FieldValue.serverTimestamp(),
      });
      return { outcome: "FAILED_ROOM_MISSING" };
    }

    const room = roomSnap.data();
    const isPublic = room.visibility === "public";
    const roomMembers = Array.isArray(room.memberUids) ? room.memberUids : [];
    const roomModerators = Array.isArray(room.moderatorUids) ? room.moderatorUids : [];

    if (!isPublic && !roomMembers.includes(sched.senderId)) {
      tx.update(schedRef, {
        status: "FAILED",
        failureReason: "SENDER_NOT_MEMBER",
        updatedAt: FieldValue.serverTimestamp(),
      });
      return { outcome: "FAILED_NOT_MEMBER" };
    }

    const isModerator = room.ownerId === sched.senderId || roomModerators.includes(sched.senderId);
    if (room.readOnly === true && !isModerator) {
      tx.update(schedRef, {
        status: "FAILED",
        failureReason: "ROOM_READ_ONLY",
        updatedAt: FieldValue.serverTimestamp(),
      });
      return { outcome: "FAILED_READ_ONLY" };
    }

    const safeMembers = Array.from(new Set([...roomMembers, sched.senderId])).slice(0, 50);
    const roomAutoDeleteSeconds = Number.isInteger(room.autoDeleteAfterReadSeconds) &&
      room.autoDeleteAfterReadSeconds > 0 &&
      room.autoDeleteAfterReadSeconds <= MAX_AUTO_DELETE_SECONDS
      ? room.autoDeleteAfterReadSeconds
      : 0;

    const messagePayload = {
      roomId,
      roomVisibility: room.visibility || sched.roomVisibility || "public",
      memberUids: safeMembers,
      senderId: sched.senderId,
      senderHandle: sched.senderHandle,
      senderDisplayName: sched.senderDisplayName,
      senderAvatarColor: sched.senderAvatarColor || "#00BFA6",
      text: sched.text || "",
      mediaType: sched.mediaType || "none",
      mediaPayload: sched.mediaPayload || "",
      mediaWidth: Number.isFinite(sched.mediaWidth) ? sched.mediaWidth : 0,
      mediaHeight: Number.isFinite(sched.mediaHeight) ? sched.mediaHeight : 0,
      mediaDurationMs: Number.isFinite(sched.mediaDurationMs) ? sched.mediaDurationMs : 0,
      mediaSizeLabel: sched.mediaSizeLabel || "",
      mediaUrl: sched.mediaUrl || "",
      deliveryStatus: "SENT",
      readByUids: [sched.senderId],
      reactions: {},
      edited: false,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    };

    if (roomAutoDeleteSeconds > 0) {
      messagePayload.autoDeleteAfterReadSeconds = roomAutoDeleteSeconds;
    }
    if (sched.localMediaUri) messagePayload.localMediaUri = sched.localMediaUri;
    if (sched.fileName) messagePayload.fileName = sched.fileName;
    if (sched.fileMimeType) messagePayload.fileMimeType = sched.fileMimeType;
    if (sched.linkPreview) messagePayload.linkPreview = sched.linkPreview;
    if (sched.replyTo) messagePayload.replyTo = sched.replyTo;

    tx.set(msgRef, messagePayload);
    tx.update(roomRef, {
      lastMessagePreview: buildLastMessagePreview(sched),
      lastSenderHandle: sched.senderHandle,
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.update(schedRef, {
      status: "SENT",
      dispatchedMessageId: scheduleId,
      dispatchedBy: "cloud_function",
      failureReason: "",
      sentAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    return { outcome: "DISPATCHED", messageId: scheduleId };
  });
}

/**
 * Transactionally deletes an expired auto-delete message once its autoDeleteAt timestamp is reached,
 * and updates the parent room's lastMessagePreview if the expired message was the latest message.
 */
async function deleteExpiredMessageTransaction(roomId, messageId) {
  const roomRef = db.collection("rooms").doc(roomId);
  const msgRef = roomRef.collection("messages").doc(messageId);

  return db.runTransaction(async (tx) => {
    const msgSnap = await tx.get(msgRef);
    if (!msgSnap.exists) {
      return { outcome: "ALREADY_DELETED" };
    }

    const msg = msgSnap.data() || {};
    const autoDeleteMillis = msg.autoDeleteAt?.toMillis?.() ?? 0;
    if (autoDeleteMillis <= 0) {
      return { outcome: "NO_EXPIRATION_SET" };
    }

    const nowMillis = Date.now();
    if (autoDeleteMillis > nowMillis + 3000) {
      return { outcome: "NOT_DUE_YET", autoDeleteMillis };
    }

    const roomSnap = await tx.get(roomRef);
    let nextPreview = null;
    if (roomSnap.exists) {
      const latestSnap = await tx.get(
        roomRef.collection("messages").orderBy("createdAt", "desc").limit(2)
      );
      const topDoc = latestSnap.docs[0];
      if (topDoc && topDoc.id === messageId) {
        const fallbackDoc = latestSnap.docs[1];
        if (fallbackDoc) {
          const fallbackData = fallbackDoc.data() || {};
          nextPreview = {
            lastMessagePreview: buildLastMessagePreview(fallbackData),
            lastSenderHandle: fallbackData.senderHandle || "",
          };
        } else {
          nextPreview = {
            lastMessagePreview: "تم حذف الرسالة تلقائياً بعد القراءة",
            lastSenderHandle: roomSnap.get("ownerHandle") || "",
          };
        }
      }
    }

    tx.delete(msgRef);
    if (nextPreview) {
      tx.update(roomRef, {
        lastMessagePreview: nextPreview.lastMessagePreview,
        lastSenderHandle: nextPreview.lastSenderHandle,
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    return { outcome: "DELETED", messageId };
  });
}

async function enqueueAutoDeleteTask(roomId, messageId, autoDeleteAtTimestamp) {
  const targetMillis = autoDeleteAtTimestamp?.toMillis?.() ?? 0;
  if (targetMillis <= 0) return;

  const nowMillis = Date.now();
  if (targetMillis - nowMillis > MAX_TASK_HORIZON_MS) {
    logger.info("Auto-delete beyond Cloud Tasks 30d horizon; deferred to cron sweep", {
      roomId,
      messageId,
      autoDeleteAtIso: new Date(targetMillis).toISOString(),
    });
    return;
  }

  const scheduleTime = new Date(Math.max(targetMillis, nowMillis + 1000));
  const queue = getFunctions().taskQueue(AUTO_DELETE_QUEUE);
  await queue.enqueue(
    { roomId, messageId },
    {
      scheduleTime,
      dispatchDeadlineSeconds: 60,
    }
  );
}

async function enqueueDispatchTask(roomId, scheduleId, scheduledAtTimestamp) {
  const targetMillis = scheduledAtTimestamp?.toMillis?.() ?? Date.now();
  const nowMillis = Date.now();
  if (targetMillis - nowMillis > MAX_TASK_HORIZON_MS) {
    // Messages scheduled >29 days ahead are picked up by sweepDueScheduledMessages cron.
    logger.info("Scheduled beyond Cloud Tasks 30d horizon; deferred to cron sweep", {
      roomId,
      scheduleId,
      scheduledAtIso: new Date(targetMillis).toISOString(),
    });
    return;
  }

  const scheduleTime = new Date(Math.max(targetMillis, nowMillis + 1000));
  const queue = getFunctions().taskQueue(DISPATCH_QUEUE);
  await queue.enqueue(
    { roomId, scheduleId },
    {
      scheduleTime,
      dispatchDeadlineSeconds: 60,
    }
  );
}

/**
 * Trigger 1: When a scheduled message document is created, enqueue a Cloud Task for its exact time.
 */
exports.onScheduledMessageCreated = onDocumentCreated(
  {
    document: "rooms/{roomId}/scheduled_messages/{scheduleId}",
    database: DATABASE_ID,
    region: REGION,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const data = snap.data();
    if (!data || data.status !== "PENDING") return;

    const { roomId, scheduleId } = event.params;
    await enqueueDispatchTask(roomId, scheduleId, data.scheduledAt);
    logger.info("Enqueued scheduled message task", { roomId, scheduleId });
  }
);

/**
 * Trigger 2: When a PENDING scheduled message is rescheduled, enqueue an updated Cloud Task.
 */
exports.onScheduledMessageUpdated = onDocumentUpdated(
  {
    document: "rooms/{roomId}/scheduled_messages/{scheduleId}",
    database: DATABASE_ID,
    region: REGION,
  },
  async (event) => {
    const before = event.data?.before?.data();
    const after = event.data?.after?.data();
    if (!before || !after || after.status !== "PENDING") return;

    const prevMs = before.scheduledAt?.toMillis?.() ?? 0;
    const nextMs = after.scheduledAt?.toMillis?.() ?? 0;
    if (prevMs === nextMs) return;

    const { roomId, scheduleId } = event.params;
    await enqueueDispatchTask(roomId, scheduleId, after.scheduledAt);
    logger.info("Re-enqueued rescheduled message task", { roomId, scheduleId });
  }
);

/**
 * Cloud Task worker: executes exact-time scheduled message delivery.
 */
exports.deliverScheduledMessage = onTaskDispatched(
  {
    region: REGION,
    retryConfig: {
      maxAttempts: 3,
      minBackoffSeconds: 10,
    },
    rateLimits: {
      maxConcurrentDispatches: 25,
    },
  },
  async (req) => {
    const { roomId, scheduleId } = req.data || {};
    if (!roomId || !scheduleId) {
      logger.warn("Missing roomId or scheduleId in task payload");
      return;
    }
    const result = await deliverScheduledMessageTransaction(roomId, scheduleId);
    logger.info("deliverScheduledMessage processed", { roomId, scheduleId, ...result });
  }
);

/**
 * Scheduled Cloud Scheduler safety sweep: every 1 minute dispatches any due PENDING messages.
 */
exports.sweepDueScheduledMessages = onSchedule(
  {
    schedule: "every 1 minutes",
    region: REGION,
    timeZone: "UTC",
  },
  async () => {
    const now = Timestamp.now();
    const dueSnap = await db
      .collectionGroup("scheduled_messages")
      .where("status", "==", "PENDING")
      .where("scheduledAt", "<=", now)
      .limit(100)
      .get();

    if (dueSnap.empty) return;

    const results = await Promise.allSettled(
      dueSnap.docs.map((doc) => {
        const roomRef = doc.ref.parent.parent;
        const roomId = roomRef ? roomRef.id : doc.get("roomId");
        return deliverScheduledMessageTransaction(roomId, doc.id);
      })
    );
    logger.info("sweepDueScheduledMessages finished", {
      scanned: dueSnap.size,
      fulfilled: results.filter((r) => r.status === "fulfilled").length,
    });
  }
);

/**
 * HTTPS Callable helper for immediate dispatch or manual flush by the message sender.
 */
exports.dispatchScheduledMessageNow = onCall(
  { region: REGION },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Authentication required.");
    }
    const { roomId, scheduleId } = request.data || {};
    if (typeof roomId !== "string" || typeof scheduleId !== "string" || !roomId || !scheduleId) {
      throw new HttpsError("invalid-argument", "roomId and scheduleId are required.");
    }

    const schedSnap = await db
      .collection("rooms")
      .doc(roomId)
      .collection("scheduled_messages")
      .doc(scheduleId)
      .get();

    if (!schedSnap.exists) {
      throw new HttpsError("not-found", "Scheduled message not found.");
    }
    if (schedSnap.get("senderId") !== request.auth.uid) {
      throw new HttpsError("permission-denied", "Only the sender can dispatch this scheduled message.");
    }

    return deliverScheduledMessageTransaction(roomId, scheduleId);
  }
);

/**
 * Trigger: When a message with autoDeleteAfterReadSeconds > 0 is first read by a recipient,
 * computes and persists autoDeleteAt (if not already set by client) and enqueues a Cloud Task
 * to delete the message from Firestore when its TTL expires (e.g. 5 minutes after read).
 */
exports.onMessageReadAutoDelete = onDocumentUpdated(
  {
    document: "rooms/{roomId}/messages/{messageId}",
    database: DATABASE_ID,
    region: REGION,
  },
  async (event) => {
    const before = event.data?.before?.data();
    const after = event.data?.after?.data();
    if (!before || !after) return;

    const ttlSeconds = Number.isInteger(after.autoDeleteAfterReadSeconds)
      ? after.autoDeleteAfterReadSeconds
      : 0;
    if (ttlSeconds <= 0 || ttlSeconds > MAX_AUTO_DELETE_SECONDS) return;

    const { roomId, messageId } = event.params;

    // Case 1: Client already wrote autoDeleteAt on first read -> schedule exact-time Cloud Task
    if (!before.autoDeleteAt && after.autoDeleteAt) {
      await enqueueAutoDeleteTask(roomId, messageId, after.autoDeleteAt);
      logger.info("Enqueued auto-delete task from client autoDeleteAt", {
        roomId,
        messageId,
        ttlSeconds,
      });
      return;
    }

    // Case 2: Message transitioned to READ without autoDeleteAt -> compute authoritatively & enqueue
    if (after.autoDeleteAt) return;

    const readByOther =
      Array.isArray(after.readByUids) &&
      after.readByUids.some((uid) => typeof uid === "string" && uid !== after.senderId);
    const readReceiptTimes =
      after.readReceipts && typeof after.readReceipts === "object"
        ? Object.entries(after.readReceipts)
            .filter(([uid]) => uid !== after.senderId)
            .map(([, ts]) => ts?.toMillis?.() ?? 0)
            .filter((ms) => ms > 0)
        : [];
    const hasRecipientRead =
      after.deliveryStatus === "READ" && (readByOther || readReceiptTimes.length > 0);
    if (!hasRecipientRead) return;

    const firstReadMillis =
      readReceiptTimes.length > 0 ? Math.min(...readReceiptTimes) : Date.now();
    const expireAt = Timestamp.fromMillis(firstReadMillis + ttlSeconds * 1000);
    const msgRef = db.collection("rooms").doc(roomId).collection("messages").doc(messageId);

    const assignedExpireAt = await db.runTransaction(async (tx) => {
      const snap = await tx.get(msgRef);
      if (!snap.exists) return null;
      const current = snap.data() || {};
      if (current.autoDeleteAt) return null;
      tx.update(msgRef, {
        autoDeleteAt: expireAt,
        updatedAt: FieldValue.serverTimestamp(),
      });
      return expireAt;
    });

    if (assignedExpireAt) {
      await enqueueAutoDeleteTask(roomId, messageId, assignedExpireAt);
      logger.info("Assigned autoDeleteAt and enqueued auto-delete task", {
        roomId,
        messageId,
        ttlSeconds,
        autoDeleteAtIso: assignedExpireAt.toDate().toISOString(),
      });
    }
  }
);

/**
 * Cloud Task worker: executes exact-second deletion of a read message whose auto-delete timer expired.
 */
exports.deleteExpiredMessage = onTaskDispatched(
  {
    region: REGION,
    retryConfig: {
      maxAttempts: 3,
      minBackoffSeconds: 10,
    },
    rateLimits: {
      maxConcurrentDispatches: 25,
    },
  },
  async (req) => {
    const { roomId, messageId } = req.data || {};
    if (!roomId || !messageId) {
      logger.warn("Missing roomId or messageId in auto-delete task payload");
      return;
    }
    const result = await deleteExpiredMessageTransaction(roomId, messageId);
    logger.info("deleteExpiredMessage processed", { roomId, messageId, ...result });
  }
);

/**
 * Scheduled Cloud Scheduler safety sweep: every 1 minute deletes any messages whose autoDeleteAt <= now.
 */
exports.sweepExpiredMessages = onSchedule(
  {
    schedule: "every 1 minutes",
    region: REGION,
    timeZone: "UTC",
  },
  async () => {
    const now = Timestamp.now();
    const expiredSnap = await db
      .collectionGroup("messages")
      .where("autoDeleteAt", "<=", now)
      .limit(100)
      .get();

    if (expiredSnap.empty) return;

    const results = await Promise.allSettled(
      expiredSnap.docs.map((doc) => {
        const roomRef = doc.ref.parent.parent;
        const roomId = roomRef ? roomRef.id : doc.get("roomId");
        return deleteExpiredMessageTransaction(roomId, doc.id);
      })
    );
    logger.info("sweepExpiredMessages finished", {
      scanned: expiredSnap.size,
      fulfilled: results.filter((r) => r.status === "fulfilled").length,
    });
  }
);

/**
 * HTTPS Callable helper for flushing expired messages in a room on demand.
 */
exports.flushExpiredMessagesNow = onCall(
  { region: REGION },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Authentication required.");
    }
    const { roomId } = request.data || {};
    if (typeof roomId !== "string" || !roomId) {
      throw new HttpsError("invalid-argument", "roomId is required.");
    }

    const roomSnap = await db.collection("rooms").doc(roomId).get();
    if (!roomSnap.exists) {
      throw new HttpsError("not-found", "Room not found.");
    }
    const room = roomSnap.data() || {};
    const members = Array.isArray(room.memberUids) ? room.memberUids : [];
    if (room.visibility !== "public" && !members.includes(request.auth.uid)) {
      throw new HttpsError("permission-denied", "Only room members can flush expired messages.");
    }

    const now = Timestamp.now();
    const expiredSnap = await db
      .collection("rooms")
      .doc(roomId)
      .collection("messages")
      .where("autoDeleteAt", "<=", now)
      .limit(50)
      .get();

    if (expiredSnap.empty) {
      return { deletedCount: 0 };
    }

    const outcomes = await Promise.all(
      expiredSnap.docs.map((doc) => deleteExpiredMessageTransaction(roomId, doc.id))
    );
    return {
      deletedCount: outcomes.filter((r) => r.outcome === "DELETED").length,
    };
  }
);

