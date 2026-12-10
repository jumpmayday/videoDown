/**
 * 组卷：科目 × 年级 × 学期 × 难度，并把各大题、各小题分数配成指定满分。
 */

import { createRng, makePaperId, seedFromConfig } from "./rng.js";
import { generateMathPaper, MATH_UNITS } from "./math-gen.js";
import { generateChinesePaper } from "./chinese-gen.js";

export const SUBJECTS = {
  math: "数学",
  chinese: "语文",
};

export const TERMS = {
  上: "上册",
  下: "下册",
  全年: "全年",
};

export const DIFFS = {
  easy: "简单",
  medium: "中等",
  hard: "困难",
};

export const STRUCTURES = {
  standard: "标准卷",
  compact: "精简卷",
  oral: "专项卷（口算/字词）",
  word: "专项卷（应用/阅读）",
};

const CN_NUM = "一二三四五六七八九十";

/**
 * 各题型默认分 / 下限 / 上限（按 100 分卷）。
 * 看图写话 10–15，阅读每小题 2–4 且大题合计 10–20，字词基础 1–3。
 * 绝不能把余数整块砸到最后一题（原先一年级看图写话会变成 58 分）。
 */
const KIND_SCORE = {
  oral: { def: 1, min: 1, max: 2 },
  fill: { def: 1, min: 1, max: 3 },
  choice: { def: 2, min: 1, max: 3 },
  calc: { def: 3, min: 2, max: 5 },
  shape: { def: 4, min: 3, max: 6 },
  word: { def: 5, min: 3, max: 8 },
  pinyin: { def: 1, min: 1, max: 2 },
  group: { def: 1, min: 1, max: 2 },
  judge: { def: 1, min: 1, max: 2 },
  sentence: { def: 2, min: 1, max: 3 },
  reading: { def: 3, min: 2, max: 4 },
  writing: { def: 12, min: 10, max: 15 },
};

/** 加分时优先摊到填空/选择/判断，写话最后才动 */
const INC_PRIORITY = {
  fill: 0,
  choice: 1,
  judge: 2,
  pinyin: 3,
  group: 3,
  oral: 3,
  sentence: 4,
  reading: 5,
  calc: 6,
  shape: 7,
  word: 8,
  writing: 100,
};

function sumItems(items) {
  return items.reduce((s, it) => s + (Number(it.score) || 0), 0);
}

function roundKeepMin(n) {
  return Math.max(1, Math.round(n));
}

function boundsOf(item, fullScore, nItems) {
  const row = KIND_SCORE[item.kind] || { def: 2, min: 1, max: 3 };
  const scale = (Number(fullScore) || 100) / 100;
  const crowded = nItems > fullScore;
  if (item.kind === "writing") {
    const min = crowded ? 1 : roundKeepMin(row.min * scale);
    return {
      def: crowded ? Math.min(8, fullScore) : roundKeepMin(row.def * scale),
      min,
      max: crowded ? Math.max(min, Math.round(row.max * scale * 0.5)) : roundKeepMin(row.max * scale),
    };
  }
  // 小题比满分多（例如 50 分小测）：允许 0 分，否则总分对不齐
  if (crowded) {
    return { def: 1, min: 0, max: 2 };
  }
  if (scale >= 0.9) return row;
  return {
    def: roundKeepMin(row.def * scale),
    min: 1,
    max: Math.max(2, roundKeepMin(row.max * scale)),
  };
}

function readingSectionRange(fullScore) {
  const scale = (Number(fullScore) || 100) / 100;
  return {
    min: Math.max(4, Math.round(10 * scale)),
    max: Math.max(6, Math.round(20 * scale)),
  };
}

