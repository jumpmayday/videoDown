import { generatePaper } from "./paper.js";
import { renderPaper } from "./render.js";

const $ = (id) => document.getElementById(id);

/** 同一毫秒连点「生成新卷」也要换种子 */
let genNonce = 0;

function selected(name) {
  const el = document.querySelector(`input[name="${name}"]:checked`);
  return el ? el.value : null;
}

function readConfig(freshSeed) {
  const seedRaw = $("seedInput").value.trim();
  if (freshSeed) {
    genNonce += 1;
  }
  return {
    subject: selected("subject") || "math",
    grade: Number(selected("grade") || 1),
    term: selected("term") || "上",
    difficulty: selected("difficulty") || "medium",
    structure: $("structure").value,
    fullScore: Number($("fullScore").value) || 100,
    customTitle: $("customTitle").value,
    seed: freshSeed ? undefined : seedRaw || undefined,
    entropy: freshSeed
      ? `${Date.now()}-${genNonce}-${Math.random().toString(36).slice(2, 10)}`
      : undefined,
  };
}

function totalCheck(paper) {
  let itemSum = 0;
  let secSum = 0;
  for (const sec of paper.sections) {
    const s = sec.items.reduce((n, it) => n + it.score, 0);
    secSum += sec.score;
    itemSum += s;
  }
  const ok =
    itemSum === paper.meta.fullScore &&
    secSum === paper.meta.fullScore &&
    paper.meta.total === paper.meta.fullScore;
  return { ok, itemSum, secSum };
}

let current = null;
let printWithAnswers = false;

function renderCurrent() {
  const host = $("paper-host");
  if (!current) {
    host.innerHTML = "";
    return;
  }
  host.innerHTML = renderPaper(current, { showAnswers: $("showAnswers").checked || printWithAnswers });
  const chk = totalCheck(current);
  $("score-check").textContent = chk.ok
    ? `分值核对：小题 ${chk.itemSum} = 大题 ${chk.secSum} = 满分 ${current.meta.fullScore}`
    : `分值异常：小题 ${chk.itemSum} / 大题 ${chk.secSum} / 满分 ${current.meta.fullScore}`;
  $("status").textContent = `已出卷 · 卷号 ${current.meta.paperId} · 种子 ${current.meta.seed}`;
  $("seedInput").value = String(current.meta.seed);
}

function generate(fresh) {
  try {
    if (fresh) {
      $("seedInput").value = "";
    }
    current = generatePaper(readConfig(fresh));
    printWithAnswers = false;
    renderCurrent();
  } catch (err) {
    console.error(err);
    $("status").textContent = "生成失败，请换一组条件再试。";
  }
}

function buildGrades() {
  const box = $("grade-group");
  box.innerHTML = "";
  for (let g = 1; g <= 6; g += 1) {
    const label = document.createElement("label");
    label.innerHTML = `<input type="radio" name="grade" value="${g}" ${g === 1 ? "checked" : ""} /><span>${g} 年级</span>`;
    box.appendChild(label);
  }
}

function bind() {
  buildGrades();
  $("btn-new").addEventListener("click", () => generate(true));
  $("btn-again").addEventListener("click", () => generate(true));
  $("showAnswers").addEventListener("change", renderCurrent);
  $("btn-print").addEventListener("click", () => {
    printWithAnswers = false;
    $("showAnswers").checked = false;
    renderCurrent();
    window.print();
  });
  $("btn-print-ans").addEventListener("click", () => {
    printWithAnswers = true;
    renderCurrent();
    window.print();
  });
  document.querySelectorAll("input[name='subject'], input[name='grade'], input[name='term'], input[name='difficulty']").forEach((el) => {
    el.addEventListener("change", () => generate(true));
  });
  $("grade-group").addEventListener("change", () => generate(true));
  $("structure").addEventListener("change", () => generate(true));
  $("fullScore").addEventListener("change", () => generate(true));
}

bind();
generate(true);
