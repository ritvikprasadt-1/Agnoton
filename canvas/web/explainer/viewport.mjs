import { three, orbitControls, gltfExporter } from "./vendor.mjs";

const CYAN = 0x78efff, PINK = 0xfe92db, AMBER = 0xffcf87;
const SPIN_AXIS = [0, 1, 0];

function painter(T, type) {
  const image = document.createElement("canvas");
  image.width = 512; image.height = 256;
  const ctx = image.getContext("2d");
  const shade = ctx.createLinearGradient(0, 0, 0, image.height);
  const colors = type === "globe" ? ["#92d7fa","#1d588a","#223ab0","#68c6ed"] : ["#abe9ff","#6264cf","#27285a","#e4a3ec"];
  colors.forEach((color, i) => shade.addColorStop(i / (colors.length - 1), color));
  ctx.fillStyle = shade;
  ctx.fillRect(0, 0, image.width, image.height);
  let seed = 12;
  const noise = () => ((seed = (1664525 * seed + 1013904223) >>> 0) / 4294967296);
  for (let i = 0; i < 4200; i++) {
    const x = noise() * image.width, y = noise() * image.height;
    ctx.fillStyle = i % 2 ? "rgba(239,235,255,.12)" : "rgba(24,32,92,.11)";
    ctx.fillRect(x, y, 1 + noise() * 6, 1 + noise() * 2);
  }
  if (type === "globe") {
    // Deliberately schematic coastlines, in longitude/latitude texture coordinates.
    const continents = [
      [[46,61],[77,33],[140,47],[156,59],[137,82],[118,94],[117,116],[89,96],[69,80],[52,83]],
      [[116,116],[145,106],[171,132],[158,171],[139,198],[129,175],[123,148]],
      [[233,68],[241,53],[282,40],[317,51],[371,42],[433,49],[476,67],[455,91],[410,106],[382,96],[346,128],[322,110],[299,95],[274,101]],
      [[238,103],[275,101],[292,128],[271,168],[254,185],[234,153],[226,127]],
      [[362,112],[389,111],[411,119],[405,124],[382,121]],
      [[388,145],[416,131],[445,142],[446,166],[408,171],[392,160]],
      [[186,22],[219,23],[221,42],[199,58],[185,44]],
    ];
    ctx.strokeStyle = "#a8ffc7"; ctx.lineWidth = 2;
    for (const polygon of continents) {
      ctx.beginPath();
      polygon.forEach(([x,y], i) => i ? ctx.lineTo(x,y) : ctx.moveTo(x,y));
      ctx.closePath(); ctx.fillStyle = "#54b48f"; ctx.fill(); ctx.stroke();
    }
    ctx.fillStyle = "rgba(233,246,255,.72)";
    ctx.fillRect(0, 0, image.width, 15);
    ctx.fillRect(0, image.height - 13, image.width, 13);
  }
  const texture = new T.CanvasTexture(image);
  texture.colorSpace = T.SRGBColorSpace;
  return texture;
}

function line(T, points, color, opacity = 1) {
  return new T.Line(new T.BufferGeometry().setFromPoints(points),
    new T.LineBasicMaterial({ color, transparent: opacity < 1, opacity }));
}
function ring(T, radius, color, thickness = .012) {
  const mesh = new T.Mesh(new T.TorusGeometry(radius, thickness, 6, 88), new T.MeshBasicMaterial({ color }));
  mesh.rotation.x = Math.PI / 2;
  return mesh;
}
function axis(T) {
  return line(T, [new T.Vector3(0, -2, 0), new T.Vector3(0, 2, 0)], 0x9ac0df, .62);
}
function sphere(T, radius, color, type) {
  return new T.Mesh(new T.SphereGeometry(radius, 48, 32), new T.MeshStandardMaterial({
    color, roughness: .56, metalness: .15, ...(type ? { map: painter(T, type) } : {}),
  }));
}

