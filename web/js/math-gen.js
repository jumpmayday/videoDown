/**
 * 人教版（PEP）小学数学试卷生成器。
 * 知识点按现行人教版 1–6 年级上下册编排，困难度只调节范围内配比，不超纲。
 */

function nstr(n) {
  return String(n);
}

function addNoCarryDigits(rng, digits) {
  // 逐位不进位，贴合一年级下「100以内加减（一）」
  const a = [];
  const b = [];
  for (let i = 0; i < digits; i += 1) {
    const minA = i === digits - 1 ? 1 : 0;
    const da = rng.int(minA, 8);
    const db = rng.int(i === digits - 1 && da === 0 ? 1 : 0, 9 - da);
    a.push(da);
    b.push(db);
  }
  const av = parseInt(a.reverse().join(""), 10);
  const bv = parseInt(b.reverse().join(""), 10);
  return { a: av, b: bv, r: av + bv };
}

function addMustCarryOnes(rng, maxSum) {
  // 个位必须进位：一年级上「20以内进位加法」、二年级上「100以内进位加」
  let a;
  let b;
  let guard = 0;
  do {
    a = rng.int(2, Math.min(9, maxSum - 1));
    b = rng.int(Math.max(1, 10 - a), Math.min(9, maxSum - a));
    guard += 1;
  } while (a + b > maxSum && guard < 40);
  if (a + b > maxSum) {
    a = 8;
    b = 5;
  }
  return { a, b, r: a + b };
}

function subNoBorrow(rng, maxVal) {
  const a = rng.int(Math.min(6, maxVal), maxVal);
  const b = rng.int(0, a);
  const a0 = a % 10;
  const b0 = b % 10;
  if (b0 <= a0) return { a, b, r: a - b };
  const bb = Math.min(a0, b);
  return { a, b: bb, r: a - bb };
}

function subMustBorrowOnes(rng, minA, maxA) {
  // 个位退位：一年级下「20以内退位减法」
  const a = rng.int(minA, maxA);
  const a0 = a % 10;
  const b0 = rng.int(a0 + 1, 9);
  const maxB = Math.min(a - 1, Math.floor(a / 10) * 10 + b0);
  let b = b0;
  if (a >= 10) {
    const tens = rng.int(0, Math.floor((a - b0) / 10));
    b = tens * 10 + b0;
    if (b >= a) b = b0;
  }
  if (b <= 0 || b >= a || a0 >= b % 10) {
    const aa = rng.int(11, Math.min(20, maxA));
    const bb = rng.int((aa % 10) + 1, 9);
    return { a: aa, b: bb, r: aa - bb };
  }
  return { a, b, r: a - b };
}

function twoDigitAdd(rng, carry) {
  if (carry === "none") {
    const onesA = rng.int(0, 8);
    const onesB = rng.int(0, 9 - onesA);
    const tensA = rng.int(1, 8);
    const tensB = rng.int(0, 9 - tensA);
    const a = tensA * 10 + onesA;
    const b = tensB * 10 + onesB;
    return { a, b, r: a + b };
  }
  const onesA = rng.int(2, 9);
  const onesB = rng.int(10 - onesA, 9);
  const tensA = rng.int(1, 8);
  const tensB = rng.int(0, 8 - tensA);
  const a = tensA * 10 + onesA;
  const b = tensB * 10 + onesB;
  return { a, b, r: a + b };
}

function twoDigitSub(rng, borrow) {
  if (borrow === "none") {
    const onesA = rng.int(1, 9);
    const onesB = rng.int(0, onesA);
    const tensA = rng.int(1, 9);
    const tensB = rng.int(0, tensA);
    const a = tensA * 10 + onesA;
    const b = tensB * 10 + onesB;
    if (b === 0) {
      return { a, b: 1, r: a - 1 };
    }
    return { a, b, r: a - b };
  }
  const onesA = rng.int(0, 8);
  const onesB = rng.int(onesA + 1, 9);
  const tensA = rng.int(2, 9);
  const tensB = rng.int(1, tensA - 1);
  const a = tensA * 10 + onesA;
  const b = tensB * 10 + onesB;
  return { a, b, r: a - b };
}

function mulTable(rng, maxFactor) {
  const a = rng.int(2, maxFactor);
  const b = rng.int(1, 9);
  return { a, b, r: a * b };
}

function formatOp(a, op, b, rHidden = true) {
  return {
    kind: "oral",
    prompt: `${a} ${op} ${b} =`,
    blank: rHidden,
    answer: nstr(op === "×" ? a * b : op === "÷" ? a / b : op === "+" ? a + b : a - b),
  };
}

function itemOral(expr, answer) {
  return { kind: "oral", prompt: expr, blank: true, answer: nstr(answer) };
}

function itemFill(prompt, answer) {
  return { kind: "fill", prompt, answer: nstr(answer) };
}

function itemChoice(prompt, options, answer) {
  return { kind: "choice", prompt, options, answer };
}

function itemCalc(prompt, answer, vertical) {
  return { kind: "calc", prompt, answer: nstr(answer), vertical: vertical || null };
}

function itemWord(prompt, answer, unit) {
  return { kind: "word", prompt, answer: nstr(answer), unit: unit || "" };
}

function pickCarryMode(difficulty, allowCarry) {
  if (!allowCarry) return "none";
  if (difficulty === "easy") return "none";
  if (difficulty === "hard") return "must";
  return "any";
}

