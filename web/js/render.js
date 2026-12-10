/**
 * 把试卷数据画成 A4 卷面：卷头、大题分值、小题「（n分）」、答题空、作文格。
 */

import { renderFigure } from "./figures.js";

function escapeHtml(value) {
  return String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function scoreMark(n) {
  return `<span class="q-score">（${Number(n) || 0}分）</span>`;
}

function blank(width) {
  return `<span class="blank" style="min-width:${width || 48}px"></span>`;
}

function writeLines(count, className) {
  const n = Math.max(1, count);
  let html = `<div class="${className || "write-lines"}">`;
  for (let i = 0; i < n; i += 1) html += `<div class="wline"></div>`;
  html += "</div>";
  return html;
}

function tianSquares(n) {
  let html = `<div class="tian-row" aria-hidden="true">`;
  for (let i = 0; i < n; i += 1) {
    html += `<span class="tian"></span>`;
  }
  html += "</div>";
  return html;
}

function zuowenGrid(cells) {
  const n = Math.max(80, Math.min(cells || 200, 400));
  let html = `<div class="zuowen-grid" aria-label="作文格">`;
  for (let i = 0; i < n; i += 1) html += `<span></span>`;
  html += "</div>";
  return html;
}

function figureSvg(fig) {
  return renderFigure(fig);
}

function verticalBlock(v) {
  if (!v) return "";
  const a = String(v.a);
  const b = String(v.b);
  const op = v.op || "+";
  return `<div class="vline-calc">
    <div class="vr num">${escapeHtml(a)}</div>
    <div class="vr"><span class="op">${escapeHtml(op)}</span> ${escapeHtml(b)}</div>
    <div class="vr-line"></div>
    <div class="vr ans-space"></div>
  </div>`;
}

function renderOral(items) {
  let html = `<ol class="q-grid cols-4">`;
  for (const it of items) {
    html += `<li class="q-cell">
      <span class="q-no">${it.no}.</span>${scoreMark(it.score)}
      <span class="q-text">${escapeHtml(it.prompt)}</span>${blank(42)}
    </li>`;
  }
  html += "</ol>";
  return html;
}

function renderPinyin(items) {
  let html = `<ol class="pinyin-grid">`;
  for (const it of items) {
    html += `<li>
      <span class="q-no">${it.no}.</span>${scoreMark(it.score)}
      <div class="py-block">
        <div class="py">${escapeHtml(it.pinyin)}</div>
        ${tianSquares(it.squares || 1)}
      </div>
    </li>`;
  }
  html += "</ol>";
  return html;
}

function renderGroup(items) {
  let html = `<ol class="group-grid">`;
  for (const it of items) {
    html += `<li>
      <span class="q-no">${it.no}.</span>${scoreMark(it.score)}
      <span class="lead">${escapeHtml(it.prompt)}</span>
      ${blank(72)}　${blank(72)}
    </li>`;
  }
  html += "</ol>";
  return html;
}

function renderChoice(items) {
  let html = `<ol class="q-list">`;
  for (const it of items) {
    html += `<li class="q-block">
      <div class="q-head"><span class="q-no">${it.no}.</span>${scoreMark(it.score)}
        <span class="q-text">${escapeHtml(it.prompt)}</span></div>
      <div class="opts">`;
    (it.options || []).forEach((op, i) => {
      const letter = "ABCD"[i] || String(i + 1);
      html += `<span class="opt">${letter}. ${escapeHtml(op)}</span>`;
    });
    html += `</div></li>`;
  }
  html += "</ol>";
  return html;
}

function renderJudge(items) {
  let html = `<ol class="q-list judge-list">`;
  for (const it of items) {
    html += `<li class="q-block">
      <span class="q-no">${it.no}.</span>${scoreMark(it.score)}
      <span class="q-text">${escapeHtml(it.prompt)}</span>
      <span class="judge-blank">（        ）</span>
    </li>`;
  }
  html += "</ol>";
  return html;
}

function renderSentence(items) {
  let html = `<ol class="q-list">`;
  for (const it of items) {
    html += `<li class="q-block">
      <div class="q-head"><span class="q-no">${it.no}.</span>${scoreMark(it.score)}
        <span class="q-text">把下面的词语连成一句通顺的话：${escapeHtml(it.prompt)}</span></div>
      ${writeLines(it.lines || 2)}
    </li>`;
  }
  html += "</ol>";
  return html;
}

function renderFill(items) {
  let html = `<ol class="q-list">`;
  for (const it of items) {
    html += `<li class="q-block">
      <span class="q-no">${it.no}.</span>${scoreMark(it.score)}
      <span class="q-text">${escapeHtml(it.prompt)}</span>
      ${it.figure ? figureSvg(it.figure) : ""}
    </li>`;
  }
  html += "</ol>";
  return html;
}

function renderCalc(items) {
  let html = `<div class="calc-grid">`;
  for (const it of items) {
    html += `<div class="calc-item">
      <div class="q-head"><span class="q-no">${it.no}.</span>${scoreMark(it.score)}
        <span class="q-text">${escapeHtml(it.prompt)}</span></div>
      ${it.vertical ? verticalBlock(it.vertical) : writeLines(3, "write-lines short")}
    </div>`;
  }
  html += "</div>";
  return html;
}

function renderShape(items) {
  let html = "";
  for (const it of items) {
    html += `<div class="q-block">
      <div class="q-head"><span class="q-no">${it.no}.</span>${scoreMark(it.score)}
        <span class="q-text">${escapeHtml(it.prompt)}</span></div>
      ${figureSvg(it.figure)}
      ${(it.blanks || ["（        ）", "（        ）"]).map((b) => `<p class="shape-blank">${escapeHtml(b)}</p>`).join("")}
    </div>`;
  }
  return html;
}

function renderWord(items) {
  let html = `<ol class="q-list">`;
  for (const it of items) {
    html += `<li class="q-block word-q">
      <div class="q-head"><span class="q-no">${it.no}.</span>${scoreMark(it.score)}
        <span class="q-text">${escapeHtml(it.prompt)}</span></div>
      ${it.figure ? figureSvg(it.figure) : ""}
      <p class="solve-lab">解：</p>
      ${writeLines(5, "write-lines")}
      <p class="solve-lab">答：${blank(120)}${it.unit ? escapeHtml(it.unit) : ""}</p>
    </li>`;
  }
  html += "</ol>";
  return html;
}

function renderReading(items) {
  const first = items.find((it) => it.passage);
  let html = "";
  if (first && first.passage) {
    html += `<div class="passage">
      <h3 class="passage-title">${escapeHtml(first.passage.title)}</h3>
      <p class="passage-body">${escapeHtml(first.passage.text)}</p>
    </div>`;
  }
  html += `<ol class="q-list">`;
  for (const it of items) {
    html += `<li class="q-block">
      <div class="q-head"><span class="q-no">${it.no}.</span>${scoreMark(it.score)}
        <span class="q-text">${escapeHtml(it.prompt)}</span></div>`;
    if (it.options) {
      html += `<div class="opts">`;
      it.options.forEach((op, i) => {
        html += `<span class="opt">${"ABCD"[i]}. ${escapeHtml(op)}</span>`;
      });
      html += `</div>`;
    }
    html += writeLines(it.lines || 3);
    html += `</li>`;
  }
  html += "</ol>";
  return html;
}

function renderWriting(items) {
  const it = items[0];
  if (!it) return "";
  let html = `<div class="q-block writing">
    <div class="q-head"><span class="q-no">${it.no}.</span>${scoreMark(it.score)}
      <span class="q-text">${escapeHtml(it.prompt)}</span></div>
    <p class="hint">${escapeHtml(it.hint || "")}</p>
    ${it.figure ? figureSvg(it.figure) : ""}`;
  if (it.grid && it.grid > 0) {
    html += `<p class="grid-note">请写在方格内，注意标点占一格，开头空两格。</p>`;
    html += zuowenGrid(it.grid);
  } else {
    html += writeLines(it.minLines || 8);
  }
  html += "</div>";
  return html;
}

function renderItems(sec) {
  const kind = (sec.items[0] && sec.items[0].kind) || sec.layout;
  if (sec.layout === "grid" || kind === "oral") return renderOral(sec.items);
  if (sec.layout === "pinyin" || kind === "pinyin") return renderPinyin(sec.items);
  if (sec.layout === "group" || kind === "group") return renderGroup(sec.items);
  if (kind === "choice" || sec.layout === "choice") return renderChoice(sec.items);
  if (kind === "judge" || sec.layout === "judge") return renderJudge(sec.items);
  if (kind === "sentence" || sec.layout === "sentence") return renderSentence(sec.items);
  if (kind === "calc" || sec.layout === "calc") return renderCalc(sec.items);
  if (kind === "shape") return renderShape(sec.items);
  if (kind === "word") return renderWord(sec.items);
  if (kind === "reading" || sec.layout === "reading") return renderReading(sec.items);
  if (kind === "writing" || sec.layout === "writing") return renderWriting(sec.items);
  return renderFill(sec.items);
}

function scoreTable(paper) {
  const secs = paper.sections;
  let head = "<tr><th>题号</th>";
  let full = "<tr><th>满分</th>";
  let got = "<tr><th>得分</th>";
  secs.forEach((s) => {
    head += `<th>${escapeHtml(s.indexNum)}</th>`;
    full += `<td>${s.score}</td>`;
    got += `<td></td>`;
  });
  head += "<th>总分</th></tr>";
  full += `<td>${paper.meta.fullScore}</td></tr>`;
  got += "<td></td></tr>";
  return `<table class="score-board"><thead>${head}</thead><tbody>${full}${got}</tbody></table>`;
}

function examNoBoxes() {
  let html = `<span class="exam-no" aria-label="考号">`;
  for (let i = 0; i < 6; i += 1) html += `<span></span>`;
  html += "</span>";
  return html;
}

export function renderPaper(paper, options) {
  const showAnswers = Boolean(options && options.showAnswers);
  const m = paper.meta;
  const units = (m.units || []).slice(0, 6).join("；");

  let body = "";
  for (const sec of paper.sections) {
    body += `<section class="sec">
      <h2 class="sec-title">
        <span>${escapeHtml(sec.title)}</span>
        <span class="sec-got">得分 ${blank(36)}</span>
      </h2>
      ${renderItems(sec)}
    </section>`;
  }

  let answers = "";
  if (showAnswers) {
    answers += `<section class="sec answer-key page-break">
      <h2 class="sec-title">参考答案（不发给学生）</h2>
      <ol class="answer-list">`;
    for (const sec of paper.sections) {
      for (const it of sec.items) {
        answers += `<li><strong>${escapeHtml(sec.indexNum)}${it.no}</strong>（${it.score}分）
          ${escapeHtml(it.answer ?? "略")}</li>`;
      }
    }
    answers += `</ol></section>`;
  }

  return `<article class="paper" id="sheet">
    <div class="bind-mark" aria-hidden="true">装<br/>订<br/>线</div>
    <header class="sheet-head">
      <p class="edition">人教版（PEP）　小学阶段检测卷　·　闭卷</p>
      <h1 class="paper-title">${escapeHtml(m.title)}</h1>
      <p class="paper-sub">${escapeHtml(m.gradeName)}${escapeHtml(m.termName)}　${escapeHtml(m.subjectName)}　${escapeHtml(m.difficultyName)}　${escapeHtml(m.structureName)}</p>
      <div class="meta-row">
        <label>班级 ${blank(90)}</label>
        <label>姓名 ${blank(90)}</label>
        <label>考号 ${examNoBoxes()}</label>
      </div>
      <div class="score-pair">
        <div class="score-box"><span>满分</span><strong>${m.fullScore}</strong></div>
        <div class="score-box write"><span>得分</span><strong></strong></div>
      </div>
      ${scoreTable(paper)}
      <p class="coverage">出题范围（人教版）：${escapeHtml(units)}${(m.units || []).length > 6 ? "……" : ""}</p>
      <p class="paper-id">卷号 ${escapeHtml(m.paperId)}　同一卷号可复现本卷</p>
    </header>
    ${body}
    <footer class="sheet-foot">
      <p class="end-line">—— 全卷完 ——</p>
      ${scoreTable(paper)}
      <p class="foot-note">人教版（PEP）　仅供班级与家庭练习使用　请用黑色签字笔或铅笔作答　卷面总分 ${m.fullScore} 分</p>
    </footer>
    ${answers}
  </article>`;
}
