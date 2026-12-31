/** Rings of the flower from the outside in: ring radius, petal radius, number of petals, turn in degrees. */
const RINGS = [
  [500, 65.1, 26, 0],
  [441.9, 62.3, 24, 11],
  [383.7, 59, 22, 22],
  [325.6, 55, 20, 33],
  [267.4, 50.2, 18, 44],
  [209.3, 44.1, 16, 55],
  [151.2, 36.3, 14, 66],
  [93, 26, 12, 77],
] as const;

function ringPath(radius: number, petal: number, count: number): string {
  const point = (i: number) => {
    const angle = (2 * Math.PI * i) / count;
    return `${(radius * Math.cos(angle)).toFixed(1)} ${(radius * Math.sin(angle)).toFixed(1)}`;
  };
  const arcs = Array.from({ length: count }, (_, i) => `A${petal} ${petal} 0 0 1 ${point(i + 1)}`);
  return `M${point(0)}${arcs.join('')}z`;
}

/** The marigold on the login page. Decoration only; its colours are --bh-flower-1 to 8 in tokens.css. */
export function MarigoldArt() {
  return (
    <svg
      aria-hidden="true"
      viewBox="0 130 700 770"
      preserveAspectRatio="xMidYMin slice"
      style={{ position: 'absolute', left: 0, top: 116, width: '100%', height: 'calc(100% - 116px)' }}
    >
      <g transform="translate(330 700)">
        {RINGS.map(([radius, petal, count, turn], i) => (
          <path key={radius} d={ringPath(radius, petal, count)} transform={`rotate(${turn})`} style={{ fill: `var(--bh-flower-${i + 1})` }} />
        ))}
      </g>
    </svg>
  );
}