/** 人教版各册核心单元（用于卷头「覆盖范围」） */
export const MATH_UNITS = {
  1: {
    上: [
      "准备课（数一数、比多少）",
      "位置（上下前后左右）",
      "1～5 的认识和加减法",
      "认识图形（立体）",
      "6～10 的认识和加减法",
      "11～20 各数的认识",
      "认识钟表（整时、半时）",
      "20 以内的进位加法",
    ],
    下: [
      "20 以内的退位减法",
      "图形的拼组（平面图形）",
      "100 以内数的认识",
      "认识人民币",
      "100 以内的加法和减法（一）（不进位、不退位）",
      "找规律",
      "分类与整理",
    ],
  },
  2: {
    上: [
      "长度单位（厘米、米）",
      "100 以内的加法和减法（二）（进位、退位）",
      "角的初步认识",
      "表内乘法（一）（2～6 的乘法口诀）",
      "观察物体（一）",
      "表内乘法（二）（7～9 的乘法口诀）",
      "认识时间（时、分）",
    ],
    下: [
      "数据收集整理",
      "表内除法（一）",
      "图形的运动（一）",
      "表内除法（二）",
      "混合运算",
      "有余数的除法",
      "万以内数的认识",
      "克和千克",
    ],
  },
  3: {
    上: [
      "时、分、秒",
      "万以内的加法和减法（一）",
      "测量（毫米、分米、千米、吨）",
      "万以内的加法和减法（二）",
      "倍的认识",
      "多位数乘一位数",
      "长方形和正方形（周长）",
      "分数的初步认识",
    ],
    下: [
      "位置与方向（一）",
      "除数是一位数的除法",
      "复式统计表",
      "两位数乘两位数",
      "面积",
      "年、月、日",
      "小数的初步认识",
    ],
  },
  4: {
    上: [
      "大数的认识",
      "公顷和平方千米",
      "角的度量",
      "三位数乘两位数",
      "平行四边形和梯形",
      "除数是两位数的除法",
      "条形统计图",
    ],
    下: [
      "四则运算",
      "观察物体（二）",
      "运算定律",
      "小数的意义和性质",
      "三角形",
      "小数的加法和减法",
      "图形的运动（二）",
      "平均数",
    ],
  },
  5: {
    上: [
      "小数乘法",
      "位置",
      "小数除法",
      "可能性",
      "简易方程",
      "多边形的面积",
      "植树问题（数学广角）",
    ],
    下: [
      "观察物体（三）",
      "因数与倍数",
      "长方体和正方体",
      "分数的意义和性质",
      "图形的运动（三）",
      "分数的加法和减法",
      "折线统计图",
    ],
  },
  6: {
    上: ["分数乘法", "位置与方向（二）", "分数除法", "比", "圆", "百分数（一）", "扇形统计图"],
    下: ["负数", "百分数（二）", "圆柱与圆锥", "比例", "鸽巢问题（数学广角）", "整理和复习"],
  },
};

function unitsFor(grade, term) {
  const g = MATH_UNITS[grade];
  if (!g) return [];
  if (term === "全年") return [...g.上, ...g.下];
  return g[term] || g.上;
}

function includeSecondSemester(term, difficulty) {
  if (term === "下") return true;
  if (term === "上") return false;
  // 全年：困难卷偏下册综合，简单卷偏上册巩固
  return difficulty !== "easy";
}

function paperCounts(structure, grade) {
  // 标准卷按小学单元/期末卷题量：口算约 20，填空选择计算应用都够铺 2–4 页
  if (structure === "compact") {
    return { oral: 12, fill: 6, choice: 4, calc: 4, word: 3, shape: 0 };
  }
  if (structure === "oral") {
    return { oral: 40, fill: 0, choice: 0, calc: 0, word: 0, shape: 0 };
  }
  if (structure === "word") {
    return { oral: 0, fill: 8, choice: 0, calc: 6, word: 8, shape: 0 };
  }
  return {
    oral: 20,
    fill: 10,
    choice: 8,
    calc: 8,
    word: 6,
    shape: grade <= 2 ? 2 : 0,
  };
}

function genOralG1(rng, term, difficulty) {
  const items = [];
  const second = includeSecondSemester(term, difficulty);
  const n = arguments.length; // unused placeholder removed below
  void n;
  return { items, second };
}

function tryPush(items, item) {
  const key = item.prompt;
  if (items.some((x) => x.prompt === key)) return false;
  items.push(item);
  return true;
}

function pushAddSub10(rng, items) {
  // 10 以内加减：避免 0+0、n−0 等无思维量口算
  const a = rng.int(1, 9);
  if (rng.chance(0.55)) {
    const b = rng.int(1, 10 - a);
    return tryPush(items, itemOral(`${a} + ${b} =`, a + b));
  }
  const b = rng.int(1, a);
  if (a === b && rng.chance(0.5)) {
    return tryPush(items, itemOral(`${a} + ${b} =`, a + b));
  }
  return tryPush(items, itemOral(`${a} − ${b} =`, a - b));
}

function pushAdd20Carry(rng, items) {
  const { a, b, r } = addMustCarryOnes(rng, 20);
  return tryPush(items, itemOral(`${a} + ${b} =`, r));
}

function pushSub20Borrow(rng, items) {
  const { a, b, r } = subMustBorrowOnes(rng, 11, 20);
  return tryPush(items, itemOral(`${a} − ${b} =`, r));
}

