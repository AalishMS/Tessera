// Every widget on the page is a picture the app drew (faces/), shown on a canvas so that a new look can sweep across
// the whole page mark by mark. Only the digital clock is drawn here, because it runs.
import { CW, CH, GAP, WALLS, SKINS, HOME, SIZED, WIDGETS } from "./faces.js";

const root = document.documentElement;
const $ = (s, from = document) => from.querySelector(s);
const $$ = (s, from = document) => [...from.querySelectorAll(s)];
const make = (tag, props = {}, ...kids) => { const e = Object.assign(document.createElement(tag), props); e.append(...kids); return e; };
const still = matchMedia("(prefers-reduced-motion: reduce)");

// ---- looks ----

const look = { grain: "pixel", wall: "leaves" };
const wallOf = (id) => WALLS.find((w) => w.id === id);
/** The folder a look's pictures are in. Dots are the same on every wallpaper, so they only come light and dark. */
const skinOf = (grain, wall) => grain === "dots" ? (wallOf(wall).dark ? "dots-dark" : "dots-light") : `${grain}-${wall}`;

const images = new Map();
function image(src) {
  if (!images.has(src)) {
    const img = new Image();
    img.src = src;
    images.set(src, img.decode().then(() => img, (e) => { images.delete(src); throw e; }));
  }
  return images.get(src);
}
const sheet = (skin, name) => image(`faces/${skin}/${name}.${skin.startsWith("dots") ? "webp" : "avif"}`);

/** Draws the face at cell x,y of a sheet that is `across` cells wide over the whole of a w x h area. */
function face(ctx, img, across, at, w, h) {
  const k = img.naturalWidth / (across * CW);
  ctx.imageSmoothingQuality = "high";
  ctx.drawImage(img, Math.floor(at.x * CW * k), Math.floor(at.y * CH * k), (at.w * CW - GAP) * k, (at.h * CH - GAP) * k, 0, 0, w, h);
}

// ---- canvases that turn from one picture into the next ----

const SPEED = 1.7;   // how fast a new look travels, in px per ms
const GROW = 300;    // how long one mark takes, in ms
const turning = new Set();
const surfaces = [];
const scratch = document.createElement("canvas");

