/**
 * 把试卷数据画成 A4 卷面：卷头、大题分值、小题「（n分）」、答题空、作文格。
 */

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

function figureSvg(name) {
  if (name === "park") {
    return `<svg class="scene" viewBox="0 0 320 140" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
      <rect width="320" height="140" fill="#e8f4fc"/>
      <circle cx="52" cy="32" r="16" fill="#f4c430"/>
      <rect x="0" y="100" width="320" height="40" fill="#8fbc6a"/>
      <circle cx="230" cy="78" r="36" fill="#3f8f4a"/>
      <rect x="222" y="90" width="16" height="30" fill="#7a4e2d"/>
      <circle cx="130" cy="92" r="18" fill="#f3d1a3"/>
      <rect x="122" y="108" width="16" height="22" fill="#3d6fb8"/>
      <circle cx="170" cy="108" r="10" fill="#ddd"/>
    </svg>`;
  }
  if (name === "spring") {
    return `<svg class="scene" viewBox="0 0 320 140" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
      <rect width="320" height="140" fill="#e7f6ea"/>
      <path d="M20 40 Q80 70 140 40 T260 50" fill="none" stroke="#7eb6d9" stroke-width="3"/>
      <circle cx="80" cy="96" r="8" fill="#f7a1b8"/>
      <circle cx="120" cy="90" r="8" fill="#f7a1b8"/>
      <ellipse cx="210" cy="48" rx="18" ry="8" fill="#4a6fa5"/>
      <rect x="0" y="110" width="320" height="30" fill="#9ccc65"/>
    </svg>`;
  }
  if (name === "school") {
    return `<svg class="scene" viewBox="0 0 320 140" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
      <rect width="320" height="140" fill="#f4f1e8"/>
      <rect x="40" y="40" width="120" height="70" fill="#e7c7a0" stroke="#5b4636"/>
      <polygon points="40,40 100,18 160,40" fill="#c45c4a"/>
      <rect x="90" y="78" width="20" height="32" fill="#6b4a32"/>
      <circle cx="220" cy="88" r="14" fill="#f3d1a3"/>
      <circle cx="258" cy="88" r="14" fill="#f3d1a3"/>
      <rect x="0" y="110" width="320" height="30" fill="#88b05a"/>
    </svg>`;
  }
  if (name === "family") {
    return `<svg class="scene" viewBox="0 0 320 140" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
      <rect width="320" height="140" fill="#fff6e8"/>
      <rect x="70" y="70" width="180" height="40" fill="#d8b48a"/>
      <circle cx="110" cy="58" r="14" fill="#f3d1a3"/>
      <circle cx="160" cy="54" r="12" fill="#f3d1a3"/>
      <circle cx="208" cy="58" r="14" fill="#f3d1a3"/>
      <rect x="0" y="110" width="320" height="30" fill="#cfc0a8"/>
    </svg>`;
  }
  if (name === "g1-solid") {
    return `<svg class="scene" viewBox="0 0 320 110" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
      <rect x="24" y="36" width="70" height="44" fill="#cde8f5" stroke="#1f4b66"/>
      <polygon points="24,36 44,22 114,22 94,36" fill="#9fd0e8" stroke="#1f4b66"/>
      <polygon points="94,36 114,22 114,66 94,80" fill="#7fb7d4" stroke="#1f4b66"/>
      <rect x="130" y="40" width="50" height="40" fill="#f3d39a" stroke="#1f4b66"/>
      <polygon points="130,40 148,28 198,28 180,40" fill="#e6c07c" stroke="#1f4b66"/>
      <circle cx="250" cy="58" r="26" fill="#e7e7e7" stroke="#1f4b66"/>
    </svg>`;
  }
  if (name === "g1-plane") {
    return `<svg class="scene" viewBox="0 0 320 100" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
      <circle cx="40" cy="50" r="22" fill="none" stroke="#1f4b66" stroke-width="2"/>
      <rect x="80" y="28" width="44" height="44" fill="none" stroke="#1f4b66" stroke-width="2"/>
      <polygon points="160,72 180,28 200,72" fill="none" stroke="#1f4b66" stroke-width="2"/>
      <rect x="220" y="34" width="36" height="36" fill="#cde8f5" stroke="#1f4b66"/>
      <circle cx="290" cy="52" r="18" fill="#ddd" stroke="#1f4b66"/>
    </svg>`;
  }
  if (name === "g2-angle") {
    return `<svg class="scene" viewBox="0 0 320 90" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
      <path d="M20 70 L20 20 L70 70" fill="none" stroke="#1f4b66" stroke-width="2"/>
      <rect x="20" y="58" width="12" height="12" fill="none" stroke="#1f4b66"/>
      <path d="M110 70 L150 20 L190 70" fill="none" stroke="#1f4b66" stroke-width="2"/>
      <path d="M220 70 L300 70 L250 24" fill="none" stroke="#1f4b66" stroke-width="2"/>
    </svg>`;
  }
  return "";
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

function renderFill(items) {
  let html = `<ol class="q-list">`;
  for (const it of items) {
    html += `<li class="q-block">
      <span class="q-no">${it.no}.</span>${scoreMark(it.score)}
      <span class="q-text">${escapeHtml(it.prompt)}</span>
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
      <p class="solve-lab">解：</p>
      ${writeLines(4, "write-lines")}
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
    html += writeLines(it.lines || 2);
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