function pushAddSub100Plain(rng, items, op) {
  if (op === "+") {
    const pair = twoDigitAdd(rng, "none");
    return tryPush(items, itemOral(`${pair.a} + ${pair.b} =`, pair.r));
  }
  const pair = twoDigitSub(rng, "none");
  return tryPush(items, itemOral(`${pair.a} − ${pair.b} =`, pair.r));
}

function pushAddSub100Carry(rng, items, op) {
  if (op === "+") {
    const pair = twoDigitAdd(rng, "must");
    return tryPush(items, itemOral(`${pair.a} + ${pair.b} =`, pair.r));
  }
  const pair = twoDigitSub(rng, "must");
  return tryPush(items, itemOral(`${pair.a} − ${pair.b} =`, pair.r));
}

function generateOral(rng, grade, term, difficulty, count) {
  const items = [];
  const second = includeSecondSemester(term, difficulty);
  let guard = 0;
  while (items.length < count && guard < count * 8) {
    guard += 1;
    if (grade === 1) {
      if (term === "上" || (term === "全年" && !second)) {
        if (difficulty === "easy") pushAddSub10(rng, items);
        else if (difficulty === "hard" || rng.chance(0.45)) pushAdd20Carry(rng, items);
        else pushAddSub10(rng, items);
      } else {
        // 一下：退位减 + 100 以内不进退位
        const roll = rng.float();
        if (difficulty === "easy") {
          if (roll < 0.4) pushSub20Borrow(rng, items);
          else if (roll < 0.7) pushAddSub10(rng, items);
          else pushAddSub100Plain(rng, items, rng.chance(0.5) ? "+" : "−");
        } else if (difficulty === "hard") {
          if (roll < 0.45) pushSub20Borrow(rng, items);
          else pushAddSub100Plain(rng, items, rng.chance(0.5) ? "+" : "−");
        } else if (roll < 0.35) pushSub20Borrow(rng, items);
        else pushAddSub100Plain(rng, items, rng.chance(0.5) ? "+" : "−");
      }
    } else if (grade === 2) {
      if (!second) {
        const roll = rng.float();
        if (roll < 0.45) {
          pushAddSub100Carry(rng, items, rng.chance(0.5) ? "+" : "−");
        } else {
          const maxF = difficulty === "easy" ? 6 : 9;
          const { a, b, r } = mulTable(rng, maxF);
          tryPush(items, itemOral(`${a} × ${b} =`, r));
        }
      } else {
        const roll = rng.float();
        if (roll < 0.4) {
          const { a, b, r } = mulTable(rng, 9);
          tryPush(items, itemOral(`${r} ÷ ${a} =`, b));
        } else if (roll < 0.7) {
          const { a, b, r } = mulTable(rng, 9);
          tryPush(items, itemOral(`${a} × ${b} =`, r));
        } else if (difficulty !== "easy") {
          const d = rng.int(2, 9);
          const q = rng.int(2, 9);
          const rem = rng.int(1, d - 1);
          const dividend = d * q + rem;
          tryPush(items, itemOral(`${dividend} ÷ ${d} =`, `${q}……${rem}`));
        } else {
          pushAddSub100Carry(rng, items, rng.chance(0.5) ? "+" : "−");
        }
      }
    } else if (grade === 3) {
      if (!second) {
        const a = rng.int(100, difficulty === "easy" ? 800 : 9000);
        const b = rng.int(10, difficulty === "easy" ? 200 : 2000);
        if (rng.chance(0.5)) tryPush(items, itemOral(`${a} + ${b} =`, a + b));
        else {
          const x = Math.max(a, b);
          const y = Math.min(a, b);
          tryPush(items, itemOral(`${x} − ${y} =`, x - y));
        }
      } else {
        const a = rng.int(12, 89);
        const b = rng.int(2, difficulty === "easy" ? 9 : 32);
        if (rng.chance(0.5)) tryPush(items, itemOral(`${a} × ${b} =`, a * b));
        else {
          const d = rng.int(2, 9);
          const q = rng.int(10, 80);
          tryPush(items, itemOral(`${d * q} ÷ ${d} =`, q));
        }
      }
    } else if (grade === 4) {
      if (!second) {
        const a = rng.int(100, 800);
        const b = rng.int(12, difficulty === "easy" ? 20 : 45);
        if (rng.chance(0.55)) tryPush(items, itemOral(`${a} × ${b} =`, a * b));
        else {
          const d = rng.int(12, 25);
          const q = rng.int(10, 40);
          tryPush(items, itemOral(`${d * q} ÷ ${d} =`, q));
        }
      } else {
        const a = (rng.int(10, 90) / 10).toFixed(1);
        const b = (rng.int(10, 90) / 10).toFixed(1);
        if (rng.chance(0.5)) {
          const r = (Number(a) + Number(b)).toFixed(1);
          tryPush(items, itemOral(`${a} + ${b} =`, r));
        } else {
          const x = Number(a) >= Number(b) ? a : b;
          const y = Number(a) >= Number(b) ? b : a;
          const r = (Number(x) - Number(y)).toFixed(1);
          tryPush(items, itemOral(`${x} − ${y} =`, r));
        }
      }
    } else if (grade === 5) {
      if (!second) {
        const a = (rng.int(11, 99) / 10).toFixed(1);
        const b = rng.int(2, 9);
        const r = (Number(a) * b).toFixed(1);
        tryPush(items, itemOral(`${a} × ${b} =`, r));
      } else {
        const den = rng.pick([2, 3, 4, 5, 6, 8, 10]);
        const n1 = rng.int(1, den - 1);
        const n2 = rng.int(1, den - n1);
        tryPush(
          items,
          itemOral(`${n1}/${den} + ${n2}/${den} =`, `${n1 + n2 === den ? "1" : `${n1 + n2}/${den}`}`),
        );
      }
    } else {
      // 六年级：分数乘除、百分数口算
      if (!second) {
        const n = rng.int(1, 4);
        const d = rng.pick([2, 3, 4, 5]);
        const k = rng.int(2, 6);
        tryPush(items, itemOral(`${n}/${d} × ${k} =`, `${n * k}/${d}`));
      } else {
        const p = rng.pick([10, 20, 25, 50]);
        const base = rng.pick([20, 40, 80, 100, 200]);
        tryPush(items, itemOral(`${base} 的 ${p}% =`, (base * p) / 100));
      }
    }
  }
  return items.slice(0, count);
}