class Surface {
  /** `load(look)` resolves to a function (ctx, w, h) that draws the picture in CSS pixels. */
  constructor(canvas, load, { cell = 9, density = 3 } = {}) {
    Object.assign(this, { canvas, load, cell, density, now: null, turn: 0, near: false, stale: true });
    this.ctx = canvas.getContext("2d");
    surfaces.push(this);
    sizes.observe(canvas);
    nearby.observe(canvas);
  }
  /** The picture of the current look at the current size, or null if there is nothing to draw on or it did not load. */
  async picture() {
    const w = this.canvas.clientWidth, h = this.canvas.clientHeight;
    if (!w || !h) return null;
    try {
      const draw = await this.load({ ...look, skin: skinOf(look.grain, look.wall) });
      const dpr = Math.min(devicePixelRatio || 1, this.density);
      const c = document.createElement("canvas");
      c.width = Math.round(w * dpr); c.height = Math.round(h * dpr);
      const ctx = c.getContext("2d");
      ctx.scale(c.width / w, c.height / h);
      draw(ctx, w, h);
      return c;
    } catch (e) { console.warn("Could not draw a widget", e); return null; }
  }
  /** Draws the current look, at once or as a wave {x, y, at} spreading over the window. */
  async refresh(wave) {
    const turn = ++this.turn;
    this.stale = false;
    const next = await this.picture();
    if (next && turn === this.turn) this.become(next, wave);
  }
  become(next, wave) {
    turning.delete(this);
    const box = this.canvas.getBoundingClientRect(), seen = box.bottom > 0 && box.top < innerHeight;
    if (!wave || !seen || still.matches || document.hidden) {
      this.now = next;
      this.canvas.width = next.width; this.canvas.height = next.height;
      this.ctx.drawImage(next, 0, 0);
      return;
    }
    if (this.canvas.width !== next.width || this.canvas.height !== next.height) { this.canvas.width = next.width; this.canvas.height = next.height; }
    const d = next.width / box.width, size = this.cell * d;
    const cols = Math.ceil(next.width / size), rows = Math.ceil(next.height / size);
    const starts = new Float32Array(cols * rows);
    const speed = wave.speed || SPEED;
    for (let r = 0; r < rows; r++) for (let c = 0; c < cols; c++) {
      const x = box.left + (c + .5) * this.cell - wave.x, y = box.top + (r + .5) * this.cell - wave.y;
      // A little unevenness, or the edge reads as a circle being drawn.
      starts[r * cols + c] = wave.at + Math.hypot(x, y) / speed + ((c * 7 + r * 13) % 11) * 9;
    }
    this.change = { next, size, cols, rows, starts, square: look.grain === "pixel", grow: wave.grow || GROW };
    if (!turning.size) requestAnimationFrame(frame);
    turning.add(this);
  }
  /** One frame of a change. Returns true while there is more to do. */
  step(t) {
    const { next, size, cols, rows, starts, square, grow } = this.change;
    const { ctx } = this, W = next.width, H = next.height;
    const p = new Path2D();
    let busy = false;
    for (let r = 0; r < rows; r++) {
      let run = 0;
      for (let c = 0; c <= cols; c++) {
        const k = c < cols ? (t - starts[r * cols + c]) / grow : -1;
        if (k >= 1) { run++; continue; }
        if (run) { p.rect((c - run) * size, r * size, run * size, size); run = 0; }
        if (c === cols) break;
        busy = true;
        if (k <= 0) continue;
        const e = 1 - (1 - k) * (1 - k), x = (c + .5) * size, y = (r + .5) * size;
        if (square) p.rect(x - e * size / 2, y - e * size / 2, e * size, e * size);
        else { p.moveTo(x + e * size * .7, y); p.arc(x, y, e * size * .7, 0, 7); }
      }
    }
    if (!busy) { this.now = next; this.change = null; ctx.clearRect(0, 0, W, H); ctx.drawImage(next, 0, 0); return false; }
    if (scratch.width < W) scratch.width = W;
    if (scratch.height < H) scratch.height = H;
    const s = scratch.getContext("2d");
    s.globalCompositeOperation = "source-over";
    s.clearRect(0, 0, W, H);
    s.fill(p);
    s.globalCompositeOperation = "source-in";
    s.drawImage(next, 0, 0);
    ctx.clearRect(0, 0, W, H);
    if (this.now) ctx.drawImage(this.now, 0, 0);
    ctx.globalCompositeOperation = "destination-out";
    ctx.fill(p);
    ctx.globalCompositeOperation = "lighter";
    ctx.drawImage(scratch, 0, 0, W, H, 0, 0, W, H);
    ctx.globalCompositeOperation = "source-over";
    return true;
  }
}

function frame(t) {
  for (const s of turning) if (!s.step(t)) turning.delete(s);
  if (turning.size) requestAnimationFrame(frame);
}

const surfaceOf = (canvas) => surfaces.find((s) => s.canvas === canvas);
const nearby = new IntersectionObserver((seen) => {
  for (const e of seen) {
    const s = surfaceOf(e.target);
    s.near = e.isIntersecting;
    if (s.near && s.stale && started) s.refresh();
  }
}, { rootMargin: "600px 0px" });
const sizes = new ResizeObserver((seen) => {
  if (!started) return;
  for (const e of seen) { const s = surfaceOf(e.target); if (s.near) s.refresh(); else s.stale = true; }
});
let started = false;

// ---- painters ----

function cover(img, w, h, fx, fy) {
  const k = Math.max(w / img.naturalWidth, h / img.naturalHeight), sw = w / k, sh = h / k;
  const at = (all, part, f) => Math.min(Math.max(all * f - part / 2, 0), all - part);
  return [at(img.naturalWidth, sw, fx), at(img.naturalHeight, sh, fy), sw, sh];
}

