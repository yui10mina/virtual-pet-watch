/**
 * careEvents が変わった日の点を数え直し、pet/growth の合計に反映する。
 */
import { FieldValue, type Firestore } from "firebase-admin/firestore";
import { applyDay, pointsForDay, type Growth } from "./domain/growth";
import { localDateString } from "./domain/time";
import { timeZoneOf } from "./readers";

/** 合計が変わったら新しい合計を、変わらなければ null を返す */
export async function recomputeGrowth(
  db: Firestore,
  groupId: string,
  localDate: string,
  now: Date,
): Promise<number | null> {
  const groupRef = db.collection("groups").doc(groupId);
  const growthRef = groupRef.collection("pet").doc("growth");
  const eventsQuery = groupRef.collection("careEvents").where("localDate", "==", localDate).select("type");

  // 記録の読み取りもトランザクションに入れる。続けて押したとき、古い件数で上書きしないため
  return db.runTransaction(async (tx) => {
    const [groupSnap, growthSnap] = await tx.getAll(groupRef, growthRef);
    if (!groupSnap.exists) return null; // 参加者の削除中。作り直さない
    const eventsSnap = await tx.get(eventsQuery);

    const next = applyDay(
      toGrowth(growthSnap.data()),
      localDate,
      pointsForDay(eventsSnap.docs.map((d) => ({ type: String(d.get("type") ?? "") }))),
      localDateString(now, timeZoneOf(groupSnap.data())),
    );
    if (!next) return null;
    tx.set(growthRef, { ...next, updatedAt: FieldValue.serverTimestamp() });
    return next.points;
  });
}

function toGrowth(data: FirebaseFirestore.DocumentData | undefined): Growth {
  const days: Record<string, number> = {};
  for (const [date, points] of Object.entries(data?.days ?? {})) {
    if (typeof points === "number") days[date] = points;
  }
  return { points: typeof data?.points === "number" ? data.points : 0, days };
}
