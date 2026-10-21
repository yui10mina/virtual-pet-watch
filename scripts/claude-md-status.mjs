#!/usr/bin/env node
// CLAUDE.md の「ディレクトリ索引」が最新のコミットに追いついているかを調べる（依存なし。Node 18 以上）。
//
//   node scripts/claude-md-status.mjs          古い行（記録したコミット ≠ そのパスを最後に変えたコミット）と、
//                                              索引に無い docs/.claude の文書を表示する。古い行があれば終了コード 1
//   node scripts/claude-md-status.mjs --write  索引のハッシュ列を最新に書き換える（説明を直したあとに使う）
//
// 索引の行の形式: | `パス` | 説明 | 1234abc |   （ハッシュは git log -1 --format=%h -- パス の値。未記録は -）
import { execFileSync } from "node:child_process";
import { readFileSync, writeFileSync } from "node:fs";
import path from "node:path";

const write = process.argv.includes("--write");
const root = execFileSync("git", ["rev-parse", "--show-toplevel"], { encoding: "utf8" }).trim();
const file = path.join(root, "CLAUDE.md");
// Windows の checkout で CRLF になっていても読めるように。書き戻すときは元の改行コードを保つ
const text = readFileSync(file, "utf8");
const eol = text.includes("\r\n") ? "\r\n" : "\n";
const lines = text.split(/\r?\n/);
const rowRe = /^\| `([^`]+)` \| (.*) \| ([0-9a-f]{7,}|-) \|$/;
// 索引の対象にしたい文書の置き場所（ここにあって索引に無いファイルを知らせる）
const coverageRoots = ["docs/", ".claude/", "scripts/", "functions/scripts/"];

let stale = 0;
const indexed = [];
const out = lines.map((line) => {
  const m = line.match(rowRe);
  if (!m) return line;
  const [, p, desc, recorded] = m;
  indexed.push(p);
  const current = latestCommit(p);
  if (current !== recorded) {
    stale++;
    console.log(`古い: ${p}  記録 ${recorded} → 最新 ${current}`);
    if (recorded !== "-" && current !== "-") {
      const log = gitSafe("log", "--oneline", `${recorded}..HEAD`, "--", p);
      if (log) console.log(log.split("\n").map((l) => `    ${l}`).join("\n"));
    }
  }
  return write ? `| \`${p}\` | ${desc} | ${current} |` : line;
});

// 日本語のファイル名が æ のように化けないよう quotePath を切る
const tracked = git("-c", "core.quotePath=false", "ls-files", ...coverageRoots.map((r) => r.replace(/\/$/, ""))).split("\n").filter(Boolean);
const missing = tracked.filter((f) => !indexed.some((p) => f === p || f.startsWith(p.replace(/\/?$/, "/"))));
for (const f of missing) console.log(`索引に無い: ${f}`);

if (write) {
  writeFileSync(file, out.join(eol));
  console.log(`ハッシュ列を更新しました（${indexed.length} 行）`);
} else if (stale === 0 && missing.length === 0) {
  console.log(`索引は最新です（${indexed.length} 行）`);
}
process.exit(!write && stale > 0 ? 1 : 0);

function latestCommit(p) {
  const h = gitSafe("log", "-1", "--format=%h", "--", p);
  return h || "-";
}
function git(...args) {
  return execFileSync("git", args, { cwd: root, encoding: "utf8" }).trim();
}
function gitSafe(...args) {
  try {
    return git(...args);
  } catch {
    return "";
  }
}