const BAYER = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5].map((v) => (v + .5) / 16 - .5);

/** The wallpaper, made of the same marks as the widgets on it. */
async function wallpaper({ grain, wall, skin }) {
  const img = await image(`faces/${wall}.webp`), { fx, fy } = wallOf(wall);
  return (ctx, w, h) => {
    const crop = cover(img, w, h, fx, fy);
    ctx.imageSmoothingQuality = "high";
    if (grain === "smooth") { ctx.drawImage(img, ...crop, 0, 0, w, h); return; }
    const size = grain === "pixel" ? (w < 700 ? 4 : 6) : (w < 700 ? 6 : 8);
    const cols = Math.ceil(w / size), rows = Math.ceil(h / size);
    const small = document.createElement("canvas");
    small.width = cols; small.height = rows;
    const s = small.getContext("2d", { willReadFrequently: true });
    s.imageSmoothingQuality = "high";
    s.drawImage(img, ...cover(img, cols, rows, fx, fy), 0, 0, cols, rows);
    const px = s.getImageData(0, 0, cols, rows), d = px.data;
    if (grain === "pixel") {
      // Fewer shades, not fewer hues: rounding each channel by itself would tint a blue picture green and purple.
      const steps = 9;
      for (let i = 0; i < d.length; i += 4) {
        const n = i / 4, v = (d[i] * .3 + d[i + 1] * .59 + d[i + 2] * .11) / 255 || .001;
        const to = Math.max(0, Math.round(v * steps + BAYER[(Math.floor(n / cols) % 4) * 4 + n % cols % 4] * .9)) / steps;
        for (let c = 0; c < 3; c++) d[i + c] *= to / v;
      }
      s.putImageData(px, 0, 0);
      ctx.imageSmoothingEnabled = false;
      ctx.drawImage(small, 0, 0, cols * size, rows * size);
      return;
    }
    const { dark } = wallOf(wall), light = new Float32Array(cols * rows);
    let lo = 1, hi = 0;
    for (let n = 0; n < light.length; n++) {
      const v = light[n] = (d[n * 4] * .3 + d[n * 4 + 1] * .59 + d[n * 4 + 2] * .11) / 255;
      lo = Math.min(lo, v); hi = Math.max(hi, v);
    }
    const plain = new Path2D(), red = new Path2D();
    for (let n = 0; n < light.length; n++) {
      const v = (light[n] - lo) / (hi - lo || 1), r = Math.sqrt(dark ? v : 1 - v) * size * .47;
      if (r < .4) continue;
      const x = (n % cols + .5) * size, y = (Math.floor(n / cols) + .5) * size;
      // As in the app's own dotted photos, what is really red stays red. Orange is not.
      const R = d[n * 4], G = d[n * 4 + 1], B = d[n * 4 + 2], p = R > 1.45 * Math.max(G, B) && G < 1.7 * B ? red : plain;
      p.moveTo(x + r, y); p.arc(x, y, r, 0, 7);
    }
    ctx.fillStyle = dark ? "#0d0d0d" : "#ececec"; ctx.fillRect(0, 0, w, h);
    ctx.fillStyle = dark ? "#b9b9b9" : "#5a5a5a"; ctx.fill(plain);
    ctx.fillStyle = SKINS[skin].pop; ctx.fill(red);
  };
}

