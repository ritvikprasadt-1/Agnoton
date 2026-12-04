export async function math() { return (await import("katex")).default; }
export async function arithmetic() { return await import("mathjs/number"); }
export async function strokes() { return (await import("roughjs")).default; }
export async function gif() { return (await import("gifenc")).default; }
export async function vectorEditor() { return (await import("konva")).default; }
export async function three() { return await import("three"); }
export async function orbitControls() { return (await import("three/addons/controls/OrbitControls.js")).OrbitControls; }
export async function gltfExporter() { return (await import("three/addons/exporters/GLTFExporter.js")).GLTFExporter; }