function pulsar(T, root, fixed, highlights) {
  root.add(sphere(T, .69, 0xd5dbff, "pulsar"));
  const magnet = new T.Group();
  magnet.rotation.z = -.62;
  root.add(magnet);
  for (let loop = 0; loop < 10; loop++) {
    const phi = loop * Math.PI / 5, curve = [];
    for (let i = 0; i <= 56; i++) {
      const a = .62 + (Math.PI - 1.24) * i / 56;
      const r = (1.46 + .22 * (loop % 2)) * Math.sin(a) ** 2;
      curve.push(new T.Vector3(r * Math.sin(a) * Math.cos(phi), r * Math.cos(a), r * Math.sin(a) * Math.sin(phi)));
    }
    magnet.add(line(T, curve, loop % 2 ? CYAN : PINK, .62));
  }
  if (!highlights.length || highlights.includes("magnetic-beams")) {
    for (const sign of [-1, 1]) {
      for (const [radius, opacity] of [[.47, .18],[.28, .31],[.078, .69]]) {
        const beam = new T.Mesh(new T.ConeGeometry(radius, 1.66, 40, 1, true),
          new T.MeshBasicMaterial({ color: sign === 1 ? CYAN : PINK, transparent: true, opacity, depthWrite: false, side: T.DoubleSide }));
        beam.position.y = sign * 1.53;
        if (sign === 1) beam.rotation.z = Math.PI;
        magnet.add(beam);
      }
    }
  }
  if (highlights.includes("rotation-axis")) fixed.add(axis(T), ring(T, 1.12, 0x435889));
  if (!highlights.includes("observer")) return null;
  const direction = new T.Vector3(.58,.81,.12).normalize();
  const material = new T.MeshBasicMaterial({ color: 0x9295bb });
  const marker = new T.Mesh(new T.SphereGeometry(.10, 18, 12), material);
  marker.position.copy(direction).multiplyScalar(2.18);
  fixed.add(marker, line(T, [new T.Vector3(), marker.position], 0x9ca8c4, .32));
  return () => {
    const magneticAxis = new T.Vector3(...SPIN_AXIS).applyQuaternion(magnet.quaternion).applyQuaternion(root.quaternion);
    const pulse = Math.abs(direction.dot(magneticAxis)) > .978;
    material.color.setHex(pulse ? 0xffe6ad : 0x919bc8);
    marker.scale.setScalar(pulse ? 1.72 : 1);
    return pulse;
  };
}

function globe(T, root, fixed, highlights) {
  root.add(sphere(T, 1.12, 0xffffff, "globe"));
  if (highlights.includes("rotation-axis")) fixed.add(axis(T));
  if (!highlights.includes("grid")) return;
  for (let degrees = -60; degrees <= 60; degrees += 30) {
    const latitude = degrees * Math.PI / 180;
    const parallel = ring(T, 1.134 * Math.cos(latitude), degrees === 0 ? AMBER : CYAN, .009);
    parallel.position.y = 1.134 * Math.sin(latitude);
    root.add(parallel);
  }
  for (let i = 0; i < 6; i++) {
    const meridian = ring(T, 1.134, i === 0 ? AMBER : CYAN, .009);
    meridian.rotation.set(0, i * Math.PI / 6, 0);
    root.add(meridian);
  }
}

function cutaway(T, root) {
  const layers = [[1.38, 0xf6a354], [1.23, 0xffcd75], [1.04, 0xf18ba8], [.85, 0xa991f0],
    [.66, 0x71a4ef], [.47, 0x80dde2], [.27, 0xffeed0]];
  layers.forEach(([radius, color], index) => {
    const inner = layers[index + 1]?.[0] ?? 0;
    const shell = new T.Mesh(new T.SphereGeometry(radius, 46, 24, Math.PI, Math.PI),
      new T.MeshStandardMaterial({ color, roughness: .74 }));
    const crossSection = inner
      ? new T.RingGeometry(inner, radius, 80)
      : new T.CircleGeometry(radius, 80);
    const face = new T.Mesh(crossSection, new T.MeshBasicMaterial({ color, side: T.DoubleSide }));
    const outline = ring(T, radius, 0xfff1d2, .009);
    outline.rotation.x = 0;
    outline.position.z = .012;
    root.add(shell, face, outline);
  });
}

function horizon(T, root, fixed) {
  fixed.add(new T.Mesh(new T.SphereGeometry(.62, 40, 28), new T.MeshBasicMaterial({ color: 0x03030d })));
  const disk = new T.Group();
  disk.rotation.x = .34;
  root.add(disk);
  for (let i = 0; i < 19; i++) {
    const color = new T.Color().setHSL(.038 + i * .0039, .92, .67 - i * .009);
    const trace = ring(T, .76 + i * .053, color, .015);
    trace.position.y = Math.sin(i * 2) * .017;
    disk.add(trace);
  }
  const boundary = ring(T, .639, 0xffc96a, .015);
  boundary.rotation.x = 0;
  fixed.add(boundary);
}

