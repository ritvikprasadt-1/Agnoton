export async function math() { return (await import("katex")).default; }
export async function diagrams() { return (await import("mermaid")).default; }
export async function arithmetic() { return await import("mathjs/number"); }
export async function strokes() { return (await import("roughjs")).default; }
export async function gif() { return (await import("gifenc")).default; }
