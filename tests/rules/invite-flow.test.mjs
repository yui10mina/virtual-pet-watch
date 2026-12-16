// Firestore ルールの検証（Firestore エミュレータ上で実行）
//
//   firebase emulators:exec --only firestore "npm --prefix tests/rules test"
//
// アプリ（CareEventRepository / FamilyInviteRepository）が実際に書くペイロードと
// 同じ形で書き込み、ルールが「許可すべきものを許可し、拒否すべきものを拒否する」ことを確かめる。

import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, resolve } from "node:path";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from "@firebase/rules-unit-testing";
import {
  collection,
  doc,
  getDoc,
  deleteDoc,
  getDocs,
  increment,
  runTransaction,
  serverTimestamp,
  setDoc,
  Timestamp,
  updateDoc,
  writeBatch,
} from "firebase/firestore";

const here = dirname(fileURLToPath(import.meta.url));
const rules = readFileSync(resolve(here, "../../firestore.rules"), "utf8");

const ELDER = "elder-uid";
const FAMILY = "family-uid";
const OUTSIDER = "outsider-uid";
const CODE = "ABCD2345";
const TODAY = "2026-09-02";

let passed = 0;
let failed = 0;
async function check(name, fn) {
  try {
    await fn();
    passed += 1;
    console.log(`  ok   ${name}`);
  } catch (error) {
    failed += 1;
    console.log(`  FAIL ${name}\n       ${error?.message ?? error}`);
  }
}

const env = await initializeTestEnvironment({
  projectId: "virtual-pet-watch-rules-test",
  firestore: { rules },
});
await env.clearFirestore();

const asElder = env.authenticatedContext(ELDER).firestore();
const asFamily = env.authenticatedContext(FAMILY).firestore();
const asOutsider = env.authenticatedContext(OUTSIDER).firestore();
const asAnon = env.unauthenticatedContext().firestore();

const groupRef = (db) => doc(db, "groups", ELDER);
const memberRef = (db, uid) => doc(db, "groups", ELDER, "members", uid);
const profileRef = (db, uid) => doc(db, "users", uid);
const inviteRef = (db) => doc(db, "invites", CODE);
const eventRef = (db, type) => doc(db, "groups", ELDER, "careEvents", `${type}_${TODAY}`);

const careEvent = (type, actorUid = ELDER) => ({
  routineId: type,
  type,
  actorUid,
  triggerSource: "spontaneous",
  occurredAt: Timestamp.now(),
  createdAt: serverTimestamp(),
  updatedAt: serverTimestamp(),
  source: "elder_app",
  label: "ごはん",
  localDate: TODAY,
  ttlAt: Timestamp.fromMillis(Date.now() + 90 * 24 * 60 * 60 * 1000),
});

console.log("\n[1] 高齢者: 個人グループの初回作成（CareEventRepository.ensurePersonalGroup と同じバッチ）");
await check("elder が groups/members/users を1バッチで作成できる", async () => {
  const batch = writeBatch(asElder);
  batch.set(groupRef(asElder), {
    name: "個人用グループ",
    timezone: "Asia/Tokyo",
    createdAt: serverTimestamp(),
  });
  batch.set(memberRef(asElder, ELDER), {
    role: "elder",
    isAdmin: true,
    displayName: "利用者",
    joinedAt: serverTimestamp(),
  });
  batch.set(profileRef(asElder, ELDER), {
    role: "elder",
    groupId: ELDER,
    updatedAt: serverTimestamp(),
  });
  await assertSucceeds(batch.commit());
});
await check("outsider は他人の UID でグループを作れない", async () => {
  await assertFails(
    setDoc(doc(asOutsider, "groups", ELDER + "-x"), {
      name: "x",
      timezone: "Asia/Tokyo",
      createdAt: serverTimestamp(),
    })
  );
});

