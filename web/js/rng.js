/**
 * 确定性伪随机：同一 seed 必复现同一套卷。
 * 使用 Mulberry32，避免 Math.random，便于家长「再印同一套」。
 */

export function hashString(str) {
  let h = 2166136261;
  const s = String(str);
  for (let i = 0; i < s.length; i += 1) {
    h ^= s.charCodeAt(i);
    h = Math.imul(h, 16777619);
  }
  return h >>> 0;
}

export function mulberry32(seed) {
  let a = seed >>> 0;
  return function next() {
    a |= 0;
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

export function createRng(seedInput) {
  const seed =
    typeof seedInput === "number"
      ? seedInput >>> 0
      : hashString(seedInput || "pep");
  const next = mulberry32(seed);
  return {
    seed,
    next,
    float() {
      return next();
    },
    int(min, max) {
      const lo = Math.ceil(min);
      const hi = Math.floor(max);
      if (hi < lo) return lo;
      return lo + Math.floor(next() * (hi - lo + 1));
    },
    pick(arr) {
      if (!arr || arr.length === 0) {
        throw new Error("rng.pick: empty array");
      }
      return arr[Math.floor(next() * arr.length)];
    },
    pickN(arr, n) {
      return this.shuffle(arr).slice(0, Math.min(n, arr.length));
    },
    shuffle(arr) {
      const a = arr.slice();
      for (let i = a.length - 1; i > 0; i -= 1) {
        const j = Math.floor(next() * (i + 1));
        const tmp = a[i];
        a[i] = a[j];
        a[j] = tmp;
      }
      return a;
    },
    chance(p) {
      return next() < p;
    },
  };
}

/** 生成可读卷号，如 A3F9C21B */
export function makePaperId(rng) {
  const alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  let id = "";
  for (let i = 0; i < 8; i += 1) {
    id += alphabet[rng.int(0, alphabet.length - 1)];
  }
  return id;
}

export function seedFromConfig(config) {
  const raw = [
    config.subject,
    config.grade,
    config.term,
    config.difficulty,
    config.structure,
    config.entropy || Date.now(),
  ].join("|");
  return hashString(raw);
}
