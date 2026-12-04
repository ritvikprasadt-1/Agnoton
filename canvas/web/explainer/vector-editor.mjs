import { BOARD } from "./dsl.mjs";
import { vectorEditor } from "./vendor.mjs";

const ink = "#ffce9e";
export function shapeAttributes(item) {
  const { x, y, w, h, color = ink } = item;
  const line = { fill: "none", stroke: color, "stroke-width": 4, "stroke-linejoin": "round", "stroke-linecap": "round" };
  if (item.kind === "rect") return ["rect", { x, y, width: w, height: h, rx: 10, ...line }];
  if (item.kind === "ellipse") return ["ellipse", { cx: x + w / 2, cy: y + h / 2, rx: w / 2, ry: h / 2, ...line }];
  return ["polyline", { points: item.points.join(" "), transform: "translate(" + x + " " + y + ")", ...line }];
}

export async function openEditor(container) {
  const K = await vectorEditor();
  const stage = new K.Stage({ container, width: 480, height: 270, listening: true });
  const layer = new K.Layer();
  stage.add(layer);
  const objects = new K.Group();
  layer.add(objects);
  let view = { x: 0, y: 0, zoom: 1 };
  function fit() {
    const width = container.clientWidth || 480, height = container.clientHeight || 270;
    stage.size({ width, height });
    const scale = width * view.zoom / BOARD.width;
    objects.scale({ x: scale, y: scale });
    objects.position({ x: -view.x * scale, y: -view.y * scale });
    layer.batchDraw();
  }
  const resize = new ResizeObserver(fit);
  resize.observe(container);
  fit();
  const kinds = { rect: K.Rect, ellipse: K.Ellipse, pen: K.Line };
  return {
    draw(items, selected) {
      objects.destroyChildren();
      items.forEach((item, index) => {
        const { x, y, w, h, color = ink } = item;
        const geometry = item.kind === "rect" ? { x, y, width: w, height: h, cornerRadius: 10, fill: "rgba(0,0,0,0)" } :
          item.kind === "ellipse" ? { x: x + w / 2, y: y + h / 2, radiusX: w / 2, radiusY: h / 2, fill: "rgba(0,0,0,0)" } :
            { x, y, points: item.points, lineCap: "round", lineJoin: "round" };
        const shape = new kinds[item.kind]({ ...geometry, stroke: color, strokeWidth: 4, hitStrokeWidth: 18,
          ...(selected === index ? { dash: [9,6], shadowColor: color, shadowBlur: 9 } : {}) });
        shape.setAttr("vectorIndex", index);
        objects.add(shape);
      });
      layer.draw();
    },
    hit(event) {
      const bounds = container.getBoundingClientRect();
      return stage.getIntersection({ x: event.clientX - bounds.left, y: event.clientY - bounds.top })?.getAttr("vectorIndex");
    },
    view(next) { view = next; fit(); },
  };
}