console.log("\n[2] 高齢者: careEvents の作成・更新");
await check("elder が正しい careEvent を作成できる", async () => {
  await assertSucceeds(setDoc(eventRef(asElder, "meal"), careEvent("meal")));
});
await check("elder が同じ ID を再 set（再タップ）できる", async () => {
  await assertSucceeds(setDoc(eventRef(asElder, "meal"), careEvent("meal")));
});
await check("type が不正な careEvent は拒否される", async () => {
  await assertFails(setDoc(eventRef(asElder, "snack"), careEvent("snack")));
});
await check("actorUid を他人にした careEvent は拒否される", async () => {
  await assertFails(setDoc(eventRef(asElder, "walk"), careEvent("walk", OUTSIDER)));
});
await check("クライアントが syncState / syncedAt を書こうとすると拒否される", async () => {
  await assertFails(setDoc(eventRef(asElder, "wake"), { ...careEvent("wake"), syncState: "synced" }));
  await assertFails(setDoc(eventRef(asElder, "wake"), { ...careEvent("wake"), syncedAt: serverTimestamp() }));
});
await check("ttlAt が無い、occurredAt より前、または 91 日より先の careEvent は拒否される", async () => {
  const { ttlAt, ...noTtl } = careEvent("walk");
  await assertFails(setDoc(eventRef(asElder, "walk"), noTtl));
  await assertFails(setDoc(eventRef(asElder, "walk"), { ...careEvent("walk"), ttlAt: Timestamp.fromMillis(0) }));
  await assertFails(setDoc(eventRef(asElder, "walk"),
    { ...careEvent("walk"), ttlAt: Timestamp.fromMillis(Date.now() + 100 * 24 * 60 * 60 * 1000) }));
});
await check("2 つ目以降の枠の記録は routineId と ID を揃える（meal_1_<date>）", async () => {
  await assertSucceeds(setDoc(doc(asElder, "groups", ELDER, "careEvents", `meal_1_${TODAY}`),
    { ...careEvent("meal"), routineId: "meal_1" }));
  // ID と routineId が食い違う、routineId の形式が違う
  await assertFails(setDoc(doc(asElder, "groups", ELDER, "careEvents", `meal_1_${TODAY}`),
    { ...careEvent("meal"), routineId: "meal_2" }));
  await assertFails(setDoc(doc(asElder, "groups", ELDER, "careEvents", `meal_9_${TODAY}`),
    { ...careEvent("meal"), routineId: "meal_9" }));
  await assertFails(setDoc(doc(asElder, "groups", ELDER, "careEvents", `walk_1_${TODAY}`),
    { ...careEvent("meal"), routineId: "walk_1" }));
});
await check("おくすり（medicine）を記録できる", async () => {
  await assertSucceeds(setDoc(eventRef(asElder, "medicine"), careEvent("medicine")));
});
await check("createdAt / updatedAt を端末時刻にした記録は作れない（取り消しの 10 分の起点を偽れない）", async () => {
  const future = Timestamp.fromMillis(Date.now() + 60 * 60 * 1000);
  await assertFails(setDoc(eventRef(asElder, "walk"), { ...careEvent("walk"), createdAt: future }));
  await assertFails(setDoc(eventRef(asElder, "walk"), { ...careEvent("walk"), createdAt: Timestamp.now() }));
  await assertFails(setDoc(eventRef(asElder, "walk"), { ...careEvent("walk"), updatedAt: future }));
  await assertSucceeds(setDoc(eventRef(asElder, "walk"), careEvent("walk")));
});
await check("未ログインは careEvents を読めない", async () => {
  await assertFails(getDoc(eventRef(asAnon, "meal")));
});

console.log("\n[3] 招待コードの発行（FamilyInviteRepository.createInvite）");
const invitePayload = {
  groupId: ELDER,
  createdBy: ELDER,
  role: "family",
  status: "active",
  expiresAt: Timestamp.fromMillis(Date.now() + 7 * 24 * 60 * 60 * 1000),
  createdAt: serverTimestamp(),
};
await check("グループ管理者（elder）が招待コードを発行できる", async () => {
  await assertSucceeds(setDoc(inviteRef(asElder), invitePayload));
});
await check("メンバーでない outsider は招待コードを発行できない", async () => {
  await assertFails(setDoc(doc(asOutsider, "invites", "ZZZZ9999"), { ...invitePayload, createdBy: OUTSIDER }));
});
await check("期限切れの招待コードは発行できない", async () => {
  await assertFails(
    setDoc(doc(asElder, "invites", "EXPIRED1"), {
      ...invitePayload,
      expiresAt: Timestamp.fromMillis(Date.now() - 1000),
    })
  );
});
await check("招待コードの一覧取得（list）は誰にも許可されない", async () => {
  await assertFails(getDocs(collection(asFamily, "invites")));
});
await check("ログイン済みなら有効なコードを個別に get できる", async () => {
  await assertSucceeds(getDoc(inviteRef(asFamily)));
});
await check("未ログインはコードを get できない", async () => {
  await assertFails(getDoc(inviteRef(asAnon)));
});