/** The app's panel outline: a squircle, or a corner that climbs in steps. Measures in dp, as Shapes.kt does. */
function panel(ctx, w, h, dp, grain) {
  ctx.beginPath();
  if (grain === "pixel") {
    const c = 4.5 * dp, side = [[2, 0], [2, 1], [1, 1], [1, 2], [0, 2]];
    const pts = [...side.map(([x, y]) => [x * c, y * c]), ...side.map(([x, y]) => [x * c, h - y * c]).reverse(),
      ...side.map(([x, y]) => [w - x * c, h - y * c]), ...side.map(([x, y]) => [w - x * c, y * c]).reverse()];
    for (const [x, y] of pts) ctx.lineTo(x, y);
  } else {
    const max = Math.min(w, h) / 2, rad = Math.min(28 * dp, max), ext = Math.min(rad * 1.55, max), n = 2 + 2.6 * (1 - rad / max * .55);
    const f = (v) => Math.abs(v) ** (2 / n) * Math.sign(v) * ext;
    [[w - ext, ext, -1], [w - ext, h - ext, 0], [ext, h - ext, 1], [ext, ext, 2]].forEach(([x, y, q]) => {
      for (let i = 0; i <= 18; i++) { const a = (q + i / 18) * Math.PI / 2; ctx.lineTo(x + f(Math.cos(a)), y + f(Math.sin(a))); }
    });
  }
  ctx.closePath();
}

const FONT = {
  smooth: { big: [500, "Flex", 101], small: [500, "Flex", 16.7], base: 120 },
  // [weight, family, size, em per grid cell]: grid lettering is only sharp with whole pixels per cell.
  dots: { big: [600, "Dot", 115, .09], small: [600, "Dot", 16.7, .09], base: 125 },
  pixel: { big: [700, "Pixel", 111, .072], small: [400, "Pixel", 16.7, .09], base: 123 },
};
const day = new Intl.DateTimeFormat("en-GB", { weekday: "long", day: "numeric", month: "long" });
const hours12 = new Intl.DateTimeFormat(undefined, { hour: "numeric" }).resolvedOptions().hour12 ?? false;

/** The digital clock in its Classic design, at the visitor's own time. */
async function clock({ grain, skin }) {
  const { big, small, base } = FONT[grain], c = SKINS[skin];
  await Promise.all([big, small].map(([w, f]) => document.fonts.load(`${w} 20px ${f}`)));
  return (out, w, h) => {
    // Drawn large and scaled down like the app's pictures, or the smallest dots fade away.
    const dpr = 4, large = document.createElement("canvas");
    large.width = Math.round(w * dpr); large.height = Math.round(h * dpr);
    const ctx = large.getContext("2d");
    ctx.scale(dpr, dpr);
    const dp = w / 348, now = new Date(), hh = now.getHours();
    const set = ([weight, family, size, em], shrink = 0) => {
      let px = size * dp;
      if (em) px = Math.max(1, Math.round(px * em * dpr) - shrink) / dpr / em; else px -= shrink * 4;
      ctx.font = `${weight} ${px}px ${family}`;
    };
    panel(ctx, w, h, dp, grain);
    ctx.fillStyle = c.panel; ctx.fill();
    const parts = [String(hours12 ? hh % 12 || 12 : hh).padStart(hours12 ? 1 : 2, "0"), ":", String(now.getMinutes()).padStart(2, "0")];
    ctx.letterSpacing = grain === "smooth" ? `${-2 * dp}px` : "0px";
    let shrink = 0;
    do set(big, shrink++); while (ctx.measureText(parts.join("")).width > 308 * dp && shrink < 12);
    let x = 20 * dp;
    parts.forEach((t, i) => { ctx.fillStyle = i === 1 ? c.pop : c.ink; ctx.fillText(t, x, base * dp); x += ctx.measureText(t).width; });
    ctx.letterSpacing = "0px";
    set(small);
    ctx.fillStyle = c.dim;
    ctx.fillText(day.format(now).replace(/^(\w+) /, "$1, "), 20.5 * dp, (base + 30) * dp);
    if (hours12) { ctx.textAlign = "right"; ctx.fillText(hh < 12 ? "AM" : "PM", 328 * dp, (base + 30) * dp); }
    out.imageSmoothingQuality = "high";
    out.drawImage(large, 0, 0, w, h);
  };
}

const across = Math.max(...Object.values(HOME).map((f) => f.x + f.w));
const homeFace = (key) => async ({ skin }) => {
  const img = await sheet(skin, "home");
  return (ctx, w, h) => face(ctx, img, across, HOME[key], w, h);
};

