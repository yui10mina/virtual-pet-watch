// 参加者データの削除（中止・削除依頼、実験終了後）。docs/experiment-kit/05-support.md §4
//
// 既定は「試し実行」: 消す対象と件数を表示するだけで、何も消さない。--execute を付けたときだけ消す。
// 実行前に、表示された内容を 2 人で確認すること。
//
//   ペアごと（本人と家族全員）:
//     node functions/scripts/delete-participant.mjs --project virtual-pet-watch-dev --group <本人の uid>
//   家族 1 人だけ:
//     node functions/scripts/delete-participant.mjs --project virtual-pet-watch-dev --group <本人の uid> --member <家族の uid>
//   実際に消す:        上に --execute を付ける
//   ログイン ID も消す: さらに --delete-auth を付ける
//
// 本人の uid はグループ ID と同じ（D3）。本番では GOOGLE_APPLICATION_CREDENTIALS にサービスアカウント鍵を指定する。
// エミュレータ: FIRESTORE_EMULATOR_HOST / FIREBASE_AUTH_EMULATOR_HOST が設定されていればそちらを使う。
import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore } from "firebase-admin/firestore";

const args = parseArgs(process.argv.slice(2));
const projectId = args.project ?? process.env.GCLOUD_PROJECT;
const groupId = args.group;
const memberUid = args.member;
const execute = args.execute === true;
const deleteAuth = args["delete-auth"] === true;

if (!projectId) fail("--project が必要です");
if (typeof groupId !== "string") fail("--group <本人の uid> が必要です");
if (memberUid !== undefined && typeof memberUid !== "string") fail("--member には家族の uid を指定してください");
if (memberUid === groupId) fail("本人（グループの持ち主）はペアごと削除します。--member を外してください");

initializeApp({ projectId });
const db = getFirestore();
const auth = getAuth();
const groupRef = db.collection("groups").doc(groupId);

const where = process.env.FIRESTORE_EMULATOR_HOST ? `エミュレータ ${process.env.FIRESTORE_EMULATOR_HOST}` : "本番";
console.log(`プロジェクト: ${projectId}（${where}）`);
console.log(`対象: ${memberUid ? `グループ ${groupId} の家族 ${memberUid}` : `グループ ${groupId}（本人と家族全員）`}`);
console.log(execute ? "モード: 削除を実行します" : "モード: 試し実行（何も消しません。消すときは --execute）");

const plan = memberUid ? await planMember(memberUid) : await planGroup();
printPlan(plan);

if (!execute) {
  console.log("\n試し実行のため、何も消していません。");
  process.exit(0);
}

await runPlan(plan);
console.log("\n削除しました。対応記録に完了日を書き、participants.json と書き出し済み CSV からも該当者を消してください。");

// ── 計画 ──

/** ペアごと: groups/{g} 配下すべて、メンバー全員の users / devices / Auth、グループの invites */
async function planGroup() {
  const groupSnap = await groupRef.get();
  const membersSnap = await groupRef.collection("members").get();
  const uids = new Set(membersSnap.docs.map((d) => d.id));
  uids.add(groupId); // members が欠けていても本人の分は消す

  const subcollections = [];
  for (const col of await groupRef.listCollections()) {
    subcollections.push({ path: col.path, count: await countOf(col) });
  }

  const devices = new Map();
  for (const d of (await db.collection("devices").where("groupId", "==", groupId).get()).docs) devices.set(d.id, d.ref);
  for (const uid of uids) {
    for (const d of (await db.collection("devices").where("uid", "==", uid).get()).docs) devices.set(d.id, d.ref);
  }

  const invites = (await db.collection("invites").where("groupId", "==", groupId).get()).docs.map((d) => d.ref);
  const users = await existingRefs([...uids].map((uid) => db.collection("users").doc(uid)));

  return {
    groupExists: groupSnap.exists,
    recursive: groupSnap.exists || subcollections.length > 0 ? groupRef : null,
    subcollections,
    docs: [...users, ...devices.values(), ...invites],
    counts: { users: users.length, devices: devices.size, invites: invites.length },
    authUids: await existingAuthUids([...uids]),
  };
}