console.log("\n[4] 招待コードで家族が参加（FamilyInviteRepository.claimInvite と同じトランザクション）");
const claim = (db, uid, displayName) =>
  runTransaction(db, async (tx) => {
    const latest = await tx.get(inviteRef(db));
    if (!latest.exists() || latest.get("status") !== "active") {
      throw new Error("invite not active");
    }
    tx.set(memberRef(db, uid), {
      role: "family",
      isAdmin: false,
      displayName,
      joinedAt: serverTimestamp(),
      inviteCode: CODE,
    });
    tx.set(profileRef(db, uid), {
      role: "family",
      groupId: ELDER,
      displayName,
      inviteCode: CODE,
      updatedAt: serverTimestamp(),
    });
    tx.update(inviteRef(db), {
      status: "claimed",
      claimedBy: uid,
      claimedAt: serverTimestamp(),
    });
  });

await check("家族がコードを使ってグループに参加できる", async () => {
  await assertSucceeds(claim(asFamily, FAMILY, "むすめ"));
});
await check("使用済みコードでは別ユーザーが参加できない", async () => {
  await assertFails(claim(asOutsider, OUTSIDER, "だれか"));
});
await check("招待なしで自分を family として members に追加できない", async () => {
  await assertFails(
    setDoc(memberRef(asOutsider, OUTSIDER), {
      role: "family",
      isAdmin: false,
      displayName: "侵入者",
      joinedAt: serverTimestamp(),
    })
  );
});
await check("家族が自分を isAdmin: true に書き換えられない", async () => {
  await assertFails(updateDoc(memberRef(asFamily, FAMILY), { isAdmin: true }));
});

console.log("\n[5] 参加後の家族の権限");
await check("家族はグループ本体を読める", async () => {
  await assertSucceeds(getDoc(groupRef(asFamily)));
});
await check("家族はメンバー一覧を読める", async () => {
  await assertSucceeds(getDocs(collection(asFamily, "groups", ELDER, "members")));
});
await check("家族は生の careEvents を読めない", async () => {
  await assertFails(getDoc(eventRef(asFamily, "meal")));
});
await check("家族は careEvents を書けない", async () => {
  await assertFails(setDoc(eventRef(asFamily, "walk"), careEvent("walk", FAMILY)));
});
await check("家族は dailySummaries を読める（Functions 書込前は存在しないが read 自体は許可）", async () => {
  await assertSucceeds(getDoc(doc(asFamily, "groups", ELDER, "dailySummaries", TODAY)));
});
await check("家族は dailySummaries を書けない", async () => {
  await assertFails(setDoc(doc(asFamily, "groups", ELDER, "dailySummaries", TODAY), { completedCount: 1 }));
});
await check("outsider はグループ本体を読めない", async () => {
  await assertFails(getDoc(groupRef(asOutsider)));
});
await check("outsider は他人の users プロフィールを読めない", async () => {
  await assertFails(getDoc(profileRef(asOutsider, ELDER)));
});