/** One third of a moon that is drawn a third in each look. */
const moonThird = (grain, i) => async ({ wall }) => {
  const skin = grain === "dots" ? "dots-dark" : `${grain}-${wall}`, img = await sheet(skin, "big-moon");
  return (ctx, w, h) => {
    // The three tiles look through at one picture, so what lies behind the gaps is missing.
    const gap = parseFloat(getComputedStyle($(".moon")).columnGap), all = w * 3 + gap * 2, s = all / 348, k = img.naturalWidth / (4 * CW);
    panel(ctx, w, h, gap / GAP, grain);
    ctx.fillStyle = SKINS[skin].panel; ctx.fill();
    ctx.clip();
    ctx.imageSmoothingQuality = "high";
    // The disc is centred 183 dp down the widget. The line under it stays out of the picture.
    const top = 183 - h / s / 2;
    ctx.drawImage(img, 0, top * k, 348 * k, h / s * k, -i * (w + gap), 0, all, h);
  };
};

// ---- the parts of the page ----

for (const c of $$("canvas[data-wall]")) new Surface(c, wallpaper, { cell: 22, density: 2 });
for (const c of $$("[data-home]")) new Surface(c, homeFace(c.dataset.home));
const clockFace = new Surface($("[data-clock]"), clock);
$$("[data-moon]").forEach((c, i) => new Surface(c, moonThird(c.dataset.moon, i), { cell: 16 }));

(function tick() {
  setTimeout(() => { if (clockFace.near && !turning.has(clockFace)) clockFace.refresh(); else clockFace.stale = true; tick(); }, 60050 - Date.now() % 60000);
})();

// One widget at every size
{
  const plot = $(".plot"), grip = $(".grip"), out = $(".readout output"), canvas = $(".sized"), picker = $(".picker");
  const at = { id: SIZED[0].id, w: 3, h: 2 }, starts = [0, 1, 3, 6];
  $(".holes").append(...Array.from({ length: 16 }, () => make("i")));
  const surface = new Surface(canvas, async ({ skin }) => {
    const { id, w, h } = at, img = await sheet(skin, `size-${id}`);
    return (ctx, W) => {
      const s = W / 348;
      face(ctx, img, 10, { x: starts[w - 1], y: starts[h - 1], w, h }, (w * CW - GAP) * s, (h * CH - GAP) * s);
    };
  });
  const tell = () => {
    plot.style.setProperty("--w", at.w); plot.style.setProperty("--h", at.h);
    out.textContent = `${at.w}×${at.h}`;
    canvas.setAttribute("aria-label", `${SIZED.find((s) => s.id === at.id).name} widget, ${at.w} by ${at.h} cells`);
  };
  const resize = (w, h) => {
    w = Math.min(4, Math.max(1, w)); h = Math.min(4, Math.max(1, h));
    if (w === at.w && h === at.h) return;
    Object.assign(at, { w, h });
    tell();
    const box = grip.getBoundingClientRect();
    surface.refresh({ x: box.left, y: box.top, at: performance.now(), speed: 3, grow: 140 });
  };
  const drag = (e) => {
    const box = plot.getBoundingClientRect(), s = box.width / 348, x = Math.min(Math.max(e.clientX - box.left, 30), box.width + 6), y = Math.min(Math.max(e.clientY - box.top, 30), box.height + 6);
    grip.style.left = `${x}px`; grip.style.top = `${y}px`;
    resize(Math.round((x / s + GAP) / CW), Math.round((y / s + GAP) / CH));
  };
  grip.addEventListener("pointerdown", (e) => { grip.setPointerCapture(e.pointerId); grip.classList.add("held"); });
  grip.addEventListener("pointermove", (e) => { if (grip.classList.contains("held")) drag(e); });
  const drop = () => { grip.classList.remove("held"); grip.style.left = grip.style.top = ""; };
  grip.addEventListener("pointerup", drop);
  grip.addEventListener("pointercancel", drop);
  grip.addEventListener("keydown", (e) => {
    const by = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] }[e.key];
    if (by) { e.preventDefault(); resize(at.w + by[0], at.h + by[1]); }
  });
  for (const { id, name } of SIZED) {
    const b = make("button", { type: "button", className: "button cut", textContent: name });
    b.setAttribute("aria-pressed", id === at.id);
    b.addEventListener("click", (e) => {
      at.id = id;
      for (const o of picker.children) o.setAttribute("aria-pressed", o === b);
      tell();
      const box = canvas.getBoundingClientRect();
      surface.refresh({ x: box.left, y: box.top, at: performance.now() });
    });
    picker.append(b);
  }
  tell();
}

