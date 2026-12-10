/**
 * 人教统编小学语文试卷生成。
 * 一年级做厚（拼音、识字、写话），三至六年级保留该年级题型骨架。
 */

import {
  ANTONYMS,
  CHAR_BANK,
  WORDS,
  IDIOMS,
  MEASURES,
  PASSAGES,
  POEMS,
  SYNONYMS,
  WRITING_PROMPTS,
  JUDGE_BANK,
  SENTENCE_BANK,
  charsFor,
  unitsForChinese,
} from "./chinese-data.js";

function includeSecond(term, difficulty) {
  if (term === "下") return true;
  if (term === "上") return false;
  return difficulty !== "easy";
}

function matchTerm(itemTerm, term, difficulty) {
  if (term === "全年") return includeSecond("全年", difficulty) ? true : itemTerm === "上";
  return itemTerm === term;
}

function pickChars(rng, grade, term, n) {
  let pool = charsFor(grade, term);
  if (pool.length < n) pool = CHAR_BANK;
  return rng.pickN(pool, n);
}

function pinyinItems(rng, grade, term, n) {
  if (grade >= 3) {
    const pool = WORDS.filter((w) => w[2] <= grade && (term === "全年" || w[3] === term || w[2] < grade));
    const use = pool.length ? pool : WORDS;
    return rng.pickN(use, Math.min(n, use.length)).map((row) => ({
      kind: "pinyin",
      prompt: "看拼音写词语",
      pinyin: row[1],
      squares: [...row[0]].length,
      answer: row[0],
    }));
  }
  const chars = pickChars(rng, grade, term, n);
  return chars.map((row) => ({
    kind: "pinyin",
    prompt: "看拼音写汉字",
    pinyin: row[1],
    squares: Math.max(1, [...row[0]].length),
    answer: row[0],
  }));
}

function groupItems(rng, grade, term, n) {
  let pool = charsFor(grade, term).filter((r) => r[4] && r[5] && [...r[0]].length === 1);
  if (grade >= 4) {
    const high = pool.filter((r) => r[2] >= Math.max(2, grade - 2));
    if (high.length >= n) pool = high;
  }
  if (pool.length < n) pool = CHAR_BANK.filter((r) => r[4] && r[5] && [...r[0]].length === 1);
  return rng.pickN(pool, Math.min(n, pool.length)).map((row) => ({
    kind: "group",
    prompt: row[0],
    answer: `${row[4] || ""}、${row[5] || ""}`,
    blanks: 2,
  }));
}

function fillItems(rng, grade, term, n) {
  const items = [];
  const seen = new Set();
  let guard = 0;
  while (items.length < n && guard < n * 20) {
    guard += 1;
    const before = items.length;
    const roll = rng.float();
    if (grade <= 2 && roll < 0.4) {
      const [noun, mw] = rng.pick(MEASURES);
      items.push({
        kind: "fill",
        prompt: `一（        ）${noun}`,
        answer: mw,
      });
    } else if (roll < 0.7) {
      const [a, b] = rng.pick(ANTONYMS);
      items.push({
        kind: "fill",
        prompt: `写出反义词：${a} ——（        ）`,
        answer: b,
      });
    } else if (grade >= 3 && roll < 0.85) {
      const [a, b] = rng.pick(SYNONYMS);
      items.push({
        kind: "fill",
        prompt: `写出近义词：${a} ——（        ）`,
        answer: b,
      });
    } else {
      const poems = POEMS.filter((p) => p.grade <= grade && (term === "全年" || p.term === term || p.grade < grade));
      const poem = poems.length ? rng.pick(poems) : rng.pick(POEMS);
      const slots = poem.blank
        .map((line, i) => ({ line, a: poem.answers[Math.min(i, poem.answers.length - 1)] }))
        .filter((x) => x.line.includes("（"));
      if (!slots.length) continue;
      const slot = rng.pick(slots);
      items.push({
        kind: "fill",
        prompt: `《${poem.title}》 ${slot.line}`,
        answer: slot.a,
      });
    }
    const last = items[items.length - 1];
    if (last && seen.has(last.prompt)) {
      items.pop();
    } else if (last) {
      seen.add(last.prompt);
    } else if (items.length === before) {
      continue;
    }
  }
  return items.slice(0, n);
}