/** 家族 1 人だけ: members/{uid}、usage/*_{uid}、users/{uid}、その人の devices、その人が使った招待、Auth */
async function planMember(uid) {
  const memberRef = groupRef.collection("members").doc(uid);
  const memberSnap = await memberRef.get();
  if (memberSnap.exists && memberSnap.get("role") !== "family") {
    fail(`${uid} は家族ではありません（role=${memberSnap.get("role")}）。本人はペアごと削除します`);
  }
  // 別のペアの人を誤って指定したときに消さないよう、このグループの人であることを確かめる
  const userSnap = await db.collection("users").doc(uid).get();
  const belongs = memberSnap.exists || (userSnap.exists && userSnap.get("groupId") === groupId);
  if (!belongs) {
    fail(`${uid} はグループ ${groupId} のメンバーではありません。uid を確認してください（何も消していません）`);
  }
  const usage = (await groupRef.collection("usage").get()).docs.filter((d) => d.id.endsWith(`_${uid}`)).map((d) => d.ref);
  const devices = (await db.collection("devices").where("uid", "==", uid).get()).docs
    .filter((d) => d.get("groupId") === undefined || d.get("groupId") === groupId).map((d) => d.ref);
  const invites = (await db.collection("invites").where("claimedBy", "==", uid).get()).docs
    .filter((d) => d.get("groupId") === groupId).map((d) => d.ref);
  const users = userSnap.exists ? [userSnap.ref] : [];
  const members = memberSnap.exists ? [memberRef] : [];

  return {
    groupExists: (await groupRef.get()).exists,
    recursive: null,
    subcollections: [],
    docs: [...members, ...usage, ...users, ...devices, ...invites],
    counts: { members: members.length, usage: usage.length, users: users.length, devices: devices.length, invites: invites.length },
    authUids: await existingAuthUids([uid]),
  };
}

function printPlan(plan) {
  console.log("\n消す対象:");
  if (!plan.groupExists) console.log("  （注意）groups/" + groupId + " は存在しません。残っている関連データだけを対象にします");
  if (plan.recursive) {
    console.log(`  groups/${groupId}（ドキュメント本体と、下のサブコレクションすべて）`);
    for (const s of plan.subcollections) console.log(`    ${s.path}: ${s.count} 件`);
  }
  for (const [name, n] of Object.entries(plan.counts)) console.log(`  ${name}: ${n} 件`);
  console.log(`  Authentication のアカウント: ${plan.authUids.length} 件${deleteAuth ? "（--delete-auth のため削除する）" : "（消さない。消すときは --delete-auth）"}`);
}

async function runPlan(plan) {
  if (plan.recursive) await db.recursiveDelete(plan.recursive);
  // 1 バッチ 500 件まで
  for (let i = 0; i < plan.docs.length; i += 400) {
    const batch = db.batch();
    for (const ref of plan.docs.slice(i, i + 400)) batch.delete(ref);
    await batch.commit();
  }
  if (deleteAuth && plan.authUids.length > 0) {
    const result = await auth.deleteUsers(plan.authUids);
    if (result.failureCount > 0) {
      console.error(`Authentication の削除に失敗: ${result.failureCount} 件`, result.errors.map((e) => e.error.message));
      process.exitCode = 1;
    }
  }
}

// ── helpers ──

async function countOf(col) {
  try {
    return (await col.count().get()).data().count;
  } catch {
    return (await col.get()).size;
  }
}

async function existingRefs(refs) {
  const out = [];
  for (const ref of refs) if ((await ref.get()).exists) out.push(ref);
  return out;
}

async function existingAuthUids(uids) {
  const out = [];
  for (const uid of uids) {
    try {
      await auth.getUser(uid);
      out.push(uid);
    } catch (error) {
      if (error?.code !== "auth/user-not-found") throw error;
    }
  }
  return out;
}

function parseArgs(argv) {
  const out = {};
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    if (!a.startsWith("--")) continue;
    const key = a.slice(2);
    const next = argv[i + 1];
    if (next === undefined || next.startsWith("--")) {
      out[key] = true;
    } else {
      out[key] = next;
      i += 1;
    }
  }
  return out;
}

function fail(message) {
  console.error(message);
  process.exit(2);
}