// Wallpapers, in the dock and as large pictures
const slabs = $(".slabs");
for (const { id, title, author } of WALLS) {
  const input = make("input", { type: "radio", name: "wall", value: id, checked: id === look.wall });
  input.setAttribute("aria-label", title);
  const thumb = make("span");
  thumb.style.backgroundImage = `url(faces/${id}.webp)`;
  $(".dock .walls").append(make("label", { title }, input, thumb));

  const canvas = make("canvas"), marks = make("span", { className: "marks" });
  const slab = make("button", { type: "button", className: "slab cut" }, canvas, marks);
  slab.dataset.wall = id;
  slab.setAttribute("aria-label", `${title}, by ${author}`);
  slab.style.backgroundImage = `url(faces/${id}.webp)`;
  slab.style.backgroundPosition = `${wallOf(id).fx * 100}% 50%`;
  slab.addEventListener("click", (e) => wear({ wall: id }, e));
  slabs.append(slab);
  new Surface(canvas, async ({ grain }) => {
    const skin = skinOf(grain, id), img = await sheet(skin, "home");
    return (ctx, w, h) => face(ctx, img, across, HOME.month, w, h);
  });
}

// Every widget, with its designs. Shelves are laid out so that they fill 12 columns: [group, columns, widgets].
const SHELVES = [
  ["Clocks", 8, ["clock_digital", "clock_analog", "clock_words", "clock_flip", "clock_world"]],
  ["Media", 4, ["music", "photo"]],
  ["Dates", 12, [[6, ["month", "agenda"]], [6, ["date", "year_dots", "progress", "countdown"]]]],
  ["Weather", 8, ["weather", "forecast", "sun", "moon", "air"]],
  ["Mixes", 4, ["bento", "glance"]],
  ["Phone", 8, [[4, ["phone", "battery"]], [4, ["dock", "search", "toggles"]]]],
  ["Body", 4, ["water", "steps", "screen_time"]],
  ["Personal", 12, ["habit", "words", "dice", "focus", "note", "tasks", "life", "counter"]],
];

function widgetTile(w) {
  const many = w.styles.length > 1, canvas = make("canvas"), dots = make("span", { className: "dots" }, ...(many ? w.styles.map(() => make("i")) : []));
  const tile = make(many ? "button" : "div", { className: "face" }, canvas, make("span", { className: "name" }, make("span", { textContent: w.name }), dots));
  tile.style.setProperty("--w", w.w); tile.style.setProperty("--h", w.h);
  let i = 0;
  const surface = new Surface(canvas, async ({ skin }) => {
    const x = i * w.w, img = await sheet(skin, w.id);
    return (ctx, W, H) => face(ctx, img, w.styles.length * w.w, { x, y: 0, w: w.w, h: w.h }, W, H);
  });
  const tell = () => {
    [...dots.children].forEach((d, n) => d.classList.toggle("on", n === i));
    const what = `${w.name}. ${w.blurb}`;
    if (many) tile.setAttribute("aria-label", `${what} Design ${i + 1} of ${w.styles.length}: ${w.styles[i]}.`);
    else { canvas.setAttribute("role", "img"); canvas.setAttribute("aria-label", what); }
    tile.title = w.blurb;
  };
  if (many) {
    tile.type = "button";
    tile.addEventListener("click", (e) => { i = (i + 1) % w.styles.length; tell(); surface.refresh({ ...origin(e), at: performance.now(), speed: .9 }); });
  }
  tell();
  return tile;
}
{
  const left = new Map(WIDGETS.map((w) => [w.id, w]));
  const take = (id) => { const w = left.get(id); left.delete(id); return w ? [widgetTile(w)] : []; };
  const shelf = (cols, items) => {
    const e = make("div", { className: "shelf" }, ...items.flatMap((i) => Array.isArray(i) ? [shelf(...i)] : take(i)));
    e.style.setProperty("--span", cols);
    return e;
  };
  for (const [name, cols, items] of SHELVES) {
    const s = shelf(cols, items);
    // A widget added to the app since shows up at the end of its group.
    const placed = new Set(SHELVES.flatMap((x) => x[2].flat(3)));
    for (const w of [...left.values()]) if (w.group === name && !placed.has(w.id)) s.append(...take(w.id));
    $(".groups").append(make("section", { className: "group" }, make("h3", { textContent: name }), s));
  }
}