function choiceItems(rng, grade, term, n) {
  const items = [];
  const chars = pickChars(rng, grade, term, 20);
  while (items.length < n) {
    if (grade <= 2) {
      const row = rng.pick(chars);
      const others = rng.pickN(
        CHAR_BANK.filter((c) => c[1] !== row[1]).map((c) => c[1]),
        3,
      );
      const options = rng.shuffle([row[1], ...others]);
      items.push({
        kind: "choice",
        prompt: `“${row[0]}”的正确读音是（        ）`,
        options,
        answer: row[1],
      });
    } else if (grade <= 4) {
      const [idiom, mean] = rng.pick(IDIOMS);
      const wrong = rng.pickN(
        IDIOMS.filter((x) => x[0] !== idiom).map((x) => x[1]),
        3,
      );
      const options = rng.shuffle([mean, ...wrong]);
      items.push({
        kind: "choice",
        prompt: `成语“${idiom}”的意思是（        ）`,
        options,
        answer: mean,
      });
    } else {
      items.push({
        kind: "choice",
        prompt: rng.pick([
          "下面句子中没有使用比喻的一项是（        ）",
          "下列说法正确的一项是（        ）",
        ]),
        options: rng.shuffle([
          "月亮像银盘。",
          "他走得很慢。",
          "教室里静得像没有人。",
          "小河唱着歌往前跑。",
        ]),
        answer: "他走得很慢。",
      });
    }
  }
  const seen = new Set();
  const unique = [];
  for (const it of items) {
    if (seen.has(it.prompt)) continue;
    seen.add(it.prompt);
    unique.push(it);
  }
  while (unique.length < n) {
    const [a, b] = rng.pick(ANTONYMS);
    unique.push({
      kind: "choice",
      prompt: `“${a}”的反义词是（        ）`,
      options: rng.shuffle([b, rng.pick(ANTONYMS)[0], rng.pick(ANTONYMS)[1], "不" + a]),
      answer: b,
    });
  }
  return unique.slice(0, n);
}

function readingSection(rng, grade, term, difficulty, qCount) {
  const second = includeSecond(term, difficulty);
  let pool = PASSAGES.filter((p) => {
    if (p.grade !== grade) return false;
    if (term === "全年") return second || p.term === "上";
    return p.term === term;
  });
  if (!pool.length) {
    pool = PASSAGES.filter((p) => p.grade <= grade);
  }
  const passage = rng.pick(pool);
  const extras = [
    { type: "qa", q: "给短文另起一个题目。", a: "符合文意即可。" },
    { type: "qa", q: "把你最喜欢的一句话抄下来，并说说为什么喜欢。", a: "略" },
    { type: "qa", q: "假如你是文中的一个人，你会怎么想、怎么做？", a: "围绕短文谈感受即可。" },
    { type: "qa", q: "用自己的话把这件事说给家人听，写两三句。", a: "抓住主要人物和事情。" },
  ];
  const qs = passage.questions.slice();
  let ei = 0;
  while (qs.length < qCount && ei < extras.length) {
    qs.push(extras[ei]);
    ei += 1;
  }
  const qsUse = qs.slice(0, qCount);
  return qsUse.map((q, i) => ({
    kind: "reading",
    prompt: q.q,
    options: q.options || null,
    answer: q.a,
    qType: q.type,
    passage: i === 0 ? { title: passage.title, text: passage.text } : null,
    lines: q.type === "qa" ? (grade >= 5 ? 4 : 3) : 1,
  }));
}

function judgeItems(rng, grade, term, n) {
  let pool = JUDGE_BANK.filter((j) => j.grade <= grade && (term === "全年" || j.term === term || j.grade < grade));
  if (pool.length < n) pool = JUDGE_BANK;
  return rng.pickN(pool, Math.min(n, pool.length)).map((j) => ({
    kind: "judge",
    prompt: j.q,
    answer: j.a,
  }));
}

