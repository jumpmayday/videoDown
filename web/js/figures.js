/**
 * 试卷配图：原创规范几何图 + 看图写话简笔画。
 * 不使用课文插图、扫描真卷或 emoji。画不出像样的图就不要调用。
 */

const INK = "#2a2a2a";

function svg(vb, inner, cls) {
  return `<svg class="${cls || "scene"}" viewBox="${vb}" xmlns="http://www.w3.org/2000/svg" role="img">
    <rect width="100%" height="100%" fill="#fffdf8"/>
    ${inner}
  </svg>`;
}

function clockSvg(hour, minute) {
  const h = ((hour % 12) + minute / 60) * 30;
  const m = minute * 6;
  const hx = 90 + 38 * Math.sin((h * Math.PI) / 180);
  const hy = 90 - 38 * Math.cos((h * Math.PI) / 180);
  const mx = 90 + 54 * Math.sin((m * Math.PI) / 180);
  const my = 90 - 54 * Math.cos((m * Math.PI) / 180);
  let ticks = "";
  for (let i = 0; i < 60; i += 1) {
    const a = (i * 6 * Math.PI) / 180;
    const inner = i % 5 === 0 ? 68 : 74;
    const x1 = 90 + inner * Math.sin(a);
    const y1 = 90 - inner * Math.cos(a);
    const x2 = 90 + 78 * Math.sin(a);
    const y2 = 90 - 78 * Math.cos(a);
    ticks += `<line x1="${x1.toFixed(1)}" y1="${y1.toFixed(1)}" x2="${x2.toFixed(1)}" y2="${y2.toFixed(1)}" stroke="${INK}" stroke-width="${i % 5 === 0 ? 2 : 0.8}"/>`;
  }
  let nums = "";
  for (let n = 1; n <= 12; n += 1) {
    const a = (n * 30 * Math.PI) / 180;
    const x = 90 + 56 * Math.sin(a);
    const y = 90 - 56 * Math.cos(a) + 4;
    nums += `<text x="${x.toFixed(1)}" y="${y.toFixed(1)}" text-anchor="middle" font-size="13" font-family="Noto Serif SC, serif" fill="${INK}">${n}</text>`;
  }
  return svg(
    "0 0 180 180",
    `<circle cx="90" cy="90" r="82" fill="#fff" stroke="${INK}" stroke-width="3"/>
     <circle cx="90" cy="90" r="78" fill="none" stroke="${INK}" stroke-width="1"/>
     ${ticks}${nums}
     <line x1="90" y1="90" x2="${hx.toFixed(1)}" y2="${hy.toFixed(1)}" stroke="${INK}" stroke-width="4" stroke-linecap="round"/>
     <line x1="90" y1="90" x2="${mx.toFixed(1)}" y2="${my.toFixed(1)}" stroke="${INK}" stroke-width="2.2" stroke-linecap="round"/>
     <circle cx="90" cy="90" r="3.5" fill="${INK}"/>`,
    "scene clock-fig",
  );
}

function isoBox(x, y, w, h, d, fill) {
  const dx = d * 0.55;
  const dy = d * 0.32;
  const f = `${x},${y - h} ${x + w},${y - h} ${x + w},${y} ${x},${y}`;
  const top = `${x},${y - h} ${x + dx},${y - h - dy} ${x + w + dx},${y - h - dy} ${x + w},${y - h}`;
  const side = `${x + w},${y - h} ${x + w + dx},${y - h - dy} ${x + w + dx},${y - dy} ${x + w},${y}`;
  const hidden1 = `${x},${y} ${x + dx},${y - dy}`;
  const hidden2 = `${x + dx},${y - dy} ${x + dx},${y - h - dy}`;
  const hidden3 = `${x + dx},${y - dy} ${x + w + dx},${y - dy}`;
  return `<polygon points="${top}" fill="${fill}" stroke="${INK}" stroke-width="1.4"/>
    <polygon points="${side}" fill="${fill}" stroke="${INK}" stroke-width="1.4" opacity="0.92"/>
    <polygon points="${f}" fill="${fill}" stroke="${INK}" stroke-width="1.4"/>
    <polyline points="${hidden1} ${hidden2}" fill="none" stroke="${INK}" stroke-width="1" stroke-dasharray="3 2" opacity="0.7"/>
    <polyline points="${hidden3}" fill="none" stroke="${INK}" stroke-width="1" stroke-dasharray="3 2" opacity="0.7"/>`;
}

function sphere(cx, cy, r) {
  return `<circle cx="${cx}" cy="${cy}" r="${r}" fill="#e7eef3" stroke="${INK}" stroke-width="1.5"/>
    <ellipse cx="${cx}" cy="${cy}" rx="${r}" ry="${(r * 0.38).toFixed(1)}" fill="none" stroke="${INK}" stroke-width="1.1"/>
    <ellipse cx="${cx}" cy="${cy}" rx="${(r * 0.36).toFixed(1)}" ry="${r}" fill="none" stroke="${INK}" stroke-width="1.1"/>
    <ellipse cx="${cx - r * 0.28}" cy="${cy - r * 0.32}" rx="${r * 0.22}" ry="${r * 0.14}" fill="#fff" opacity="0.7"/>`;
}