console.log("\n[5b] routines（生活リズム。家族が設定、本人は読むだけ）");
const routineRef = (db, type) => doc(db, "groups", ELDER, "routines", type);
const routine = (type, uid, extra = {}) => ({
  type, expectedTime: "07:30", graceMinutes: 90, enabled: true, promptEnabled: true,
  updatedBy: uid, updatedAt: serverTimestamp(), ...extra,
});
await check("家族が生活リズムを作成・更新できる", async () => {
  await assertSucceeds(setDoc(routineRef(asFamily, "wake"), routine("wake", FAMILY)));
  await assertSucceeds(setDoc(routineRef(asFamily, "wake"), routine("wake", FAMILY, { graceMinutes: 120 })));
});
await check("本人（elder）は生活リズムを読めるが書けない", async () => {
  await assertSucceeds(getDoc(routineRef(asElder, "wake")));
  await assertFails(setDoc(routineRef(asElder, "meal"), routine("meal", ELDER)));
});
await check("時刻の形式が不正なら拒否される", async () => {
  await assertFails(setDoc(routineRef(asFamily, "meal"), routine("meal", FAMILY, { expectedTime: "7:30" })));
  await assertFails(setDoc(routineRef(asFamily, "meal"), routine("meal", FAMILY, { expectedTime: "25:00" })));
});
await check("許容遅延が範囲外なら拒否される", async () => {
  await assertFails(setDoc(routineRef(asFamily, "walk"), routine("walk", FAMILY, { graceMinutes: 241 })));
  await assertFails(setDoc(routineRef(asFamily, "walk"), routine("walk", FAMILY, { graceMinutes: -1 })));
});
await check("家族は生活リズムに時刻の枠を複数設定できる（1〜5 つ、おくすりも）", async () => {
  const slot = (t, extra = {}) => ({ expectedTime: t, graceMinutes: 60, enabled: true, promptEnabled: true, ...extra });
  await assertSucceeds(setDoc(routineRef(asFamily, "meal"), routine("meal", FAMILY, {
    expectedTime: "08:00", slots: [slot("08:00"), slot("12:00"), slot("18:00", { enabled: false })],
  })));
  await assertSucceeds(setDoc(routineRef(asFamily, "medicine"), routine("medicine", FAMILY, {
    expectedTime: "08:30", slots: [slot("08:30"), slot("20:00")],
  })));
});
await check("枠の形式が不正、6 つ以上、起床に 2 つ、は拒否される", async () => {
  const slot = (t) => ({ expectedTime: t, graceMinutes: 60, enabled: true, promptEnabled: true });
  await assertFails(setDoc(routineRef(asFamily, "meal"), routine("meal", FAMILY, { slots: [slot("8:00")] })));
  await assertFails(setDoc(routineRef(asFamily, "meal"), routine("meal", FAMILY, { slots: [{ ...slot("08:00"), note: "x" }] })));
  await assertFails(setDoc(routineRef(asFamily, "meal"), routine("meal", FAMILY, {
    slots: [slot("06:00"), slot("09:00"), slot("12:00"), slot("15:00"), slot("18:00"), slot("21:00")],
  })));
  await assertFails(setDoc(routineRef(asFamily, "meal"), routine("meal", FAMILY, { slots: [] })));
  await assertFails(setDoc(routineRef(asFamily, "wake"), routine("wake", FAMILY, { slots: [slot("07:00"), slot("09:00")] })));
});
await check("ドキュメント ID と type が一致しないと拒否される", async () => {
  await assertFails(setDoc(routineRef(asFamily, "walk"), routine("meal", FAMILY)));
  await assertFails(setDoc(routineRef(asFamily, "snack"), routine("snack", FAMILY)));
});
await check("updatedBy に他人の uid を入れた書込は拒否される", async () => {
  await assertFails(setDoc(routineRef(asFamily, "meal"), routine("meal", ELDER)));
});
await check("updatedAt がサーバー時刻でない書込は拒否される", async () => {
  await assertFails(setDoc(routineRef(asFamily, "meal"), routine("meal", FAMILY, { updatedAt: Timestamp.now() })));
});
await check("outsider は生活リズムを読めない", async () => {
  await assertFails(getDoc(routineRef(asOutsider, "wake")));
});

