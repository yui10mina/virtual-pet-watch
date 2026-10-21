/**
 * checkRoutines の本体。15 分ごとに全グループを見て、確認通知が必要なものだけ 1 回送る。
 *
 * 1. グループごとに routines・当日の careEvents・高齢者端末のハートビートを読む
 * 2. planNotifications で送るべき通知（dedupeKey 付き）を出す
 * 3. notifications/{dedupeKey} を「無ければ作る」トランザクションで作成。作れたときだけ FCM を送る
 *    送信で例外が出ても state を failed に確定させ、同じグループの残りの処理は続ける
 *    （再送はしない。「確認通知は一度だけ」であり、通知の連発を避ける）
 * 4. dailySummaries を再計算して、家族画面の「確認待ち」を時間経過に合わせて更新する
 *    1 で読んだ値を渡し、同じデータを二度読まない
 */
import { FieldValue, Timestamp, type Firestore } from "firebase-admin/firestore";
import type { Messaging } from "firebase-admin/messaging";
import { logger } from "firebase-functions";
import { isCareType } from "./domain/careType";
import { parseSlotKey } from "./domain/routine";
import { planNotifications, type PlannedNotification } from "./domain/notify";
import { localDateString, localMinutes } from "./domain/time";
import { readElderLastSeen, readEventsOn, readFamilyTokens, readRoutines, timeZoneOf } from "./readers";
import { recomputeDailySummary } from "./summaryWriter";

/**
 * notifications の保存日数（Firestore TTL ポリシー: ttlAt）。
 * app の FirestoreFields.RETENTION_DAYS、docs/security.md §8 と同時に変えること。
 */
const RETENTION_DAYS = 90;

export interface CheckResult {
  groups: number;
  created: number;
  sent: number;
}

export async function runRoutineCheck(db: Firestore, messaging: Messaging, now: Date): Promise<CheckResult> {
  const groups = await db.collection("groups").get();
  const result: CheckResult = { groups: groups.size, created: 0, sent: 0 };

  for (const groupSnap of groups.docs) {
    const groupId = groupSnap.id;
    try {
      const timeZone = timeZoneOf(groupSnap.data());
      const localDate = localDateString(now, timeZone);
      const nowMinutes = localMinutes(now, timeZone);

      const [routines, events, elderLastSeenAt] = await Promise.all([
        readRoutines(groupSnap.ref, groupId),
        readEventsOn(groupSnap.ref, localDate),
        readElderLastSeen(db, groupId),
      ]);
      // 枠の識別子（careEvents.routineId）。無い・種別と食い違う古い記録は type（先頭の枠）。summary.ts と同じ扱い
      const recorded = new Set<string>();
      for (const event of events) {
        if (!isCareType(event.type)) continue;
        const key = event.routineId ? parseSlotKey(event.routineId) : null;
        recorded.add(key && key.type === event.type ? (event.routineId as string) : event.type);
      }

      const planned = planNotifications({ localDate, routines, recorded, nowMinutes, elderLastSeenAt, now });
      for (const notification of planned) {
        const created = await createIfAbsent(db, groupId, notification, now);
        if (!created) continue;
        result.created += 1;
        try {
          result.sent += await sendToFamily(db, messaging, groupId, notification);
        } catch (error) {
          // pending のまま残すと「作られたが結果不明」になるので failed に確定させる
          logger.error("notification send failed", { groupId, dedupeKey: notification.dedupeKey, error: String(error) });
          await markFailed(db, groupId, notification.dedupeKey, error);
        }
      }

      // 時間の経過で waiting → unconfirmed に変わるので、記録が無い日でも要約を更新する
      await recomputeDailySummary(db, groupId, localDate, now, { timeZone, routines, events, elderLastSeenAt });
    } catch (error) {
      // 1 グループの失敗で他のグループを止めない
      logger.error("checkRoutines failed for group", { groupId, error: String(error) });
    }
  }
  return result;
}

/** notifications/{dedupeKey} を無ければ作る。作れたら true（この呼び出しが送信担当）。 */
async function createIfAbsent(db: Firestore, groupId: string, n: PlannedNotification, now: Date): Promise<boolean> {
  const ref = db.collection("groups").doc(groupId).collection("notifications").doc(n.dedupeKey);
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (snap.exists) return false;
    tx.set(ref, {
      dedupeKey: n.dedupeKey,
      kind: n.kind,
      routineId: n.routineId,
      localDate: n.localDate,
      message: n.message,
      state: "pending",
      recipientCount: 0,
      createdAt: FieldValue.serverTimestamp(),
      ttlAt: Timestamp.fromMillis(now.getTime() + RETENTION_DAYS * 24 * 60 * 60 * 1000),
    });
    return true;
  });
}

async function markFailed(db: Firestore, groupId: string, key: string, error: unknown): Promise<void> {
  const ref = db.collection("groups").doc(groupId).collection("notifications").doc(key);
  try {
    await ref.update({ state: "failed", recipientCount: 0, sentAt: FieldValue.serverTimestamp(), error: String(error) });
  } catch (updateError) {
    logger.error("could not mark notification failed", { groupId, dedupeKey: key, error: String(updateError) });
  }
}

/**
 * 家族端末へ送り、結果を notifications に記録する。無効なトークンは端末から外す。
 *
 * data-only で送る（notification ブロックを付けない）。notification 付きだとアプリが
 * 背面のとき OS が既定の見た目で表示し、端末側 FcmService の通知 ID（dedupeKey）や
 * タップ遷移が効かない。表示は常に FcmService が組み立てる。
 */
async function sendToFamily(
  db: Firestore,
  messaging: Messaging,
  groupId: string,
  n: PlannedNotification,
): Promise<number> {
  const ref = db.collection("groups").doc(groupId).collection("notifications").doc(n.dedupeKey);
  const tokens = await readFamilyTokens(db, groupId);
  if (tokens.length === 0) {
    await ref.update({ state: "sent", recipientCount: 0, sentAt: FieldValue.serverTimestamp() });
    logger.info("notification created but no family tokens", { groupId, dedupeKey: n.dedupeKey });
    return 0;
  }

  const response = await messaging.sendEachForMulticast({
    tokens: tokens.map((t) => t.token),
    data: {
      title: "見守り",
      message: n.message,
      kind: n.kind,
      routineId: n.routineId,
      localDate: n.localDate,
      dedupeKey: n.dedupeKey,
    },
    android: { priority: "high" },
  });

  let delivered = 0;
  const cleanups: Promise<unknown>[] = [];
  response.responses.forEach((r, i) => {
    if (r.success) {
      delivered += 1;
      return;
    }
    const code = r.error?.code ?? "";
    if (code === "messaging/registration-token-not-registered" || code === "messaging/invalid-argument") {
      cleanups.push(tokens[i].deviceRef.update({ fcmToken: FieldValue.delete() }));
    }
    logger.warn("fcm send failed", { groupId, dedupeKey: n.dedupeKey, code });
  });
  await Promise.all(cleanups);

  await ref.update({
    state: delivered > 0 ? "sent" : "failed",
    recipientCount: delivered,
    sentAt: FieldValue.serverTimestamp(),
  });
  return delivered;
}