function generateFills(rng, grade, term, difficulty, count) {
  const items = [];
  const second = includeSecondSemester(term, difficulty);
  let guard = 0;
  while (items.length < count && guard < count * 30) {
    guard += 1;
    if (grade === 1 && !second) {
      const type = rng.pick(["compare", "position", "clock", "missing"]);
      if (type === "compare") {
        const a = rng.int(1, difficulty === "hard" ? 20 : 10);
        const b = rng.int(1, difficulty === "hard" ? 20 : 10);
        const sign = a > b ? ">" : a < b ? "<" : "=";
        tryPush(items, itemFill(`在括号里填 >、< 或 =：${a}（    ）${b}`, sign));
      } else if (type === "position") {
        const n = rng.int(2, 9);
        tryPush(items, itemFill(`${n} 在 ${n - 1} 的后面，${n} 比 ${n - 1}（    ）。（填：大 / 小）`, "大"));
      } else if (type === "clock") {
        const h = rng.int(1, 12);
        const half = difficulty !== "easy" && rng.chance(0.4);
        const item = itemFill(
          half ? "看钟面，现在是（    ）时半。" : "看钟面，现在是（    ）时。",
          half ? `${h}时半` : nstr(h),
        );
        item.figure = { type: "clock", hour: h, minute: half ? 30 : 0 };
        tryPush(items, item);
      } else {
        const a = rng.int(1, 8);
        const b = rng.int(1, 9 - a);
        tryPush(items, itemFill(`${a} +（    ）= ${a + b}`, nstr(b)));
      }
    } else if (grade === 1 && second) {
      const type = rng.pick(["rmb", "num100", "pattern"]);
      if (type === "rmb") {
        tryPush(items, itemFill("1 元 =（    ）角。", "10"));
        if (items.length < count) {
          const yuan = rng.int(1, 5);
          tryPush(items, itemFill(`${yuan} 元 =（    ）角。`, nstr(yuan * 10)));
        }
      } else if (type === "num100") {
        const n = rng.int(21, 99);
        tryPush(items, itemFill(`${n} 里面有（    ）个十和（    ）个一。`, `${Math.floor(n / 10)}；${n % 10}`));
      } else {
        const start = rng.int(2, 6);
        const step = difficulty === "hard" ? rng.int(2, 3) : 1;
        tryPush(
          items,
          itemFill(
            `${start}、${start + step}、${start + 2 * step}、${start + 3 * step}、（    ）`,
            nstr(start + 4 * step),
          ),
        );
      }
    } else if (grade === 2) {
      if (!second) {
        if (rng.chance(0.5)) {
          const cm = rng.int(2, 9);
          tryPush(items, itemFill(`${cm} 厘米 =（    ）毫米。`, nstr(cm * 10)));
        } else {
          const { a, b, r } = mulTable(rng, difficulty === "easy" ? 6 : 9);
          tryPush(items, itemFill(`${a} 个 ${b} 相加的和是（    ）。`, nstr(r)));
        }
      } else {
        if (rng.chance(0.5)) {
          tryPush(items, itemFill("1 千克 =（    ）克。", "1000"));
        } else {
          const d = rng.int(2, 9);
          const q = rng.int(2, 9);
          const rem = rng.int(1, d - 1);
          tryPush(items, itemFill(`${d * q + rem} ÷ ${d} =（    ）……（    ）`, `${q}；${rem}`));
        }
      }
    } else if (grade === 3) {
      if (!second) {
        if (rng.chance(0.5)) {
          tryPush(items, itemFill("1 千米 =（    ）米。", "1000"));
        } else {
          const l = rng.int(3, 12);
          const w = rng.int(2, l);
          tryPush(items, itemFill(`长 ${l} 厘米、宽 ${w} 厘米的长方形周长是（    ）厘米。`, nstr(2 * (l + w))));
        }
      } else {
        if (rng.chance(0.5)) {
          const l = rng.int(4, 12);
          const w = rng.int(3, l);
          tryPush(items, itemFill(`长 ${l} 米、宽 ${w} 米的长方形面积是（    ）平方米。`, nstr(l * w)));
        } else {
          tryPush(items, itemFill("一年有（    ）个月，平年有（    ）天。", "12；365"));
        }
      }
    } else if (grade === 4) {
      if (!second) {
        const kind = rng.pick(["yi", "wan", "angle"]);
        if (kind === "yi") tryPush(items, itemFill("1 亿 =（    ）万。", "10000"));
        else if (kind === "wan") tryPush(items, itemFill("1 万 =（    ）个千。", "10"));
        else tryPush(items, itemFill("直角是（    ）度。", "90"));
      } else {
        const a = (rng.int(11, 89) / 10).toFixed(1);
        if (rng.chance(0.5)) {
          tryPush(items, itemFill(`${a} 里面有（    ）个 0.1。`, nstr(Math.round(Number(a) * 10))));
        } else {
          tryPush(items, itemFill("三角形内角和是（    ）度。", "180"));
        }
      }
    } else if (grade === 5) {
      if (!second) {
        const x = rng.int(2, 9);
        const b = rng.int(5, 20);
        if (rng.chance(0.5)) tryPush(items, itemFill(`x + ${b} = ${x + b}，x =（    ）`, nstr(x)));
        else tryPush(items, itemFill(`一个三角形底 ${b} cm、高 ${x} cm，面积是（    ）cm²。`, nstr((b * x) / 2)));
      } else {
        const n = rng.int(2, 12);
        const factors = [];
        for (let i = 1; i <= n; i += 1) if (n % i === 0) factors.push(i);
        if (rng.chance(0.5)) tryPush(items, itemFill(`${n} 的因数有（    ）。`, factors.join("、")));
        else tryPush(items, itemFill("质数只有（    ）两个因数。", "1 和它本身"));
      }
    } else if (!second) {
      const r = rng.int(2, 8);
      if (rng.chance(0.5)) tryPush(items, itemFill(`半径 ${r} 厘米的圆，直径是（    ）厘米。`, nstr(2 * r)));
      else tryPush(items, itemFill(`直径 ${2 * r} 厘米的圆，半径是（    ）厘米。`, nstr(r)));
    } else {
      const s = rng.int(4, 12);
      const h = rng.int(3, 10);
      const kind = rng.pick(["cyl", "cone", "neg", "pct"]);
      if (kind === "cyl") tryPush(items, itemFill(`底面积 ${s} cm²、高 ${h} cm 的圆柱体积是（    ）cm³。`, nstr(s * h)));
      else if (kind === "cone") tryPush(items, itemFill("圆锥体积 =（    ）。（填：三分之一 × 底面积 × 高）", "1/3×底面积×高"));
      else if (kind === "neg") tryPush(items, itemFill(`−${s} 与 ${h} 比较，较大的是（    ）。`, nstr(h)));
      else tryPush(items, itemFill(`${s * 10} 的 ${h * 10}% 是（    ）。`, nstr(s * h)));
    }
  }
  return items.slice(0, count);
}