function shapes(T, root, meshes) {
  const geometry = {
    sphere: () => new T.SphereGeometry(.7, 34, 24),
    cube: () => new T.BoxGeometry(1.2,1.2,1.2),
    cone: () => new T.ConeGeometry(.68,1.3,32),
    cylinder: () => new T.CylinderGeometry(.59,.59,1.25,32),
    torus: () => new T.TorusGeometry(.65,.21,18,48),
    octahedron: () => new T.OctahedronGeometry(.8),
  };
  for (const item of meshes) {
    const mesh = new T.Mesh(geometry[item.shape](), new T.MeshStandardMaterial({ color: item.color, roughness: .45, metalness: .15 }));
    mesh.position.set(...item.position);
    mesh.scale.set(...item.scale);
    if (item.rotation) mesh.rotation.set(...item.rotation);
    mesh.add(new T.LineSegments(new T.EdgesGeometry(mesh.geometry, 24),
      new T.LineBasicMaterial({ color: 0xe1f1ff, opacity: .6, transparent: true })));
    root.add(mesh);
  }
  const box = new T.Box3().setFromObject(root), center = box.getCenter(new T.Vector3());
  for (const item of root.children) item.position.sub(center);
}

export async function openViewport(container, description) {
  const [T, Orbit] = await Promise.all([three(), orbitControls()]);
  const canvas = document.createElement("canvas");
  canvas.setAttribute("aria-label", "Interactive 3D model");
  const options = { alpha: true, antialias: true, preserveDrawingBuffer: true };
  const context = canvas.getContext("webgl2", options);
  if (!context) throw new Error("WebGL 2 unavailable");
  const renderer = new T.WebGLRenderer({ canvas, context, ...options });
  renderer.setClearColor(0x11152d, 0);
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 1.6));
  const world = new T.Scene();
  const lesson = new T.Group(), root = new T.Group(), fixed = new T.Group();
  lesson.add(root, fixed);
  world.add(lesson, new T.HemisphereLight(0xc6dcff, 0x6246aa, 2.45));
  const light = new T.DirectionalLight(0xffd8f0, 2.16);
  light.position.set(3, 4, 4); world.add(light);
  const kind = description.type;
  const highlights = description.highlights ?? [];
  const pulse = kind === "pulsar" ? pulsar(T, root, fixed, highlights) : null;
  if (kind === "globe") globe(T, root, fixed, highlights);
  else if (kind === "stellar-cutaway") cutaway(T, root);
  else if (kind === "horizon") horizon(T, root, fixed);
  else if (kind === "custom") shapes(T, root, description.meshes);
  const radius = Math.max(1, new T.Box3().setFromObject(lesson).getBoundingSphere(new T.Sphere()).radius);
  const camera = new T.PerspectiveCamera(39, 1, .07, 160);
  const initial = new T.Vector3(kind === "stellar-cutaway" ? -1.0 : 2.3, kind === "horizon" ? 2.1 : .85, 3.6)
    .normalize().multiplyScalar(radius * (kind === "pulsar" ? 2.70 : 2.75));
  camera.position.copy(initial);
  const controls = new Orbit(camera, canvas);
  controls.enablePan = false;
  controls.minDistance = radius * 1.25; controls.maxDistance = radius * 7;
  controls.update();
  container.replaceChildren(canvas);
  let released = false;
  function draw() {
    if (released) return;
    renderer.render(world, camera);
  }
  function fit() {
    const width = container.clientWidth || 480, height = container.clientHeight || 270;
    renderer.setSize(width, height, false);
    camera.aspect = width / height; camera.updateProjectionMatrix();
    draw();
  }
  controls.addEventListener("change", draw);
  const resize = new ResizeObserver(fit);
  resize.observe(container);
  fit();
  return {
    canvas,
    at(ms) {
      root.rotation.y = ms / 1000 * (description.spin ?? .24);
      canvas.dataset.angle = root.rotation.y.toFixed(3);
      if (pulse) canvas.dataset.pulse = String(pulse());
      draw();
    },
    rotate(step) {
      camera.position.applyAxisAngle(new T.Vector3(...SPIN_AXIS), step);
      controls.update(); draw();
    },
    reset() { camera.position.copy(initial); controls.target.set(0,0,0); controls.update(); draw(); },
    async export() {
      const Exporter = await gltfExporter();
      return new Exporter().parseAsync(lesson, { binary: true, maxTextureSize: 512 });
    },
    dispose() {
      released = true;
      resize.disconnect(); controls.dispose();
      lesson.traverse(item => {
        item.geometry?.dispose();
        item.material?.map?.dispose();
        item.material?.dispose();
      });
      renderer.dispose();
      const loss = context.getExtension("WEBGL_lose_context");
      loss?.loseContext();
      canvas.remove();
    },
  };
}