function clampReadingSections(list, fullScore, nItems) {
  if (nItems > fullScore) return;
  const range = readingSectionRange(fullScore);
  const rb = KIND_SCORE.reading;
  for (const sec of list) {
    const readings = sec.items.filter((it) => it.kind === "reading");
    if (!readings.length) continue;
    let sum = readings.reduce((s, it) => s + it.score, 0);
    let guard = 0;
    while (sum > range.max && guard < 500) {
      guard += 1;
      const it = readings.find((x) => x.score > rb.min);
      if (!it) break;
      it.score -= 1;
      sum -= 1;
    }
    while (sum < range.min && guard < 1000) {
      guard += 1;
      const it = readings.find((x) => x.score < rb.max);
      if (!it) break;
      it.score += 1;
      sum += 1;
    }
  }
}

function growOne(items, fullScore) {
  const n = items.length;
  const under = items.filter((it) => it.score < boundsOf(it, fullScore, n).max);
  const nonWriting = under.filter((it) => it.kind !== "writing");
  const cands = nonWriting.length ? nonWriting : under;
  if (!cands.length) return false;
  cands.sort(
    (a, b) =>
      (INC_PRIORITY[a.kind] ?? 10) - (INC_PRIORITY[b.kind] ?? 10) || a.score - b.score,
  );
  cands[0].score += 1;
  return true;
}

function shrinkOne(items, fullScore) {
  const n = items.length;
  const cands = items.filter((it) => it.score > boundsOf(it, fullScore, n).min);
  if (!cands.length) return false;
  // 非写话题优先减，避免末题（看图写话）被抬到几十上百分
  cands.sort((a, b) => {
    const wa = a.kind === "writing" ? 0 : 1;
    const wb = b.kind === "writing" ? 0 : 1;
    if (wb !== wa) return wb - wa;
    return b.score - a.score;
  });
  cands[0].score -= 1;
  return true;
}

function rebalanceWriting(items, fullScore) {
  const n = items.length;
  const writings = items.filter((it) => it.kind === "writing");
  const others = items.filter((it) => it.kind !== "writing");
  for (const w of writings) {
    const b = boundsOf(w, fullScore, n);
    while (w.score > b.max && others.length) {
      const dest = others.reduce((m, it) => (it.score < m.score ? it : m));
      w.score -= 1;
      dest.score += 1;
    }
    while (w.score < b.min && others.length) {
      const src = others.filter((it) => it.score > 1);
      if (!src.length) break;
      src.sort((a, b) => b.score - a.score);
      src[0].score -= 1;
      w.score += 1;
    }
  }
}

function finishSectionMeta(list) {
  for (let i = 0; i < list.length; i += 1) {
    const sec = list[i];
    sec.score = sumItems(sec.items);
    sec.indexNum = CN_NUM[i];
    const baseTitle = String(sec.title || "").replace(/^[一二三四五六七八九十]+、/, "");
    const clean = baseTitle.replace(/（共\d+分）/g, "").trim();
    sec.title = `${CN_NUM[i]}、${clean}（共${sec.score}分）`;
    sec.items.forEach((it, idx) => {
      it.no = idx + 1;
    });
  }
}

/**
 * 保证：每小题整数分、大题分 = 小题之和、卷面总分 = fullScore。
 * 余数在基础题里摊平，不整块给最后一大题。
 */