// ---- changing the look ----

/** Where in the window a click was, or the middle of what a key pressed. */
function origin(e) {
  if (e.clientX || e.clientY) return { x: e.clientX, y: e.clientY };
  const b = e.target.getBoundingClientRect();
  return { x: b.left + b.width / 2, y: b.top + b.height / 2 };
}

function dress() {
  const skin = SKINS[skinOf(look.grain, look.wall)];
  root.dataset.grain = look.grain; root.dataset.wall = look.wall;
  for (const [name, value] of Object.entries(skin)) root.style.setProperty(`--${name}`, value);
  root.style.colorScheme = wallOf(look.wall).dark ? "dark" : "light";
  $("meta[name=theme-color]").content = skin.page;
  for (const s of slabs.children) {
    const c = SKINS[skinOf(look.grain, s.dataset.wall)];
    s.setAttribute("aria-pressed", s.dataset.wall === look.wall);
    s.style.setProperty("--slab-panel", c.panel);
    $(".marks", s).replaceChildren(...["ink", "accent", "track", "pop"].map((n) => { const i = make("i"); i.style.background = c[n]; return i; }));
  }
}

let changes = 0;
async function wear(change, from) {
  const where = origin(from), mine = ++changes;
  Object.assign(look, change);
  for (const i of $$(".dock input")) i.checked = look[i.name] === i.value;
  // Everything in view turns together, so wait until all of it has loaded.
  const seen = [];
  for (const s of surfaces) { s.turn++; if (s.near) { s.stale = false; seen.push(s); } else s.stale = true; }
  const next = await Promise.all(seen.map((s) => s.picture()));
  if (mine !== changes) return;
  dress();
  const wave = { ...where, at: performance.now() };
  seen.forEach((s, i) => { if (next[i]) s.become(next[i], wave); });
}
let pressed = null;
$(".dock").addEventListener("pointerup", (e) => { pressed = { x: e.clientX, y: e.clientY, at: e.timeStamp }; });
$(".dock").addEventListener("change", (e) => {
  const at = pressed && e.timeStamp - pressed.at < 400 ? { clientX: pressed.x, clientY: pressed.y } : { target: e.target };
  wear({ [e.target.name]: e.target.value }, at);
});
$(".dock").addEventListener("submit", (e) => e.preventDefault());

// ---- first look ----

dress();
{
  // The wallpaper first, then the widgets assemble on it from the top left.
  const first = surfaces.filter((s) => s.canvas.getBoundingClientRect().top < innerHeight + 600);
  first.forEach((s) => { s.near = true; s.stale = false; });
  const pictures = await Promise.all(first.map((s) => s.picture()));
  started = true;
  const wave = { x: 0, y: 0, at: performance.now() + 60 };
  first.forEach((s, i) => { if (pictures[i]) s.become(pictures[i], wave); });
  for (const s of surfaces) if (s.near && s.stale) s.refresh();
}
