/** Current value of a colour from tokens.css, for the few places that cannot read CSS variables (the map, the browser bar). */
export function tokenValue(name: `--bh-${string}`): string {
  return getComputedStyle(document.documentElement).getPropertyValue(name).trim();
}
