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
// F-08: 送信済みの「ごはん未確認」通知が、記録の到着で resolved になることを確認する
await group.collection("notifications").doc(`${localDate}_meal_routine_unconfirmed`).set({
  dedupeKey: `${localDate}_meal_routine_unconfirmed`, kind: "routine_unconfirmed", routineId: "meal", localDate,
  message: "x", state: "sent", recipientCount: 1, createdAt: FieldValue.serverTimestamp(),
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
    // 要約の直後に resolved が書かれるので少し待つ
    await new Promise((r) => setTimeout(r, 1500));
    const n = await group.collection("notifications").doc(`${localDate}_meal_routine_unconfirmed`).get();
    console.log("notification state:", n.get("state"));
    const ok = d.items.length === 1 && d.items[0].type === "meal" && d.routineStatus.meal === "done" && d.deviceSync === "synced"
      && n.get("state") === "resolved";
    const grown = await checkGrowth();
    console.log(ok && grown ? "SMOKE OK" : "SMOKE FAILED");
    process.exit(ok && grown ? 0 : 1);
  }
  await new Promise((r) => setTimeout(r, 1000));
}
console.log("SMOKE FAILED: dailySummary not created within 30s");
process.exit(1);

/** ペットの成長: 同時に届いた記録、とりけす、期限切れの削除で pet/growth が正しく動くか */
async function checkGrowth() {
  const today = new Intl.DateTimeFormat("sv-SE", { timeZone: "Asia/Tokyo" }).format(new Date());
  const growth = group.collection("pet").doc("growth");
  const event = (routineId, date = today) => group.collection("careEvents").doc(`${routineId}_${date}`);
  const write = (routineId, date = today) => event(routineId, date).set({
    routineId, type: routineId.split("_")[0], localDate: date, label: "x",
    occurredAt: Timestamp.now(), createdAt: FieldValue.serverTimestamp(),
  });
  const points = async () => (await growth.get()).get("points") ?? 0;
  const expectPoints = async (name, want) => {
    let got;
    for (let i = 0; i < 20; i++) {
      got = await points();
      if (got === want) break;
      await new Promise((r) => setTimeout(r, 500));
    }
    // 遅れて届いた処理が上書きしないことも見る
    await new Promise((r) => setTimeout(r, 1500));
    got = await points();
    console.log(`growth ${name}: ${got} (期待 ${want})`);
    return got === want;
  };

  const results = [];
  await Promise.all(["wake", "sleep", "wake_1", "sleep_1", "wake_2", "sleep_2", "meal", "medicine"].map((r) => write(r)));
  results.push(await expectPoints("同時に 8 件（起床・就寝は各 2 点、おくすりは 0 点）", 5));
  await write("meal");
  results.push(await expectPoints("ごはんの押し直し", 5));
  await event("meal").delete();
  results.push(await expectPoints("ごはんをとりけす", 4));
  await Promise.all(["meal", "meal_1", "meal_2", "walk", "walk_1", "walk_2"].map((r) => write(r)));
  results.push(await expectPoints("1 日の上限", 8));
  // 最初に書いた 2026-09-04 の記録は 30 日より前なので点になっておらず、消えても減らない
  await event("meal", localDate).delete();
  results.push(await expectPoints("期限切れの記録の削除", 8));
  return results.every(Boolean);
}