function cylinder(cx, yTop, r, h) {
  const yb = yTop + h;
  return `<path d="M ${cx - r} ${yTop} L ${cx - r} ${yb} A ${r} ${r * 0.38} 0 0 0 ${cx + r} ${yb} L ${cx + r} ${yTop} A ${r} ${r * 0.38} 0 0 1 ${cx - r} ${yTop}" fill="#d9eaf2" stroke="${INK}" stroke-width="1.5"/>
    <ellipse cx="${cx}" cy="${yTop}" rx="${r}" ry="${r * 0.38}" fill="#f2f7fb" stroke="${INK}" stroke-width="1.5"/>
    <ellipse cx="${cx}" cy="${yb}" rx="${r}" ry="${r * 0.38}" fill="none" stroke="${INK}" stroke-width="1.1" stroke-dasharray="3 2"/>`;
}

function caption(x, y, text) {
  return `<text x="${x}" y="${y}" text-anchor="middle" font-size="13" font-family="Noto Serif SC, serif" fill="${INK}">${text}</text>`;
}

function solidsRow() {
  return svg(
    "0 0 500 180",
    `${isoBox(28, 130, 78, 48, 44, "#cfe4f3")}
     ${caption(78, 168, "长方体")}
     ${isoBox(175, 130, 52, 52, 52, "#f3d39a")}
     ${caption(214, 168, "正方体")}
     ${sphere(320, 98, 36)}
     ${caption(320, 168, "球")}
     ${cylinder(430, 58, 26, 70)}
     ${caption(430, 168, "圆柱")}`,
  );
}

function planeRow() {
  return svg(
    "0 0 500 150",
    `<circle cx="55" cy="62" r="34" fill="#fff" stroke="${INK}" stroke-width="1.6"/>
     ${caption(55, 130, "圆")}
     <rect x="118" y="28" width="68" height="68" fill="#fff" stroke="${INK}" stroke-width="1.6"/>
     ${caption(152, 130, "正方形")}
     <polygon points="248,96 282,28 316,96" fill="#fff" stroke="${INK}" stroke-width="1.6"/>
     ${caption(282, 130, "三角形")}
     <rect x="348" y="40" width="96" height="52" fill="#fff" stroke="${INK}" stroke-width="1.6"/>
     ${caption(396, 130, "长方形")}`,
  );
}

function anglesRow() {
  return svg(
    "0 0 480 140",
    `<path d="M30 110 L30 30 L110 110" fill="none" stroke="${INK}" stroke-width="1.8" stroke-linejoin="miter"/>
     <rect x="30" y="98" width="12" height="12" fill="none" stroke="${INK}" stroke-width="1.3"/>
     ${caption(70, 132, "直角")}
     <path d="M170 110 L250 40 L290 110" fill="none" stroke="${INK}" stroke-width="1.8"/>
     <path d="M186 96 A28 28 0 0 0 232 88" fill="none" stroke="${INK}" stroke-width="1.2"/>
     ${caption(230, 132, "锐角")}
     <path d="M330 110 L470 110 L390 36" fill="none" stroke="${INK}" stroke-width="1.8"/>
     <path d="M368 110 A40 40 0 0 0 418 84" fill="none" stroke="${INK}" stroke-width="1.2"/>
     ${caption(400, 132, "钝角")}`,
  );
}

function rectDims(length, width) {
  const L = 210;
  const W = Math.max(70, Math.round((width / length) * 130));
  const x = 40;
  const y = 28;
  return svg(
    "0 0 300 180",
    `<rect x="${x}" y="${y}" width="${L}" height="${W}" fill="#f7f1e3" stroke="${INK}" stroke-width="1.7"/>
     <text x="${x + L / 2}" y="${y - 8}" text-anchor="middle" font-size="13" fill="${INK}">${length} 厘米</text>
     <text x="${x + L + 10}" y="${y + W / 2 + 4}" font-size="13" fill="${INK}">${width} 厘米</text>
     <line x1="${x}" y1="${y - 4}" x2="${x + L}" y2="${y - 4}" stroke="${INK}" stroke-width="0.8"/>
     <line x1="${x + L + 6}" y1="${y}" x2="${x + L + 6}" y2="${y + W}" stroke="${INK}" stroke-width="0.8"/>`,
  );
}

/** 看图写话：线稿插画，禁止几何色块小人 */
const SCENE_IMG = {
  park: "./img/writing-park.jpg",
  spring: "./img/writing-spring.jpg",
  school: "./img/writing-school.jpg",
  family: "./img/writing-family.jpg",
};

function sceneImg(key, alt) {
  const src = SCENE_IMG[key];
  if (!src) return "";
  return `<img class="scene-img" src="${src}" alt="${alt}" />`;
}

const NAMED = {
  "g1-solid": solidsRow,
  solids: solidsRow,
  "g1-plane": planeRow,
  planes: planeRow,
  "g2-angle": anglesRow,
  angles: anglesRow,
};

export function renderFigure(fig) {
  if (!fig) return "";
  if (typeof fig === "string") {
    if (SCENE_IMG[fig]) {
      return sceneImg(fig, "看图写话插图");
    }
    const fn = NAMED[fig];
    return fn ? fn() : "";
  }
  if (fig.type === "clock") return clockSvg(fig.hour || 3, fig.minute || 0);
  if (fig.type === "rect") return rectDims(fig.length || 8, fig.width || 5);
  if (fig.type === "named") {
    if (SCENE_IMG[fig.name]) return sceneImg(fig.name, "看图写话插图");
    const fn = NAMED[fig.name];
    return fn ? fn() : "";
  }
  return "";
}
