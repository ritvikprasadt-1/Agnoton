export function plotSamples(evaluate, domain, range, count = 301) {
  const [low, high] = domain;
  const step = (high - low) / (count - 1);
  const safe = x => {
    const result = evaluate(x);
    return typeof result === "number" && Number.isFinite(result) && Math.abs(result) <= 1e7 ? result : null;
  };
  const samples = Array.from({ length: count }, (_, i) => {
    const x = i === count - 1 ? high : low + i * step;
    return { x, y: safe(x) };
  });
  const sorted = samples.map(point => point.y).filter(value => value !== null).sort((a,b) => a - b);
  if (!sorted.length) throw new Error("No real values over this domain");
  const bottom = sorted[Math.max(0, Math.floor(sorted.length * .015) - 1)];
  const top = sorted[Math.min(sorted.length - 1, Math.ceil(sorted.length * .985))];
  const span = Math.max(top - bottom, 1e-6);
  const yRange = range ?? (top === bottom ? [bottom - 1, top + 1] : [bottom - span * .1, top + span * .1]);
  const height = yRange[1] - yRange[0];
  const segments = [];
  let segment = [];
  for (const point of samples) {
    const prev = segment.at(-1);
    const mid = prev && point.y !== null ? safe((prev.x + point.x) / 2) : null;
    const discontinuity = prev && (mid === null ||
      Math.abs(mid - (prev.y + point.y) / 2) > height * .32 ||
      Math.abs(prev.y - point.y) > height * 1.8);
    if (point.y === null || discontinuity) {
      if (segment.length) segments.push(segment);
      segment = [];
    }
    if (point.y !== null) segment.push(point);
  }
  if (segment.length) segments.push(segment);
  return { yRange, segments };
}

export function axisTicks([low, high]) {
  const target = (high - low) / 5;
  const unit = 10 ** Math.floor(Math.log10(target));
  const step = ([1, 2, 5, 10].find(value => value * unit >= target) ?? 10) * unit;
  const ticks = [];
  for (let value = Math.ceil(low / step) * step; value <= high + step * 1e-7 && ticks.length <= 8; value += step) {
    ticks.push(Number(value.toPrecision(8)));
  }
  return ticks;
}
