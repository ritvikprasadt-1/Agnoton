const namespace = "http://www.w3.org/2000/svg";
const shapes = new Set(["svg", "g", "rect", "circle", "ellipse", "line", "polygon", "polyline", "path", "text", "title", "desc"]);
const attrs = new Set(("viewBox x y x1 y1 x2 y2 cx cy r rx ry width height d points fill stroke stroke-width stroke-linecap stroke-linejoin stroke-dasharray opacity font-size text-anchor transform").split(" "));

export function safeDiagram(svg, width, height) {
  const source = new DOMParser().parseFromString(svg, "image/svg+xml").documentElement;
  if (source.localName !== "svg" || !["", namespace, null].includes(source.namespaceURI)) throw new Error("Invalid SVG diagram");
  let count = 0;
  function normalize(node, depth) {
    if (!shapes.has(node.localName) || depth > 5 || ++count > 100) throw new Error("Unsupported diagram element");
    const safe = document.createElementNS(namespace, node.localName);
    for (const attribute of node.attributes) {
      if (attribute.name === "xmlns") continue;
      if (!attrs.has(attribute.name) || /url\s*\(|[<>;@]/i.test(attribute.value)) throw new Error("Unsupported diagram attribute");
      safe.setAttribute(attribute.name, attribute.value);
    }
    for (const child of node.childNodes) {
      if (child.nodeType === Node.ELEMENT_NODE) safe.append(normalize(child, depth + 1));
      else if (child.nodeType === Node.TEXT_NODE) safe.append(document.createTextNode(child.textContent.slice(0, 160)));
    }
    return safe;
  }
  const result = normalize(source, 0);
  result.setAttribute("viewBox", result.getAttribute("viewBox") ?? "0 0 960 540");
  result.setAttribute("width", width); result.setAttribute("height", height);
  return result;
}
let artSequence = 0;
export function illustrate(group, node, el) {
  const w = node.w, h = node.h;
  const [shadow, light, tint] = node.data.palette ?? ["#3b2a92", "#ff83b2", "#79ebfc"];
  const id = "art-" + (++artSequence);
  const gradient = el("radialGradient", { id, cx: "49%", cy: "52%", r: "64%" });
  gradient.append(el("stop", { offset: 0, "stop-color": light, "stop-opacity": .78 }),
    el("stop", { offset: ".39", "stop-color": shadow, "stop-opacity": .7 }),
    el("stop", { offset: 1, "stop-color": "#13162c", "stop-opacity": .03 }));
  const defs = el("defs"); defs.append(gradient); group.append(defs);
  group.append(el("rect", { width: w, height: h, fill: "url(#" + id + ")" }));
  let seed = 15;
  const random = () => ((seed = (1664525 * seed + 1013904223) >>> 0) / 4294967296);
  const wave = node.data.composition === "wavefield";
  const shell = node.data.composition === "stellar-layers";
  for (let i = 0; i < 130; i++) {
    const x = random() * w, y = random() * h;
    group.append(el("circle", { cx: x, cy: y, r: .4 + random() * 2.8,
      opacity: .12 + random() * .67, fill: [tint, "#fff5fe", light][i % 3] }));
  }
  for (let i = 0; i < 27; i++) {
    const a = random() * Math.PI * 2, r = (i + 1) * Math.min(w,h) / 66;
    const stroke = [tint, light, "#f7c5ff"][i % 3];
    const path = wave
      ? "M0 " + (h * .22 + i * h / 45) + " Q " + w * .27 + " " + (h * .82 - i * 3) + " " + w * .51 + " " + h * .49 +
        " T " + w + " " + (h * .21 + i * 2)
      : "M" + (w / 2 + Math.cos(a) * r) + " " + (h / 2 + Math.sin(a) * r) +
        " A" + (r * (shell ? 1.06 : 1.68)) + " " + r + " " + (i * 7) + " 1 1 " +
        (w / 2 + Math.cos(a + 1.07) * r) + " " + (h / 2 + Math.sin(a + 1.07) * r);
    group.append(el("path", { d: path, fill: "none", stroke, "stroke-width": 2 + i % 3, opacity: .14 + i % 4 * .08 }));
  }
  if (shell) group.append(el("circle", { cx: w / 2, cy: h / 2, r: h * .066, fill: "#fff2bc", stroke: light, "stroke-width": 8 }));
}