console.log("\n[6a] devices（ハートビート）");
const deviceRef = (db, uid, install) => doc(db, "devices", `${uid}_${install}`);
const device = (uid, role) => ({
  uid, groupId: ELDER, role, platform: "android", appVersion: "0.1.0",
  lastSeenAt: serverTimestamp(), updatedAt: serverTimestamp(),
});
await check("本人が自分の端末ドキュメントを作成・更新できる", async () => {
  await assertSucceeds(setDoc(deviceRef(asElder, ELDER, "inst-1"), device(ELDER, "elder")));
  await assertSucceeds(setDoc(deviceRef(asElder, ELDER, "inst-1"), device(ELDER, "elder")));
});
await check("家族も自分の端末ドキュメントを作成できる", async () => {
  await assertSucceeds(setDoc(deviceRef(asFamily, FAMILY, "inst-2"), device(FAMILY, "family")));
});
await check("他人の uid を名乗る端末ドキュメントは拒否される", async () => {
  await assertFails(setDoc(deviceRef(asOutsider, ELDER, "inst-x"), device(ELDER, "elder")));
  await assertFails(setDoc(deviceRef(asOutsider, OUTSIDER, "inst-x"), device(ELDER, "elder")));
});
await check("他人の端末ドキュメントは読めない", async () => {
  await assertFails(getDoc(deviceRef(asFamily, ELDER, "inst-1")));
});
await check("許可されていないフィールドは拒否される", async () => {
  await assertFails(setDoc(deviceRef(asElder, ELDER, "inst-3"), { ...device(ELDER, "elder"), password: "x" }));
});

console.log("\n[6b] usage（評価ログ。メンバーが自分の日次カウンタに加算するだけ）");
const usageRef = (db, uid, date = TODAY) => doc(db, "groups", ELDER, "usage", `${date}_${uid}`);
const usage = (uid, extra = {}) => ({
  uid, localDate: TODAY, appOpens: increment(1), updatedAt: serverTimestamp(), ...extra,
});
await check("elder が自分の usage を作成・加算できる", async () => {
  await assertSucceeds(setDoc(usageRef(asElder, ELDER), usage(ELDER), { merge: true }));
  await assertSucceeds(setDoc(usageRef(asElder, ELDER), usage(ELDER, { promptsShown: increment(1) }), { merge: true }));
});
await check("家族が自分の usage に timelineViews を加算できる", async () => {
  await assertSucceeds(setDoc(usageRef(asFamily, FAMILY), usage(FAMILY, { timelineViews: increment(1) }), { merge: true }));
});
await check("他人の usage ドキュメントには書けない", async () => {
  await assertFails(setDoc(usageRef(asFamily, ELDER), usage(ELDER), { merge: true }));
  await assertFails(setDoc(usageRef(asElder, ELDER), usage(FAMILY), { merge: true }));
});
await check("usage の未知のフィールドや負の値は拒否される", async () => {
  await assertFails(setDoc(usageRef(asElder, ELDER), usage(ELDER, { note: "x" }), { merge: true }));
  await assertFails(setDoc(usageRef(asElder, ELDER), usage(ELDER, { appOpens: -1 }), { merge: true }));
});
await check("usage の counter は減らせない（加算のみ）", async () => {
  // elder の appOpens は上で 2 回 increment 済み（=2）。1 に戻す・消すは拒否、同値以上は許可
  await assertFails(setDoc(usageRef(asElder, ELDER), usage(ELDER, { appOpens: 1 }), { merge: true }));
  await assertFails(setDoc(usageRef(asElder, ELDER), { uid: ELDER, localDate: TODAY, updatedAt: serverTimestamp() }));
  await assertSucceeds(setDoc(usageRef(asElder, ELDER), usage(ELDER, { appOpens: 5 }), { merge: true }));
});
await check("usage は誰も読めない（Admin エクスポートのみ）", async () => {
  await assertFails(getDoc(usageRef(asElder, ELDER)));
  await assertFails(getDoc(usageRef(asFamily, FAMILY)));
});
await check("outsider は usage を書けない", async () => {
  await assertFails(setDoc(usageRef(asOutsider, OUTSIDER), usage(OUTSIDER), { merge: true }));
});

