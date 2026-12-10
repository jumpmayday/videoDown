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

const DEFAULT_ITEM_SCORE = {
  oral: 1,
  fill: 1,
  choice: 2,
  calc: 3,
  shape: 4,
  word: 5,
  pinyin: 1,
  group: 1,
  judge: 1,
  sentence: 2,
  reading: 3,
  writing: 20,
};

function sumItems(items) {
  return items.reduce((s, it) => s + (Number(it.score) || 0), 0);
}

function distributeInteger(items, total) {
  const n = items.length;
  if (n === 0) return;
  if (total < n) {
    for (let i = 0; i < n; i += 1) items[i].score = i < total ? 1 : 0;
    return;
  }
  const base = Math.floor(total / n);
  let rem = total - base * n;
  for (let i = 0; i < n; i += 1) {
    items[i].score = base;
  }
  // 余数从后往前加，应用题/作文多拿分，贴近真实卷
  for (let i = n - 1; i >= 0 && rem > 0; i -= 1) {
    items[i].score += 1;
    rem -= 1;
  }
}

/**
 * 保证：每小题整数分、大题分 = 小题之和、卷面总分 = fullScore。
 */
export function allocateScores(sections, fullScore) {
  const list = sections.filter((s) => s.items && s.items.length);
  if (!list.length) return sections;

  for (const sec of list) {
    for (const item of sec.items) {
      item.score = DEFAULT_ITEM_SCORE[item.kind] ?? 2;
    }
  }

  const last = list[list.length - 1];
  let head = 0;
  for (let i = 0; i < list.length - 1; i += 1) {
    head += sumItems(list[i].items);
  }

  if (head >= fullScore) {
    const all = list.flatMap((s) => s.items);
    distributeInteger(all, fullScore);
  } else {
    distributeInteger(last.items, fullScore - head);
  }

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

  return list;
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
  const seedNum =
    config.seed != null && config.seed !== ""
      ? typeof config.seed === "number"
        ? config.seed
        : Number(config.seed) || seedFromConfig(config)
      : seedFromConfig(config);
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