function generateChoices(rng, grade, term, difficulty, count) {
  const items = [];
  const second = includeSecondSemester(term, difficulty);
  let guard = 0;
  while (items.length < count && guard < count * 30) {
    guard += 1;
    if (grade === 1 && !second) {
      const kind = rng.pick(["shape", "add", "clock", "compare", "compose"]);
      if (kind === "shape") {
        tryPush(items, itemChoice("下列哪个是立体图形？", ["正方形", "长方体", "圆", "三角形"], "长方体"));
      } else if (kind === "add") {
        const aa = difficulty === "hard" ? rng.int(3, 9) : rng.int(1, 8);
        const bb = difficulty === "hard" ? rng.int(10 - Math.min(aa, 9), 9) : rng.int(1, 9 - aa);
        const ans = aa + bb;
        const wrongs = [...new Set([ans + 1, Math.max(0, ans - 1), ans + 2])].filter((x) => x !== ans);
        const opts = rng.shuffle([nstr(ans), ...wrongs.slice(0, 3).map(nstr)]);
        tryPush(items, itemChoice(`${aa} + ${bb} 等于多少？`, opts, nstr(ans)));
      } else if (kind === "clock") {
        const h = rng.int(1, 12);
        tryPush(
          items,
          itemChoice(`分针指着 12，时针指着 ${h}，现在是（    ）。`, [`${h - 1 || 12} 时`, `${h} 时`, `${h} 时半`, "12 时"], `${h} 时`),
        );
      } else if (kind === "compare") {
        const a = rng.int(3, 9);
        const b = rng.int(1, a - 1);
        tryPush(items, itemChoice(`${a} 比 ${b}（    ）。`, ["小", "大", "相等", "不能比"], "大"));
      } else {
        const a = rng.int(2, 5);
        const b = rng.int(2, 5);
        tryPush(items, itemChoice(`${a + b} 是 ${a} 和（    ）合成的。`, [nstr(b), nstr(b + 1), nstr(a), "0"], nstr(b)));
      }
    } else if (grade === 1 && second) {
      const kind = rng.pick(["rmb", "shape", "sub"]);
      if (kind === "rmb") {
        const pay = rng.pick([5, 10]);
        const price = rng.int(1, pay - 1);
        tryPush(
          items,
          itemChoice(`买 ${price} 元的橡皮，付给 ${pay} 元，应找回（    ）。`, rng.shuffle([`${pay - price} 元`, `${price} 元`, `${pay} 元`, "1 元"]), `${pay - price} 元`),
        );
      } else if (kind === "shape") {
        tryPush(items, itemChoice("下列哪个是平面图形？", ["球体", "正方体", "圆柱", "圆"], "圆"));
      } else {
        const { a, b, r } = subMustBorrowOnes(rng, 11, 20);
        const opts = rng.shuffle([nstr(r), nstr(r + 1), nstr(Math.max(0, r - 1)), nstr(a - b + 2)]);
        tryPush(items, itemChoice(`${a} − ${b} =`, opts, nstr(r)));
      }
    } else if (grade === 2) {
      if (!second) {
        const m = rng.int(2, 9);
        tryPush(items, itemChoice(`${m} 米等于（    ）厘米。`, [nstr(m * 10), nstr(m * 100), nstr(m * 1000), "60"], nstr(m * 100)));
      } else {
        const d = rng.int(3, 9);
        const q = rng.int(2, 8);
        const rem = rng.int(1, d - 1);
        tryPush(items, itemChoice("下面哪个算式的结果有余数？", [`${d * q} ÷ ${d}`, `${d * (q + 1)} ÷ ${d}`, `${d * q + rem} ÷ ${d}`, `${d * q} ÷ 1`], `${d * q + rem} ÷ ${d}`));
      }
    } else if (grade === 3) {
      if (!second) {
        const parts = rng.pick([2, 3, 4, 8]);
        tryPush(items, itemChoice(`把一块月饼平均分成 ${parts} 份，取 1 份，用分数表示是（    ）。`, ["1/2", "1/3", `1/${parts}`, "1/8"], `1/${parts}`));
      } else {
        const side = rng.int(4, 9);
        tryPush(items, itemChoice(`一个正方形边长 ${side} 厘米，面积是（    ）。`, [`${side * 2} 平方厘米`, `${side * 4} 平方厘米`, `${side * side} 平方厘米`, `${side * 8} 平方厘米`], `${side * side} 平方厘米`));
      }
    } else if (grade === 4) {
      if (!second) {
        tryPush(items, itemChoice("一个角是 90°，它是（    ）。", ["锐角", "直角", "钝角", "平角"], "直角"));
        tryPush(items, itemChoice("一个角是 60°，它是（    ）。", ["锐角", "直角", "钝角", "平角"], "锐角"));
        tryPush(items, itemChoice("一个角是 120°，它是（    ）。", ["锐角", "直角", "钝角", "平角"], "钝角"));
      } else {
        tryPush(items, itemChoice("三角形内角和是（    ）。", ["90°", "120°", "180°", "360°"], "180°"));
        tryPush(items, itemChoice("小数 0.5 等于（    ）。", ["5", "1/2", "1/5", "50"], "1/2"));
      }
    } else if (grade === 5) {
      if (!second) {
        tryPush(items, itemChoice("抛一枚均匀硬币，正面朝上的可能性是（    ）。", ["一定", "不可能", "一半", "很小"], "一半"));
        tryPush(items, itemChoice("方程 x − 8 = 12 的解是（    ）。", ["4", "12", "20", "8"], "20"));
      } else {
        tryPush(items, itemChoice("2、3、5、7 都是（    ）。", ["合数", "偶数", "质数", "奇数合数"], "质数"));
        tryPush(items, itemChoice("9 是（    ）。", ["质数", "合数", "既不是质数也不是合数", "负数"], "合数"));
      }
    } else if (!second) {
      tryPush(items, itemChoice("圆的周长公式是（    ）。（π 表示圆周率）", ["πr²", "2πr", "πr", "2πr²"], "2πr"));
      tryPush(items, itemChoice("圆的面积公式是（    ）。", ["2πr", "πr²", "πd", "2πr²"], "πr²"));
    } else {
      const a = rng.int(2, 9);
      tryPush(items, itemChoice(`−${a} 与 5 比较，（    ）。`, [`−${a} > 5`, `−${a} = 5`, `−${a} < 5`, "无法比较"], `−${a} < 5`));
      tryPush(items, itemChoice("圆柱体积等于（    ）。", ["底面积×高", "底面积+高", "2×底面积×高", "1/3×底面积×高"], "底面积×高"));
    }
  }
  return items.slice(0, count);
}

