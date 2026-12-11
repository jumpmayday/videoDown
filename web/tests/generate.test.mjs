import { generatePaper, allocateScores } from "../js/paper.js";
import { scrambleTokens } from "../js/chinese-gen.js";
import { createRng } from "../js/rng.js";
import { renderPaper } from "../js/render.js";

function assert(cond, msg) {
  if (!cond) throw new Error(msg);
}

function stripPunc(s) {
  return String(s).replace(/[。，、；：！？,.!?\s]/g, "");
}

function checkPaper(paper, fullScore, label) {
  assert(paper.sections.length > 0, `${label}: 没有大题`);
  let itemSum = 0;
  let secSum = 0;
  for (const sec of paper.sections) {
    assert(sec.title.includes("（共") && sec.title.includes("分）"), `${label}: 大题缺分值 ${sec.title}`);
    const s = sec.items.reduce((n, it) => n + it.score, 0);
    assert(s === sec.score, `${label}: ${sec.title} 小题和 ${s} ≠ 大题 ${sec.score}`);
    for (const it of sec.items) {
      assert(it.no >= 1, `${label}: 缺题号`);
      assert(Number.isInteger(it.score) && it.score >= 0, `${label}: 小题分数非法`);
      assert(it.answer != null && String(it.answer).length > 0, `${label}: 缺答案 ${sec.title}#${it.no}`);
      if (it.kind === "sentence") {
        const shown = String(it.prompt).replace(/\s*\/\s*/g, "");
        assert(
          stripPunc(shown) !== stripPunc(it.answer),
          `${label}: 连词成句题干是原句「${it.prompt}」`,
        );
      }
      if (it.kind === "pinyin") {
        assert(it.pinyin && it.pinyin !== it.answer, `${label}: 拼音题把汉字写在题干上`);
      }
    }
    itemSum += s;
    secSum += sec.score;
  }
  assert(itemSum === fullScore, `${label}: 小题合计 ${itemSum} ≠ ${fullScore}`);
  assert(secSum === fullScore, `${label}: 大题合计 ${secSum} ≠ ${fullScore}`);
  assert(paper.meta.total === fullScore, `${label}: meta.total ${paper.meta.total}`);
  assert(paper.meta.edition.includes("人教版"), `${label}: 未标明人教版`);
}

const subjects = ["math", "chinese"];
const grades = [1, 2, 3, 4, 5, 6];
const terms = ["上", "下", "全年"];
const diffs = ["easy", "medium", "hard"];
const structures = ["standard", "compact", "oral", "word"];

let n = 0;
for (const subject of subjects) {
  for (const grade of grades) {
    for (const term of terms) {
      for (const difficulty of diffs) {
        const paper = generatePaper({
          subject,
          grade,
          term,
          difficulty,
          structure: "standard",
          fullScore: 100,
          seed: 1000 + n,
        });
        checkPaper(paper, 100, `${subject}-${grade}-${term}-${difficulty}`);
        n += 1;
      }
    }
  }
}

for (const structure of structures) {
  for (const fullScore of [50, 100, 120]) {
    const paper = generatePaper({
      subject: "math",
      grade: 1,
      term: "上",
      difficulty: "medium",
      structure,
      fullScore,
      seed: 42,
    });
    checkPaper(paper, fullScore, `math-struct-${structure}-${fullScore}`);
    const cn = generatePaper({
      subject: "chinese",
      grade: 1,
      term: "上",
      difficulty: "hard",
      structure,
      fullScore,
      seed: 42,
    });
    checkPaper(cn, fullScore, `cn-struct-${structure}-${fullScore}`);
  }
}

const a = generatePaper({ subject: "math", grade: 1, term: "上", difficulty: "hard", structure: "standard", fullScore: 100, seed: 777 });
const b = generatePaper({ subject: "math", grade: 1, term: "上", difficulty: "hard", structure: "standard", fullScore: 100, seed: 777 });
assert(JSON.stringify(a.sections) === JSON.stringify(b.sections), "同一种子应复现");
assert(a.meta.paperId === b.meta.paperId, "同一种子卷号应相同");

const c = generatePaper({ subject: "math", grade: 1, term: "上", difficulty: "hard", structure: "standard", fullScore: 100, seed: 778 });
assert(JSON.stringify(a.sections) !== JSON.stringify(c.sections), "不同种子应不同卷");