console.log("\n[6c] pet（選んだ種類と成長。本人だけが読み、成長は Functions だけが書く）");
const petProfileRef = (db) => doc(db, "groups", ELDER, "pet", "profile");
const petGrowthRef = (db) => doc(db, "groups", ELDER, "pet", "growth");
const petProfile = (species, extra = {}) => ({ species, updatedAt: serverTimestamp(), ...extra });
await check("本人は 6 種のどれでも選べて、選び直せて、読める", async () => {
  for (const species of ["mochinosuke", "chanomaru", "yuzupi", "kinakota", "shizupo", "hanamoko"]) {
    await assertSucceeds(setDoc(petProfileRef(asElder), petProfile(species)));
  }
  await assertSucceeds(getDoc(petProfileRef(asElder)));
});
await check("知らない種類・余分なフィールド・端末時刻・種類なしは拒否される", async () => {
  await assertFails(setDoc(petProfileRef(asElder), petProfile("dragon")));
  await assertFails(setDoc(petProfileRef(asElder), petProfile("yuzupi", { points: 60 })));
  await assertFails(setDoc(petProfileRef(asElder), petProfile("yuzupi", { updatedAt: Timestamp.now() })));
  await assertFails(setDoc(petProfileRef(asElder), { updatedAt: serverTimestamp() }));
  await assertFails(deleteDoc(petProfileRef(asElder)));
});
await check("本人は成長を読めるが、書き換えられない", async () => {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(petGrowthRef(ctx.firestore()), { points: 3, days: { [TODAY]: 3 } });
  });
  await assertSucceeds(getDoc(petGrowthRef(asElder)));
  await assertFails(setDoc(petGrowthRef(asElder), { points: 60, days: {} }));
  await assertFails(updateDoc(petGrowthRef(asElder), { points: 60 }));
  await assertFails(deleteDoc(petGrowthRef(asElder)));
});
await check("家族・グループ外・未ログインは pet を読めず、書けない", async () => {
  for (const db of [asFamily, asOutsider, asAnon]) {
    await assertFails(getDoc(petProfileRef(db)));
    await assertFails(getDoc(petGrowthRef(db)));
    await assertFails(setDoc(petProfileRef(db), petProfile("yuzupi")));
    await assertFails(setDoc(petGrowthRef(db), { points: 60, days: {} }));
  }
});
await check("pet の決められた 2 つ以外のドキュメントは作れない", async () => {
  await assertFails(setDoc(doc(asElder, "groups", ELDER, "pet", "other"), petProfile("yuzupi")));
});

console.log("\n[7] 網羅（security.md §9 / architecture-v2.md §6 の権限表）: グループ外・家族の書込・未ログイン");
const summaryRef = (db) => doc(db, "groups", ELDER, "dailySummaries", TODAY);
const notificationRef = (db) => doc(db, "groups", ELDER, "notifications", `${TODAY}_wake_routine_unconfirmed`);

// ── グループ外（outsider） ──
await check("outsider は careEvents を読めず、書けない", async () => {
  await assertFails(getDoc(eventRef(asOutsider, "meal")));
  await assertFails(setDoc(eventRef(asOutsider, "walk"), careEvent("walk", OUTSIDER)));
});
await check("outsider は dailySummaries / notifications / members を読めない", async () => {
  await assertFails(getDoc(summaryRef(asOutsider)));
  await assertFails(getDoc(notificationRef(asOutsider)));
  await assertFails(getDocs(collection(asOutsider, "groups", ELDER, "members")));
});
await check("outsider は生活リズムを書けず、グループ本体も更新できない", async () => {
  await assertFails(setDoc(routineRef(asOutsider, "meal"), routine("meal", OUTSIDER)));
  await assertFails(updateDoc(groupRef(asOutsider), { name: "乗っ取り" }));
});
await check("outsider は自分を他人のグループの members に追加できない", async () => {
  await assertFails(setDoc(memberRef(asOutsider, OUTSIDER), {
    role: "family", isAdmin: false, displayName: "x", joinedAt: serverTimestamp(), inviteCode: CODE,
  }));
});

