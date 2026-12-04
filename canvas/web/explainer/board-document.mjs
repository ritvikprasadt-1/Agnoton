import { parseDocument } from "./dsl.mjs";

export const BOARD_SECTION_LIMIT = 24;
export const BOARD_SNAPSHOT_LIMIT = 850000;

export function sectionScenes(document, section) {
  return document.scenes.map(scene => ({ ...scene, id: "page-" + section + "-" + scene.id }));
}

export function decodeBoard(snapshot) {
  if (typeof snapshot !== "string" || snapshot.length > BOARD_SNAPSHOT_LIMIT) throw new Error("Invalid board size");
  const saved = JSON.parse(snapshot);
  if (saved.version !== 1 || !Array.isArray(saved.sections) || saved.sections.length > BOARD_SECTION_LIMIT) {
    throw new Error("Invalid board format");
  }
  const sections = saved.sections.map(section => {
    if (typeof section.title !== "string" || section.title.length > 160 || !Array.isArray(section.lines)) throw new Error("Invalid section");
    return { title: section.title, lines: section.lines, document: parseDocument(section.lines) };
  });
  return { ...saved, sections };
}

export function validMark(mark) {
  const coordinate = value => Number.isFinite(value) && Math.abs(value) <= 100000;
  if (!mark || !coordinate(mark.x) || !coordinate(mark.y)) return false;
  if (mark.kind === "pen") {
    return Array.isArray(mark.points) && mark.points.length >= 4 && mark.points.length <= 482 &&
      mark.points.length % 2 === 0 && mark.points.every(coordinate);
  }
  return ["rect", "ellipse"].includes(mark.kind) && coordinate(mark.w) && coordinate(mark.h) && mark.w > 0 && mark.h > 0;
}
