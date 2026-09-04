/**
 * タイムゾーン付きの壁時計計算。グループの timezone（例: "Asia/Tokyo"）で
 * 「今日の日付」と「0 時からの分」を出す。Firestore や Date.now() には依存しない。
 */

function parts(date: Date, timeZone: string): { year: string; month: string; day: string; hour: number; minute: number } {
  const fmt = new Intl.DateTimeFormat("en-US", {
    timeZone,
    hourCycle: "h23",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
  });
  const map: Record<string, string> = {};
  for (const p of fmt.formatToParts(date)) {
    if (p.type !== "literal") map[p.type] = p.value;
  }
  return {
    year: map.year,
    month: map.month,
    day: map.day,
    hour: Number(map.hour) % 24,
    minute: Number(map.minute),
  };
}

/** "YYYY-MM-DD"（Android 側 LocalDate.now().toString() と同じ形式） */
export function localDateString(date: Date, timeZone: string): string {
  const p = parts(date, timeZone);
  return `${p.year}-${p.month}-${p.day}`;
}

/** その timezone での 0 時からの分（0〜1439） */
export function localMinutes(date: Date, timeZone: string): number {
  const p = parts(date, timeZone);
  return p.hour * 60 + p.minute;
}

/** timezone 文字列が有効か */
export function isValidTimeZone(timeZone: string | undefined): timeZone is string {
  if (!timeZone) return false;
  try {
    new Intl.DateTimeFormat("en-US", { timeZone }).format(new Date());
    return true;
  } catch {
    return false;
  }
}

export const DEFAULT_TIME_ZONE = "Asia/Tokyo";