// ── 家族（family）の書込制限 ──
await check("家族は careEvents を更新・削除できない", async () => {
  await assertFails(updateDoc(eventRef(asFamily, "meal"), { label: "改ざん" }));
  await assertFails(deleteDoc(eventRef(asFamily, "meal")));
});
await check("家族はグループ本体（name / timezone）を更新できない（管理者のみ）", async () => {
  await assertFails(updateDoc(groupRef(asFamily), { name: "家族が変更" }));
});
await check("家族は自分の members ドキュメントを更新できず（role 変更も不可）、他人を members に追加できない", async () => {
  await assertFails(updateDoc(memberRef(asFamily, FAMILY), { role: "elder" }));
  await assertFails(setDoc(memberRef(asFamily, OUTSIDER), {
    role: "family", isAdmin: false, displayName: "友人", joinedAt: serverTimestamp(),
  }));
});
await check("家族は招待コードを発行・削除できない（管理者のみ）", async () => {
  await assertFails(setDoc(doc(asFamily, "invites", "FAMILY01"), {
    groupId: ELDER, createdBy: FAMILY, role: "family", status: "active",
    expiresAt: Timestamp.fromMillis(Date.now() + 86400000), createdAt: serverTimestamp(),
  }));
  await assertFails(deleteDoc(inviteRef(asFamily)));
});
await check("家族は notifications を読めるが、書けない（Functions のみ）", async () => {
  await assertSucceeds(getDoc(notificationRef(asFamily)));
  await assertFails(setDoc(notificationRef(asFamily), { state: "sent", message: "偽の通知" }));
});
await check("家族は本人の users プロフィールを読めない", async () => {
  await assertFails(getDoc(profileRef(asFamily, ELDER)));
});

await check("outsider は usage / 他人の devices を読めない", async () => {
  await assertFails(getDoc(usageRef(asOutsider, ELDER)));
  await assertFails(getDoc(doc(asOutsider, "devices", `${ELDER}_inst-1`)));
});

// ── 本人（elder）でも越えられない線 ──
await check("本人は dailySummaries / notifications を読める（家族と同じ）", async () => {
  await assertSucceeds(getDoc(summaryRef(asElder)));
  await assertSucceeds(getDoc(notificationRef(asElder)));
});
await check("本人は自分の記録を書いた直後（10 分以内）なら取り消せる", async () => {
  await assertSucceeds(setDoc(eventRef(asElder, "sleep"), careEvent("sleep")));
  await assertSucceeds(deleteDoc(eventRef(asElder, "sleep")));
});
await check("本人は dailySummaries / notifications を書けない（Functions のみ）", async () => {
  await assertFails(setDoc(summaryRef(asElder), { completedCount: 4 }));
  await assertFails(setDoc(notificationRef(asElder), { state: "resolved" }));
});
await check("本人は自分の users の role / groupId を変えられない（displayName は変えられる）", async () => {
  await assertFails(updateDoc(profileRef(asElder, ELDER), { role: "family" }));
  await assertFails(updateDoc(profileRef(asElder, ELDER), { groupId: "other-group" }));
  await assertSucceeds(updateDoc(profileRef(asElder, ELDER), { displayName: "新しい名前", updatedAt: serverTimestamp() }));
});
await check("本人（管理者）はグループの timezone を端末に合わせて更新できる（文字列のみ）", async () => {
  await assertSucceeds(updateDoc(groupRef(asElder), { timezone: "Asia/Tokyo", updatedAt: serverTimestamp() }));
  await assertFails(updateDoc(groupRef(asElder), { timezone: 9 }));
  await assertFails(updateDoc(groupRef(asElder), { timezone: "Asia/Tokyo", createdAt: serverTimestamp() }));
});
await check("本人（管理者）は招待コードを削除できる", async () => {
  await assertSucceeds(deleteDoc(inviteRef(asElder)));
});

// ── 未ログイン ──
await check("未ログインは groups / dailySummaries / routines / notifications / devices を読めない", async () => {
  await assertFails(getDoc(groupRef(asAnon)));
  await assertFails(getDoc(summaryRef(asAnon)));
  await assertFails(getDoc(routineRef(asAnon, "wake")));
  await assertFails(getDoc(notificationRef(asAnon)));
  await assertFails(getDoc(doc(asAnon, "devices", `${ELDER}_inst-1`)));
});
await check("未ログインは careEvents / usage を書けない", async () => {
  await assertFails(setDoc(eventRef(asAnon, "walk"), careEvent("walk")));
  await assertFails(setDoc(usageRef(asAnon, ELDER), usage(ELDER), { merge: true }));
});

await env.cleanup();
console.log(`\n${passed} passed, ${failed} failed`);
process.exit(failed === 0 ? 0 : 1);