export function allocateScores(sections, fullScore) {
  const list = sections.filter((s) => s.items && s.items.length);
  if (!list.length) return sections;

  const items = list.flatMap((s) => s.items);
  const nItems = items.length;
  for (const it of items) {
    it.score = boundsOf(it, fullScore, nItems).def;
  }

  clampReadingSections(list, fullScore, nItems);
  rebalanceWriting(items, fullScore);

  let total = sumItems(items);
  let guard = 0;
  while (total !== fullScore && guard < 20000) {
    guard += 1;
    if (total < fullScore) {
      if (!growOne(items, fullScore)) break;
      total += 1;
    } else if (!shrinkOne(items, fullScore)) {
      break;
    } else {
      total -= 1;
    }
  }

  // 题量极少、上下限用尽时：只在非写话题上均摊，绝不再把余数砸给末题
  total = sumItems(items);
  const pool = items.filter((it) => it.kind !== "writing");
  const spread = pool.length ? pool : items;
  let i = 0;
  while (total < fullScore) {
    spread[i % spread.length].score += 1;
    total += 1;
    i += 1;
  }
  i = 0;
  while (total > fullScore) {
    const cands = spread.filter((it) => it.score > 0);
    if (!cands.length) break;
    cands[i % cands.length].score -= 1;
    total -= 1;
    i += 1;
  }

  rebalanceWriting(items, fullScore);
  clampReadingSections(list, fullScore, nItems);

  total = sumItems(items);
  i = 0;
  while (total < fullScore) {
    spread[i % spread.length].score += 1;
    total += 1;
    i += 1;
  }
  while (total > fullScore) {
    const cands = spread.filter((it) => it.score > 0);
    if (!cands.length) break;
    cands.sort((a, b) => b.score - a.score);
    cands[0].score -= 1;
    total -= 1;
  }

  finishSectionMeta(list);
  return list;
}

function resolveSeed(config) {
  // 点「生成新卷」会带 entropy，必须换种子；只填种子则复现同一套
  if (config.entropy != null && String(config.entropy).length) {
    return seedFromConfig(config);
  }
  if (config.seed != null && config.seed !== "") {
    if (typeof config.seed === "number" && Number.isFinite(config.seed)) {
      return config.seed >>> 0;
    }
    const n = Number(config.seed);
    if (Number.isFinite(n) && String(n) === String(config.seed).trim()) {
      return n >>> 0;
    }
    return seedFromConfig({ ...config, entropy: String(config.seed) });
  }
  return seedFromConfig(config);
}

const GRADE_CN = ["", "一", "二", "三", "四", "五", "六"];

function paperTitle(subject, grade, term) {
  const sub = SUBJECTS[subject];
  const g = GRADE_CN[Number(grade)] || `${grade}`;
  const termName = TERMS[term];
  if (term === "全年") {
    return `人教版${g}年级${sub}综合测试卷`;
  }
  return `人教版${g}年级${termName}${sub}测试卷`;
}

export function generatePaper(config) {
  const fullScore = Number(config.fullScore) || 100;
  const seedNum = resolveSeed(config);
  const rng = createRng(seedNum);
  const paperId = makePaperId(rng);
  const ctx = {
    rng,
    grade: Number(config.grade),
    term: config.term,
    difficulty: config.difficulty,
    structure: config.structure || "standard",
    fullScore,
  };

  const raw =
    config.subject === "chinese" ? generateChinesePaper(ctx) : generateMathPaper(ctx);

  const sections = allocateScores(raw.sections, fullScore);
  const total = sections.reduce((s, sec) => s + sec.score, 0);

  return {
    meta: {
      edition: "人教版（PEP）",
      subject: config.subject,
      subjectName: SUBJECTS[config.subject],
      grade: Number(config.grade),
      gradeName: `${GRADE_CN[Number(config.grade)] || config.grade}年级`,
      term: config.term,
      termName: TERMS[config.term],
      difficulty: config.difficulty,
      difficultyName: DIFFS[config.difficulty],
      structure: config.structure || "standard",
      structureName: STRUCTURES[config.structure || "standard"],
      fullScore,
      total,
      title: (config.customTitle && config.customTitle.trim()) || paperTitle(config.subject, config.grade, config.term),
      paperId,
      seed: seedNum,
      date: config.dateLabel || "",
      units: raw.units || [],
    },
    sections,
  };
}

export function flattenAnswers(paper) {
  const rows = [];
  for (const sec of paper.sections) {
    for (const it of sec.items) {
      rows.push({
        section: sec.title,
        no: it.no,
        score: it.score,
        answer: it.answer,
      });
    }
  }
  return rows;
}

export { MATH_UNITS };
