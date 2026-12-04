const GRAVITY = 9.81;

export function pendulumAngle([length, degrees, damping], seconds) {
  const frequency = Math.sqrt(GRAVITY / length - damping * damping);
  const radians = degrees * Math.PI / 180;
  return radians * Math.exp(-damping * seconds) *
    (Math.cos(frequency * seconds) + damping / frequency * Math.sin(frequency * seconds));
}

export function pendulumLesson(query) {
  if (!/\bpendulums?\b/iu.test(query)) return null;
  const read = (pattern, fallback, min, max) => {
    const value = Number(query.match(pattern)?.[1] ?? fallback);
    if (!Number.isFinite(value) || value < min || value > max) throw new Error("Pendulum value out of range");
    return value;
  };
  const length = read(/\b(\d+(?:\.\d+)?)\s*(?:m\b|met(?:re|er)s?\b)/iu, 1, .1, 8);
  const degrees = read(/\b(\d+(?:\.\d+)?)\s*(?:degrees?\b|°)/iu, 22, 1, 30);
  const damping = read(/\bdamping(?:\s+(?:of|at))?\s*[:=]?\s*((?:\d+)?\.\d+|\d+)\b/iu,
    /\b(?:without|no)\s+(?:air resistance|damping)\b/iu.test(query) ? 0 : .16, 0, .75);
  const values = [length, degrees, damping];
  const period = (2 * Math.PI / Math.sqrt(GRAVITY / length - damping * damping)).toFixed(2);
  const durationMs = 14000;
  const coefficient = damping / Math.sqrt(GRAVITY / length - damping * damping);
  const frequency = Math.sqrt(GRAVITY / length - damping * damping);
  const formula = `${degrees}*exp(-${damping}*x)*(cos(${frequency.toFixed(7)}*x)+${coefficient.toFixed(7)}*sin(${frequency.toFixed(7)}*x))`;
  const title = `Pendulum · ${length} m`;
  const slides = [
    {
      title: "A swing losing energy",
      node: { kind: "pendulum", label: "Pendulum bob and equilibrium line", data: { values } },
      narration: `This ${length} metre pendulum starts at ${degrees} degrees. Its period is about ${period} seconds in this small-angle model. ` +
        (damping ? "Watch the bob cover a smaller arc as air resistance removes energy." : "With zero damping the model keeps the same swing amplitude."),
    },
    {
      title: "Read the swing as a curve",
      node: { kind: "plot", data: { formula, domain: [0, 12], yDomain: [-degrees * 1.1, degrees * 1.1], labels: ["Time (s)", "Angle (°)"] } },
      narration: "Time goes left to right. The peak of the curve is where the bob briefly turns around. Change the length or the damping in a follow-up and compare both curves on this board.",
    },
  ];
  const lines = slides.flatMap(({ title, node, narration }, index) => [
    { op: "scene", v: 1, id: "pendulum-" + index, title, durationMs },
    { op: "add", id: "swing", x: 42, y: 26, w: 876, h: 478, color: "#9debd2", ...node },
    { op: "narrate", text: narration, at: 0, durationMs, highlight: "swing" },
  ]);
  return { title, lines: [...lines, { op: "end" }].map(line => JSON.stringify(line)) };
}
