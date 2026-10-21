/**
 * 家族への確認通知の計画（純関数）。
 *
 * 「異常通知」ではなく「確認通知」。生活の事実を穏やかに伝え、健康・生存・安否の語は使わない。
 * 同じ日・同じ枠（slotKey）・同じ種類は dedupeKey で 1 回だけ（notifications/{dedupeKey}）。
 */
import { CARE_TYPES, type CareType } from "./careType";
import { dedupeKey, evaluateRoutine, isWithinNotifyWindow } from "./routine";
import { DEFAULT_ROUTINES, deviceSyncOf } from "./summary";
import type { Routine } from "./routine";

export type NotificationKind = "routine_unconfirmed" | "sync_unconfirmed";

export interface PlannedNotification {
  dedupeKey: string;
  kind: NotificationKind;
  /** 枠の識別子（"meal_1" など）。sync_unconfirmed は "device" */
  routineId: string;
  localDate: string;
  /** 通知本文（そのまま FCM で送る） */
  message: string;
}

export interface PlanInput {
  localDate: string;
  routines: Partial<Record<CareType, Routine>>;
  /** その日に記録済みの枠の識別子（careEvents.routineId） */
  recorded: ReadonlySet<string>;
  /** グループの timezone での 0 時からの分 */
  nowMinutes: number;
  elderLastSeenAt: Date | null;
  now: Date;
}

/** 種別ごとの「未確認」の文面。否定形・命令形を避け、健康・生存の語を使わない（「記録が届いていない」という事実だけ。お薬も同じ） */
export const ROUTINE_MESSAGES: Record<CareType, string> = {
  wake: "朝が、いつもよりゆっくりみたいです。",
  meal: "ごはんの記録が、まだ届いていません。",
  walk: "お散歩の記録が、まだ届いていません。",
  sleep: "おやすみの記録が、まだ届いていません。",
  medicine: "お薬の記録が、まだ届いていません。",
};

export const SYNC_MESSAGE = "今日はまだアプリと連絡が取れていません。よければ声をかけてみてください。";

export function planNotifications(input: PlanInput): PlannedNotification[] {
  if (!isWithinNotifyWindow(input.nowMinutes)) {
    return [];
  }

  const planned: PlannedNotification[] = [];
  let anyPending = false;

  for (const type of CARE_TYPES) {
    const routine = input.routines[type] ?? DEFAULT_ROUTINES[type];
    for (const evaluation of evaluateRoutine(routine, input.nowMinutes, input.recorded)) {
      if (evaluation.status === "waiting" || evaluation.status === "unconfirmed") {
        anyPending = true;
      }
      if (evaluation.status === "unconfirmed") {
        planned.push({
          dedupeKey: dedupeKey(input.localDate, evaluation.slotKey, "routine_unconfirmed"),
          kind: "routine_unconfirmed",
          routineId: evaluation.slotKey,
          localDate: input.localDate,
          message: ROUTINE_MESSAGES[type],
        });
      }
    }
  }

  // 端末と連絡が取れていないのは通信の話であり、健康の話ではない。
  // 予定が何も待たれていない日（全部 done か無効）には送らない。
  if (anyPending && deviceSyncOf(input.elderLastSeenAt, input.now) === "unknown") {
    planned.push({
      dedupeKey: dedupeKey(input.localDate, "device", "sync_unconfirmed"),
      kind: "sync_unconfirmed",
      routineId: "device",
      localDate: input.localDate,
      message: SYNC_MESSAGE,
    });
  }

  return planned;
}

/** notifications の state。resolved は「通知後に該当の記録が届いた／端末と連絡が取れた」 */
export type NotificationState = "pending" | "sent" | "failed" | "resolved";

export interface StoredNotification {
  id: string;
  kind: NotificationKind;
  routineId: string;
  state: NotificationState;
}

/**
 * 解消してよい通知の ID を返す（F-08）。
 * - routine_unconfirmed: その枠が done になった
 * - sync_unconfirmed:    端末と連絡が取れた（deviceSync が synced）
 * pending / resolved は対象外。再送はしない（dedupeKey は変わらない）。
 * resolved から戻すことはしない。careEvents は作成後 10 分だけ本人が取り消せるが、
 * その場合も「通知後に一度届いた」事実は残してよい。
 */
export function pickResolvable(
  notifications: readonly StoredNotification[],
  routineStatus: Partial<Record<string, string>>,
  deviceSync: string,
): string[] {
  const ids: string[] = [];
  for (const n of notifications) {
    if (n.state !== "sent" && n.state !== "failed") continue;
    if (n.kind === "routine_unconfirmed" && routineStatus[n.routineId] === "done") {
      ids.push(n.id);
    } else if (n.kind === "sync_unconfirmed" && deviceSync === "synced") {
      ids.push(n.id);
    }
  }
  return ids;
}