function generateCalcs(rng, grade, term, difficulty, count) {
  const items = [];
  const second = includeSecondSemester(term, difficulty);
  let guard = 0;
  while (items.length < count && guard < count * 20) {
    guard += 1;
    if (grade === 1) {
      if (!second) {
        if (difficulty === "hard") {
          const { a, b, r } = addMustCarryOnes(rng, 20);
          tryPush(
            items,
            itemCalc(`${a} + ${b} =`, r, { a, b, op: "+", answer: r }),
          );
        } else {
          const a = rng.int(1, 8);
          const b = rng.int(1, 10 - a);
          tryPush(items, itemCalc(`${a} + ${b} =`, a + b, { a, b, op: "+", answer: a + b }));
        }
      } else if (difficulty === "easy") {
        const pair = twoDigitAdd(rng, "none");
        tryPush(items, itemCalc(`${pair.a} + ${pair.b} =`, pair.r, { a: pair.a, b: pair.b, op: "+", answer: pair.r }));
      } else {
        const pair = subMustBorrowOnes(rng, 11, 20);
        tryPush(items, itemCalc(`${pair.a} − ${pair.b} =`, pair.r, { a: pair.a, b: pair.b, op: "−", answer: pair.r }));
      }
    } else if (grade === 2) {
      if (!second) {
        const pair = difficulty === "easy" ? twoDigitAdd(rng, "none") : twoDigitAdd(rng, "must");
        tryPush(items, itemCalc(`${pair.a} + ${pair.b} =`, pair.r, { a: pair.a, b: pair.b, op: "+", answer: pair.r }));
      } else {
        const a = rng.int(2, 9);
        const b = rng.int(2, 9);
        const c = rng.int(1, 8);
        // 二年级下混合运算：同级从左到右，或含乘加
        if (rng.chance(0.5)) {
          const r = a * b + c;
          tryPush(items, itemCalc(`${a} × ${b} + ${c} =`, r));
        } else {
          const r = a * b - c;
          tryPush(items, itemCalc(`${a} × ${b} − ${c} =`, r));
        }
      }
    } else if (grade === 3) {
      if (!second) {
        const a = rng.int(12, 86);
        const b = rng.int(2, 9);
        tryPush(items, itemCalc(`${a} × ${b} =`, a * b, { a, b, op: "×", answer: a * b }));
      } else {
        const a = rng.int(12, 39);
        const b = rng.int(12, 32);
        tryPush(items, itemCalc(`${a} × ${b} =`, a * b, { a, b, op: "×", answer: a * b }));
      }
    } else if (grade === 4) {
      if (!second) {
        const a = rng.int(102, 486);
        const b = rng.int(12, difficulty === "easy" ? 19 : 34);
        tryPush(items, itemCalc(`${a} × ${b} =`, a * b));
      } else {
        const a = (rng.int(101, 899) / 10).toFixed(1);
        const b = (rng.int(101, 899) / 10).toFixed(1);
        const r = (Number(a) + Number(b)).toFixed(1);
        tryPush(items, itemCalc(`${a} + ${b} =`, r));
      }
    } else if (grade === 5) {
      if (!second) {
        const a = (rng.int(12, 89) / 10).toFixed(1);
        const b = rng.int(2, 9);
        tryPush(items, itemCalc(`${a} × ${b} =`, (Number(a) * b).toFixed(1)));
      } else {
        const den = rng.pick([6, 8, 10, 12]);
        const n1 = rng.int(1, den / 2);
        const n2 = rng.int(1, den / 2);
        const sum = n1 + n2;
        const ans = sum === den ? "1" : `${sum}/${den}`;
        tryPush(items, itemCalc(`${n1}/${den} + ${n2}/${den} =`, ans));
      }
    } else if (!second) {
      const r = rng.int(2, 7);
      const circ = (2 * 3.14 * r).toFixed(2);
      tryPush(items, itemCalc(`半径 ${r} cm 的圆周长（π 取 3.14）=`, circ));
    } else {
      const s = rng.int(4, 12);
      const h = rng.int(3, 10);
      tryPush(items, itemCalc(`底面积 ${s} cm²、高 ${h} cm 的圆柱体积 =`, nstr(s * h) + " cm³"));
    }
  }
  return items.slice(0, count);
}

