// 評価データの匿名エクスポート（E-02）。architecture-v2.md §10 / evaluation.md §3。
//
// 使い方（PM の端末でのみ実行。サービスアカウント鍵と対応表はリポジトリ外に置く）:
//   GOOGLE_APPLICATION_CREDENTIALS=~/keys/vpw-export.json \
//   node functions/scripts/export-evaluation.mjs --project virtual-pet-watch-dev \
//        --participants ~/vpw/participants.json --from 2026-10-26 --to 2026-11-15 --out ~/vpw/export
//
// エミュレータで試すとき:
//   FIRESTORE_EMULATOR_HOST=127.0.0.1:8080 node functions/scripts/export-evaluation.mjs --project demo-vpw ...
//
// participants.json: { "<groupId(=本人uid)>": "P01", "<家族uid>": "P01-F1", ... }
//   対応表に無い uid は既定では出力しない（--allow-unmapped で uid のハッシュ先頭 8 文字にする）。
//
// 出力（CSV, UTF-8, ヘッダあり）:
//   events.csv   participantId,date,eventType,occurredAt,createdAt,syncDelaySec,triggerSource
//   daily.csv    participantId,date,role,appOpens,timelineViews,promptsShown,promptsTapped
//   summaries.csv participantId,date,completedCount,unconfirmedCount,wake,meal,walk,sleep,medicine,otherSlots,deviceSync
//     otherSlots は 2 つ目以降の枠の状態を "meal_1=done;meal_2=waiting" の形で
//   notifications.csv participantId,date,kind,routineId,state,recipientCount,createdAt,sentAt
//
// 出さないもの: メールアドレス、表示名、FCM トークン、通知の本文、生の uid。
import { createHash } from "node:crypto";
import { mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { initializeApp } from "firebase-admin/app";
import { FieldPath, getFirestore } from "firebase-admin/firestore";

const args = parseArgs(process.argv.slice(2));
const projectId = args.project ?? process.env.GCLOUD_PROJECT;
if (!projectId) fail("--project が必要です");
const participantsPath = args.participants;
if (!participantsPath) fail("--participants <json> が必要です（uid → participantId の対応表）");
const from = args.from ?? "0000-00-00";
const to = args.to ?? "9999-99-99";
const outDir = args.out ?? "export";
const allowUnmapped = Boolean(args["allow-unmapped"]);

const participants = JSON.parse(readFileSync(participantsPath, "utf8"));
initializeApp({ projectId });
const db = getFirestore();

const events = [];
const daily = [];
const summaries = [];
const notifications = [];
/** 対応表に無く、グループごと出力しなかった groupId（events / summaries / notifications も出ない） */
const skippedGroups = new Set();
/** 対応表に無く、daily.csv の行だけ出力しなかった uid（家族など） */
const skippedUsers = new Set();

const groups = await db.collection("groups").get();
for (const group of groups.docs) {
  const groupId = group.id;
  const pid = participantOf(groupId);
  if (!pid) {
    skippedGroups.add(groupId);
    continue;
  }

  // 家族 uid → participantId（同じグループなら "P01-F1" のように対応表で付ける）
  const members = await group.ref.collection("members").get();
  const roleOf = new Map();
  for (const m of members.docs) roleOf.set(m.id, m.get("role") ?? "unknown");

  const ev = await group.ref.collection("careEvents")
    .where("localDate", ">=", from).where("localDate", "<=", to).get();
  for (const d of ev.docs) {
    const x = d.data();
    const occurredAt = toIso(x.occurredAt);
    const createdAt = toIso(x.createdAt);
    events.push([
      pid, x.localDate, x.type, occurredAt, createdAt,
      occurredAt && createdAt ? Math.max(0, Math.round((Date.parse(createdAt) - Date.parse(occurredAt)) / 1000)) : "",
      x.triggerSource ?? "",
    ]);
  }

  // usage はドキュメント ID（"{localDate}_{uid}"）の範囲で絞る。localDate フィールドの有無に依存しない
  const us = await group.ref.collection("usage")
    .where(FieldPath.documentId(), ">=", from)
    .where(FieldPath.documentId(), "<=", to + "").get();
  for (const d of us.docs) {
    const x = d.data();
    // ドキュメント ID は "{localDate}_{uid}"（localDate は 10 文字固定）。フィールドが無くても復元できる
    const uid = typeof x.uid === "string" ? x.uid : d.id.slice(11);
    const localDate = typeof x.localDate === "string" ? x.localDate : d.id.slice(0, 10);
    const who = participantOf(uid) ?? (uid === groupId ? pid : null);
    if (!who) {
      skippedUsers.add(uid);
      continue;
    }
    daily.push([
      who, localDate, roleOf.get(uid) ?? (uid === groupId ? "elder" : "unknown"),
      x.appOpens ?? 0, x.timelineViews ?? 0, x.promptsShown ?? 0, x.promptsTapped ?? 0,
    ]);
  }

  const su = await group.ref.collection("dailySummaries")
    .where("localDate", ">=", from).where("localDate", "<=", to).get();
  for (const d of su.docs) {
    const x = d.data();
    const rs = x.routineStatus ?? {};
    summaries.push([
      pid, x.localDate, x.completedCount ?? 0, x.unconfirmedCount ?? 0,
      rs.wake ?? "", rs.meal ?? "", rs.walk ?? "", rs.sleep ?? "", rs.medicine ?? "", otherSlots(rs), x.deviceSync ?? "",
    ]);
  }

  const no = await group.ref.collection("notifications")
    .where("localDate", ">=", from).where("localDate", "<=", to).get();
  for (const d of no.docs) {
    const x = d.data();
    notifications.push([
      pid, x.localDate, x.kind, x.routineId, x.state, x.recipientCount ?? 0,
      toIso(x.createdAt), toIso(x.sentAt),
    ]);
  }
}

mkdirSync(outDir, { recursive: true });
writeCsv("events.csv", ["participantId", "date", "eventType", "occurredAt", "createdAt", "syncDelaySec", "triggerSource"], events);
writeCsv("daily.csv", ["participantId", "date", "role", "appOpens", "timelineViews", "promptsShown", "promptsTapped"], daily);
writeCsv("summaries.csv", ["participantId", "date", "completedCount", "unconfirmedCount", "wake", "meal", "walk", "sleep", "medicine", "otherSlots", "deviceSync"], summaries);
writeCsv("notifications.csv", ["participantId", "date", "kind", "routineId", "state", "recipientCount", "createdAt", "sentAt"], notifications);

console.log(`groups=${groups.size} events=${events.length} daily=${daily.length} summaries=${summaries.length} notifications=${notifications.length}`);
if (skippedGroups.size > 0) {
  console.log(`対応表に無いためグループごと出力しなかった groupId: ${skippedGroups.size} 件（events / summaries / notifications も出ていません）`);
}
if (skippedUsers.size > 0) {
  console.log(`対応表に無いため daily.csv から除外した uid: ${skippedUsers.size} 件`);
}
if (skippedGroups.size + skippedUsers.size > 0) {
  console.log("--allow-unmapped を付けると uid のハッシュ（anon-xxxxxxxx）で含められます");
}

// ── helpers ──

function participantOf(uid) {
  if (!uid) return null;
  if (participants[uid]) return participants[uid];
  if (allowUnmapped) return "anon-" + createHash("sha256").update(uid).digest("hex").slice(0, 8);
  return null;
}

function toIso(value) {
  if (!value) return "";
  if (typeof value.toDate === "function") return value.toDate().toISOString();
  if (value instanceof Date) return value.toISOString();
  return "";
}

/** 2 つ目以降の枠（meal_1 など）の状態をまとめる。無ければ空 */
function otherSlots(routineStatus) {
  return Object.keys(routineStatus)
    .filter((key) => key.includes("_"))
    .sort()
    .map((key) => `${key}=${routineStatus[key]}`)
    .join(";");
}

function writeCsv(name, header, rows) {
  const escape = (v) => {
    const s = String(v ?? "");
    return /[",\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
  };
  rows.sort((a, b) =>
    String(a[0]).localeCompare(String(b[0]), undefined, { numeric: true })
    || String(a[1]).localeCompare(String(b[1])));
  const text = [header, ...rows].map((r) => r.map(escape).join(",")).join("\n") + "\n";
  writeFileSync(join(outDir, name), text, "utf8");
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
