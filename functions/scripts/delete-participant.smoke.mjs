// delete-participant.mjs のエミュレータ確認。
//   firebase emulators:exec --only firestore,auth --project demo-vpw "node functions/scripts/delete-participant.smoke.mjs"
// 2 ペアを投入し、試し実行 → 家族 1 人の削除 → ペアごとの削除 の順に、消えるもの・残るものを確かめる。
import { execFileSync } from "node:child_process";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, getFirestore } from "firebase-admin/firestore";

if (!process.env.FIRESTORE_EMULATOR_HOST || !process.env.FIREBASE_AUTH_EMULATOR_HOST) {
  console.error("エミュレータ専用です（FIRESTORE_EMULATOR_HOST / FIREBASE_AUTH_EMULATOR_HOST が必要）");
  process.exit(2);
}
const projectId = process.env.GCLOUD_PROJECT ?? "demo-vpw";
initializeApp({ projectId });
const db = getFirestore();
const auth = getAuth();
const script = join(dirname(fileURLToPath(import.meta.url)), "delete-participant.mjs");

const DATE = "2026-10-27";
async function seedPair(elder, families) {
  const g = db.collection("groups").doc(elder);
  await g.set({ name: "x", timezone: "Asia/Tokyo", createdAt: FieldValue.serverTimestamp() });
  await g.collection("members").doc(elder).set({ role: "elder", isAdmin: true });
  await g.collection("careEvents").doc(`meal_${DATE}`).set({ type: "meal", localDate: DATE });
  await g.collection("routines").doc("wake").set({ type: "wake", expectedTime: "07:30" });
  await g.collection("dailySummaries").doc(DATE).set({ localDate: DATE });
  await g.collection("notifications").doc(`${DATE}_wake_routine_unconfirmed`).set({ localDate: DATE });
  await g.collection("usage").doc(`${DATE}_${elder}`).set({ uid: elder, appOpens: 1 });
  await db.collection("users").doc(elder).set({ role: "elder", groupId: elder });
  await db.collection("devices").doc(`${elder}_inst`).set({ uid: elder, groupId: elder, role: "elder" });
  await auth.createUser({ uid: elder, email: `${elder}@vpw-exp.test`, password: "smoke-pass-1" });
  for (const f of families) {
    await g.collection("members").doc(f).set({ role: "family", isAdmin: false, inviteCode: `INV${f}` });
    await g.collection("usage").doc(`${DATE}_${f}`).set({ uid: f, timelineViews: 2 });
    await db.collection("users").doc(f).set({ role: "family", groupId: elder });
    await db.collection("devices").doc(`${f}_inst`).set({ uid: f, groupId: elder, role: "family", fcmToken: "t" });
    await db.collection("invites").doc(`INV${f}`).set({ groupId: elder, status: "claimed", claimedBy: f });
    await auth.createUser({ uid: f, email: `${f}@vpw-exp.test`, password: "smoke-pass-1" });
  }
}

const exists = async (path) => (await db.doc(path).get()).exists;
const authExists = async (uid) => auth.getUser(uid).then(() => true, () => false);
const run = (...a) => execFileSync(process.execPath, [script, "--project", projectId, ...a], { encoding: "utf8" });

let failed = 0;
function expect(name, actual, want) {
  const ok = actual === want;
  if (!ok) failed += 1;
  console.log(`  ${ok ? "ok  " : "FAIL"} ${name}${ok ? "" : `（期待 ${want}、実際 ${actual}）`}`);
}

await seedPair("p01", ["p01-f1", "p01-f2"]);
await seedPair("p02", ["p02-f1"]);

console.log("[1] 試し実行では何も消えない");
const dry = run("--group", "p01");
expect("件数が表示される", /careEvents: 1 件/.test(dry), true);
expect("groups/p01 が残る", await exists("groups/p01"), true);
expect("users/p01-f1 が残る", await exists("users/p01-f1"), true);

console.log("[2] 家族 1 人（p01-f2）だけ削除");
run("--group", "p01", "--member", "p01-f2", "--execute", "--delete-auth");
expect("members/p01-f2 が消える", await exists("groups/p01/members/p01-f2"), false);
expect("usage/*_p01-f2 が消える", await exists(`groups/p01/usage/${DATE}_p01-f2`), false);
expect("users/p01-f2 が消える", await exists("users/p01-f2"), false);
expect("devices/p01-f2_inst が消える", await exists("devices/p01-f2_inst"), false);
expect("invites/INVp01-f2 が消える", await exists("invites/INVp01-f2"), false);
expect("Auth p01-f2 が消える", await authExists("p01-f2"), false);
expect("本人の記録は残る", await exists(`groups/p01/careEvents/meal_${DATE}`), true);
expect("もう 1 人の家族 p01-f1 は残る", await exists("users/p01-f1"), true);

console.log("[3] 本人を --member に指定すると拒否される");
let refused = false;
try { run("--group", "p01", "--member", "p01", "--execute"); } catch { refused = true; }
expect("拒否される", refused, true);
expect("groups/p01 は残る", await exists("groups/p01"), true);

console.log("[3b] 別のペアの家族を --member に指定すると拒否される");
let refusedOther = false;
try { run("--group", "p01", "--member", "p02-f1", "--execute"); } catch { refusedOther = true; }
expect("拒否される", refusedOther, true);
expect("users/p02-f1 は残る", await exists("users/p02-f1"), true);
expect("devices/p02-f1_inst は残る", await exists("devices/p02-f1_inst"), true);

console.log("[4] ペアごと（p01）削除");
run("--group", "p01", "--execute", "--delete-auth");
for (const path of ["groups/p01", `groups/p01/careEvents/meal_${DATE}`, "groups/p01/routines/wake",
  `groups/p01/dailySummaries/${DATE}`, `groups/p01/notifications/${DATE}_wake_routine_unconfirmed`,
  `groups/p01/usage/${DATE}_p01`, "groups/p01/members/p01-f1", "users/p01", "users/p01-f1",
  "devices/p01_inst", "devices/p01-f1_inst", "invites/INVp01-f1"]) {
  expect(`${path} が消える`, await exists(path), false);
}
expect("Auth p01 が消える", await authExists("p01"), false);
expect("Auth p01-f1 が消える", await authExists("p01-f1"), false);

console.log("[5] 別のペア（p02）は残る");
for (const path of ["groups/p02", `groups/p02/careEvents/meal_${DATE}`, "users/p02", "users/p02-f1", "devices/p02-f1_inst", "invites/INVp02-f1"]) {
  expect(`${path} が残る`, await exists(path), true);
}
expect("Auth p02 が残る", await authExists("p02"), true);

console.log(failed === 0 ? "\nSMOKE OK" : `\nSMOKE FAILED (${failed})`);
process.exit(failed === 0 ? 0 : 1);