function generateWords(rng, grade, term, difficulty, count) {
  const items = [];
  const second = includeSecondSemester(term, difficulty);
  const names = ["小明", "小红", "小华", "小芳", "小军"];
  let guard = 0;
  while (items.length < count && guard < count * 20) {
    guard += 1;
    const who = rng.pick(names);
    if (grade === 1 && !second) {
      if (difficulty === "hard") {
        const { a, b, r } = addMustCarryOnes(rng, 20);
        tryPush(
          items,
          itemWord(`${who}有 ${a} 支铅笔，又买来 ${b} 支。一共有多少支？`, r, "支"),
        );
      } else {
        const a = rng.int(1, 7);
        const b = rng.int(1, 10 - a);
        if (rng.chance(0.5)) {
          tryPush(items, itemWord(`${who}有 ${a} 个桃子，又摘了 ${b} 个。一共有多少个？`, a + b, "个"));
        } else {
          const x = a + b;
          tryPush(items, itemWord(`盘子里有 ${x} 块糖，吃了 ${b} 块。还剩多少块？`, a, "块"));
        }
      }
    } else if (grade === 1 && second) {
      const pair = twoDigitAdd(rng, "none");
      const a = pair.a;
      const b = Math.min(pair.b, 20);
      if (rng.chance(0.4)) {
        const yuan = rng.int(2, 9);
        const price = rng.int(1, yuan);
        tryPush(items, itemWord(`${who}带了 ${yuan} 元，买了一支 ${price} 元的铅笔。还剩多少元？`, yuan - price, "元"));
      } else {
        tryPush(items, itemWord(`停车场有 ${a} 辆车，又开来 ${b} 辆。现在有多少辆？`, a + b, "辆"));
      }
    } else if (grade === 2 && !second) {
      const { a, b, r } = mulTable(rng, difficulty === "easy" ? 6 : 9);
      tryPush(items, itemWord(`每行有 ${a} 个座位，有 ${b} 行。一共有多少个座位？`, r, "个"));
    } else if (grade === 2 && second) {
      const { a, b, r } = mulTable(rng, 9);
      tryPush(items, itemWord(`把 ${r} 块糖平均分给 ${a} 个小朋友，每人分到多少块？`, b, "块"));
    } else if (grade === 3 && !second) {
      const l = rng.int(6, 20);
      const w = rng.int(4, l);
      const it = itemWord(`一个长方形长 ${l} 米、宽 ${w} 米，周长是多少米？`, 2 * (l + w), "米");
      it.figure = { type: "rect", length: l, width: w };
      tryPush(items, it);
    } else if (grade === 3 && second) {
      const l = rng.int(6, 16);
      const w = rng.int(4, l);
      const it = itemWord(`一块长方形菜地长 ${l} 米、宽 ${w} 米，面积是多少平方米？`, l * w, "平方米");
      it.figure = { type: "rect", length: l, width: w };
      tryPush(items, it);
    } else if (grade === 4 && !second) {
      const a = rng.int(120, 240);
      const b = rng.int(12, 18);
      tryPush(items, itemWord(`每箱 ${a} 本，${b} 箱一共多少本？`, a * b, "本"));
    } else if (grade === 4 && second) {
      const nums = [rng.int(6, 10), rng.int(6, 10), rng.int(6, 10), rng.int(6, 10)];
      const avg = nums.reduce((s, x) => s + x, 0) / 4;
      tryPush(
        items,
        itemWord(
          `${who}四次口算得分：${nums.join("、")}。平均每次得多少分？`,
          Number.isInteger(avg) ? nstr(avg) : avg.toFixed(2),
          "分",
        ),
      );
    } else if (grade === 5 && !second) {
      const x = rng.int(4, 15);
      const add = rng.int(6, 20);
      tryPush(items, itemWord(`一个数加上 ${add} 等于 ${x + add}，这个数是多少？`, x));
    } else if (grade === 5 && second) {
      const l = rng.int(6, 12);
      const w = rng.int(4, 8);
      const h = rng.int(3, 7);
      tryPush(items, itemWord(`长方体长 ${l} cm、宽 ${w} cm、高 ${h} cm，体积是多少立方厘米？`, l * w * h, "立方厘米"));
    } else if (grade === 6 && !second) {
      const r = rng.int(2, 7);
      const area = (3.14 * r * r).toFixed(2);
      tryPush(items, itemWord(`一个圆的半径是 ${r} 厘米，面积是多少平方厘米？（π 取 3.14）`, area, "平方厘米"));
    } else {
      const p = rng.pick([10, 20, 25, 50]);
      const base = rng.pick([80, 100, 200, 400]);
      tryPush(items, itemWord(`一件衣服原价 ${base} 元，打 ${p}% 的折扣优惠，优惠了多少元？`, (base * p) / 100, "元"));
    }
  }
  return items.slice(0, count);
}