const dummy = allocateScores(
  [
    { title: "一、口算", items: [{ kind: "oral", answer: "1" }, { kind: "oral", answer: "2" }] },
    { title: "二、应用", items: [{ kind: "word", answer: "3" }] },
  ],
  100,
);
assert(dummy.reduce((s, sec) => s + sec.score, 0) === 100, "allocateScores 应为 100");

function itemCount(paper) {
  return paper.sections.reduce((s, sec) => s + sec.items.length, 0);
}

function fingerprint(paper) {
  return paper.sections
    .map((s) =>
      s.items
        .map((it) => `${it.kind}|${it.prompt}|${it.pinyin || ""}|${it.figure || ""}|${it.passage?.title || ""}`)
        .join("~"),
    )
    .join("||");
}

const thickMath = generatePaper({ subject: "math", grade: 1, term: "上", difficulty: "medium", structure: "standard", fullScore: 100, seed: 9 });
const thickCn = generatePaper({ subject: "chinese", grade: 1, term: "上", difficulty: "medium", structure: "standard", fullScore: 100, seed: 9 });
assert(itemCount(thickMath) >= 45, `数学标准卷题量偏少：${itemCount(thickMath)}`);
assert(itemCount(thickCn) >= 60, `语文标准卷题量偏少：${itemCount(thickCn)}`);
const writing = thickCn.sections.find((s) => s.layout === "writing");
assert(writing && writing.items[0].figure, "一年级上册看图写话应配线稿");
assert(
  ["park", "school", "family", "spring"].includes(writing.items[0].figure),
  `看图写话插图非法：${writing.items[0].figure}`,
);
assert(writing.items[0].score >= 10 && writing.items[0].score <= 15, `看图写话 ${writing.items[0].score} 分不在 10–15`);
const lastSec = thickCn.sections[thickCn.sections.length - 1];
const lastItem = lastSec.items[lastSec.items.length - 1];
assert(lastItem.score <= 15, `一年级末题 ${lastItem.score} 分过高`);
const reading = thickCn.sections.find((s) => s.layout === "reading");
assert(reading && reading.score >= 10 && reading.score <= 20, `阅读 ${reading && reading.score} 不在 10–20`);

const regen = [];
for (let i = 0; i < 3; i += 1) {
  regen.push(
    generatePaper({
      subject: "chinese",
      grade: 1,
      term: "上",
      difficulty: "medium",
      structure: "standard",
      fullScore: 100,
      entropy: `regen-${i}-nonce`,
    }),
  );
}
assert(fingerprint(regen[0]) !== fingerprint(regen[1]), "连续生成第 1、2 套语文应不同");
assert(fingerprint(regen[1]) !== fingerprint(regen[2]), "连续生成第 2、3 套语文应不同");
assert(fingerprint(regen[0]) !== fingerprint(regen[2]), "连续生成第 1、3 套语文应不同");
for (const p of regen) {
  checkPaper(p, 100, "regen-cn");
  const w = p.sections.find((s) => s.layout === "writing");
  assert(w.items[0].score <= 15, `再生卷写话 ${w.items[0].score} 分过高`);
  const last = p.sections[p.sections.length - 1].items.slice(-1)[0];
  assert(last.score <= 15, `再生卷末题 ${last.score} 分过高`);
}

const scrambleRng = createRng(20241211);
const origWords = ["小鸟", "飞", "回", "家"];
for (let i = 0; i < 40; i += 1) {
  const mixed = scrambleTokens(scrambleRng, origWords);
  assert(mixed.join("") !== origWords.join(""), `scrambleTokens 第 ${i} 次仍是原序`);
  assert([...mixed].sort().join("|") === [...origWords].sort().join("|"), "打乱后词集合变了");
}

const preview = renderPaper(thickCn, { showAnswers: false });
assert(!preview.includes("answer-key"), "未勾选答案时卷面不应出现答题区");
const sentSec = thickCn.sections.find((s) => s.layout === "sentence");
assert(sentSec && sentSec.items.length > 0, "一年级标准卷应有连词成句");
for (const it of sentSec.items) {
  assert(!preview.includes(it.answer), `卷面漏出连词成句答案：${it.answer}`);
}

console.log(
  `ok ${n} 套标准卷 + 结构/满分组合 + 复现检查；数学${itemCount(thickMath)}题 语文${itemCount(thickCn)}题 写话${writing.items[0].score}分`,
);
