// Functions + Firestore エミュレータでの結合確認。
//   firebase emulators:exec --only functions,firestore --project demo-vpw "node functions/scripts/emulator-smoke.mjs"
// careEvent を 1 件書き、onCareEventWritten が dailySummaries を作るまで待つ。
import { initializeApp } from "firebase-admin/app";
import { FieldValue, Timestamp, getFirestore } from "firebase-admin/firestore";

process.env.FIRESTORE_EMULATOR_HOST ??= "127.0.0.1:8080";
initializeApp({ projectId: process.env.GCLOUD_PROJECT ?? "demo-vpw" });
const db = getFirestore();

const groupId = "smoke-elder";
const localDate = "2026-09-04";
const group = db.collection("groups").doc(groupId);

await group.set({ name: "smoke", timezone: "Asia/Tokyo", createdAt: FieldValue.serverTimestamp() });
await db.collection("devices").doc(`${groupId}_inst`).set({
  uid: groupId, groupId, role: "elder", platform: "android", appVersion: "0.1.0",
  lastSeenAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp(),
});
await group.collection("careEvents").doc(`meal_${localDate}`).set({
  routineId: "meal", type: "meal", actorUid: groupId, triggerSource: "spontaneous",
  occurredAt: Timestamp.fromDate(new Date("2026-09-03T23:10:00Z")),
  createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp(),
  source: "elder_app", label: "ごはん", localDate,
  ttlAt: Timestamp.fromDate(new Date("2026-12-02T23:10:00Z")),
});

const ref = group.collection("dailySummaries").doc(localDate);
for (let i = 0; i < 30; i++) {
  const snap = await ref.get();
  if (snap.exists) {
    const d = snap.data();
    console.log("dailySummary:", JSON.stringify({
      items: d.items.map((x) => ({ type: x.type, label: x.label, syncDelaySec: x.syncDelaySec })),
      routineStatus: d.routineStatus, petState: d.petState, deviceSync: d.deviceSync,
      completedCount: d.completedCount, unconfirmedCount: d.unconfirmedCount,
    }));
    const ok = d.items.length === 1 && d.items[0].type === "meal" && d.routineStatus.meal === "done" && d.deviceSync === "synced";
    console.log(ok ? "SMOKE OK" : "SMOKE FAILED");
    process.exit(ok ? 0 : 1);
  }
  await new Promise((r) => setTimeout(r, 1000));
}
console.log("SMOKE FAILED: dailySummary not created within 30s");
process.exit(1);