function generateShapes(rng, grade, term, difficulty) {
  const second = includeSecondSemester(term, difficulty);
  const items = [];
  if (grade === 1) {
    items.push({
      kind: "shape",
      prompt: "看图，写出各立体图形的名称。",
      figure: "solids",
      answer: "长方体、正方体、球、圆柱",
      blanks: ["①（        ）", "②（        ）", "③（        ）", "④（        ）"],
    });
    items.push({
      kind: "shape",
      prompt: "看图，写出各平面图形的名称。",
      figure: "planes",
      answer: "圆、正方形、三角形、长方形",
      blanks: ["①（        ）", "②（        ）", "③（        ）", "④（        ）"],
    });
  } else if (grade === 2 && !second) {
    items.push({
      kind: "shape",
      prompt: "看图，在直角下面打「√」，在锐角、钝角下面写出名称。",
      figure: "angles",
      answer: "直角、锐角、钝角",
      blanks: ["①（        ）", "②（        ）", "③（        ）"],
    });
    items.push({
      kind: "shape",
      prompt: "看图，写出各立体图形的名称。",
      figure: "solids",
      answer: "长方体、正方体、球、圆柱",
      blanks: ["①（        ）", "②（        ）", "③（        ）", "④（        ）"],
    });
  }
  void rng;
  void difficulty;
  return items;
}

function section(title, score, items, layout) {
  return { title, score, items, layout: layout || "list" };
}

export function generateMathPaper(ctx) {
  const { rng, grade, term, difficulty, structure } = ctx;
  const sections = [];
  const c = paperCounts(structure, grade);
  const oralN = c.oral;
  const fillN = c.fill;
  const choiceN = c.choice;
  const calcN = c.calc;
  const wordN = c.word;
  const useShape = c.shape > 0;

  if (oralN > 0) {
    sections.push(section("一、口算（直接写得数）", oralN, generateOral(rng, grade, term, difficulty, oralN), "grid"));
  }
  if (fillN > 0) {
    const n = sections.length;
    sections.push(
      section(`${"一二三四五六"[n]}、填空`, fillN * 2, generateFills(rng, grade, term, difficulty, fillN)),
    );
  }
  if (choiceN > 0) {
    const n = sections.length;
    sections.push(
      section(`${"一二三四五六"[n]}、选择（把正确答案的序号填在括号里）`, choiceN * 2, generateChoices(rng, grade, term, difficulty, choiceN)),
    );
  }
  if (calcN > 0) {
    const n = sections.length;
    sections.push(
      section(
        `${"一二三四五六"[n]}、${grade <= 4 ? "计算（能用竖式的请列竖式）" : "计算（写出过程）"}`,
        calcN * 4,
        generateCalcs(rng, grade, term, difficulty, calcN),
        "calc",
      ),
    );
  }
  if (useShape) {
    const shapes = generateShapes(rng, grade, term, difficulty);
    if (shapes.length) {
      const n = sections.length;
      sections.push(section(`${"一二三四五六"[n]}、认识图形`, 6, shapes));
    }
  }
  if (wordN > 0) {
    const n = sections.length;
    sections.push(
      section(`${"一二三四五六"[n]}、解决问题（列式并解答）`, wordN * 5, generateWords(rng, grade, term, difficulty, wordN)),
    );
  }

  return {
    subject: "math",
    units: unitsFor(grade, term),
    sections,
  };
}