function sentenceItems(rng, grade, term, n) {
  let pool = SENTENCE_BANK.filter((s) => s.grade <= grade);
  if (pool.length < n) pool = SENTENCE_BANK;
  return rng.pickN(pool, Math.min(n, pool.length)).map((s) => ({
    kind: "sentence",
    prompt: s.words.join("  /  "),
    answer: s.a,
    lines: 2,
  }));
}

function writingItem(rng, grade, term) {
  const bank = WRITING_PROMPTS[grade] || WRITING_PROMPTS[1];
  const list = term === "全年" ? [...(bank.上 || []), ...(bank.下 || [])] : bank[term] || bank.上;
  const prompt = rng.pick(list);
  return {
    kind: "writing",
    prompt: prompt.title,
    hint: prompt.hint,
    figure: prompt.figure || null,
    minLines: prompt.minLines || 8,
    grid: prompt.grid || (grade <= 2 ? 0 : 200),
    answer: "略（按题目要求，语句通顺、书写工整即可）",
  };
}

function cnTitle(index, name) {
  return `${"一二三四五六七八九十"[index]}、${name}`;
}

export function generateChinesePaper(ctx) {
  const { rng, grade, term, difficulty, structure } = ctx;
  const compact = structure === "compact";
  const basic = structure === "oral" || structure === "basic";
  const readingFocus = structure === "word" || structure === "reading";

  let pinyinN = compact ? 8 : 12;
  let groupN = compact ? 4 : 8;
  let fillN = compact ? 5 : 10;
  let choiceN = compact ? 4 : 8;
  let judgeN = compact ? 4 : 8;
  let sentenceN = compact ? 2 : 4;
  let readN = compact ? 4 : 6;
  let hasWriting = true;

  if (basic) {
    pinyinN = 16;
    groupN = 10;
    fillN = 10;
    choiceN = 8;
    judgeN = 8;
    sentenceN = 4;
    readN = 0;
    hasWriting = false;
  } else if (readingFocus) {
    pinyinN = 0;
    groupN = 0;
    fillN = 6;
    choiceN = 4;
    judgeN = 0;
    sentenceN = 0;
    readN = 8;
    hasWriting = true;
  }

  const sections = [];
  if (pinyinN) {
    sections.push({
      title: cnTitle(sections.length, grade <= 2 ? "看拼音写汉字" : "看拼音写词语"),
      items: pinyinItems(rng, grade, term, pinyinN),
      layout: "pinyin",
    });
  }
  if (groupN) {
    sections.push({
      title: cnTitle(sections.length, "组词"),
      items: groupItems(rng, grade, term, groupN),
      layout: "group",
    });
  }
  if (fillN) {
    sections.push({
      title: cnTitle(sections.length, "填空"),
      items: fillItems(rng, grade, term, fillN),
      layout: "list",
    });
  }
  if (choiceN) {
    sections.push({
      title: cnTitle(sections.length, "选择（把正确答案填在括号里）"),
      items: choiceItems(rng, grade, term, choiceN),
      layout: "choice",
    });
  }
  if (judgeN) {
    sections.push({
      title: cnTitle(sections.length, "判断（对的打√，错的打×）"),
      items: judgeItems(rng, grade, term, judgeN),
      layout: "judge",
    });
  }
  if (sentenceN) {
    sections.push({
      title: cnTitle(sections.length, "连词成句"),
      items: sentenceItems(rng, grade, term, sentenceN),
      layout: "sentence",
    });
  }
  if (readN) {
    sections.push({
      title: cnTitle(sections.length, "阅读理解"),
      items: readingSection(rng, grade, term, difficulty, readN),
      layout: "reading",
    });
  }
  if (hasWriting) {
    const w = writingItem(rng, grade, term);
    sections.push({
      title: cnTitle(sections.length, grade <= 2 ? "看图写话" : "习作"),
      items: [w],
      layout: "writing",
    });
  }

  return {
    subject: "chinese",
    units: unitsForChinese(grade, term),
    sections,
  };
}
