/** 積分、人數：整數加千分位 */
export function formatInt(value: number, locale: string): string {
  return new Intl.NumberFormat(locale, { maximumFractionDigits: 0 }).format(value);
}

/** 有正負號的整數（盈虧）：+1,234 / −1,234 */
export function formatSigned(value: number, locale: string): string {
  return new Intl.NumberFormat(locale, { maximumFractionDigits: 0, signDisplay: "exceptZero" }).format(value);
}

/** 比例 → 百分比，小數 1 位：0.6368 → 63.7% */
export function formatPercent(ratio: number, locale: string): string {
  return new Intl.NumberFormat(locale, { style: "percent", minimumFractionDigits: 1, maximumFractionDigits: 1 }).format(ratio);
}
