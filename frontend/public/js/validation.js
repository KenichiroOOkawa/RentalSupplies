// JavaのString.isBlank/stripと同じ空白集合。保存値の正規化はAPIに任せる。
const javaWhitespace = "\\u0009-\\u000d\\u001c-\\u0020\\u1680\\u2000-\\u2006\\u2008-\\u200a\\u2028\\u2029\\u205f\\u3000";
const blank = new RegExp(`^[${javaWhitespace}]*$`, "u");
const borrowerBlank = new RegExp(`^[${javaWhitespace}\\p{Z}]*$`, "u");
const edgeWhitespace = new RegExp(`^[${javaWhitespace}]+|[${javaWhitespace}]+$`, "gu");

export class InputError extends Error {
  constructor(message, field) { super(message); this.name = "InputError"; this.field = field; }
}

export function requireText(value, label, field, borrower = false) {
  if (typeof value !== "string" || (borrower ? borrowerBlank : blank).test(value)) {
    throw new InputError(`${label}を入力してください。空白だけでは登録できません。`, field);
  }
  return value;
}

function strip(value) { return String(value ?? "").replace(edgeWhitespace, ""); }

function optionalInteger(value, label, field) {
  if (value === undefined || value === null || value === "") { return; }
  const text = String(value);
  const number = Number(text);
  if (!/^[+-]?\d+$/.test(text) || !Number.isInteger(number) || number < -2147483648 || number > 2147483647) {
    throw new InputError(`${label}は32ビット整数で指定してください。`, field);
  }
}

export function validateSupplySearch(conditions) {
  const match = strip(conditions.nameMatch);
  if (!["", "partial", "exact"].includes(match)) {
    throw new InputError("一致方法は部分一致または完全一致を選択してください。", "nameMatch");
  }
  optionalInteger(conditions.categoryID, "カテゴリID", "categoryID");
}

function date(value, label, field) {
  const text = strip(value);
  if (text === "") { return null; }
  const parts = /^(\d{4})-(\d{2})-(\d{2})$/.exec(text);
  if (parts) {
    const year = Number(parts[1]), month = Number(parts[2]), day = Number(parts[3]);
    const leap = year % 4 === 0 && (year % 100 !== 0 || year % 400 === 0);
    const days = [31, leap ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31];
    if (month >= 1 && month <= 12 && day >= 1 && day <= days[month - 1]) { return text; }
  }
  throw new InputError(`${label}はYYYY-MM-DD形式の実在する日付を入力してください。`, field);
}

export function validateHistoryFilters(conditions) {
  optionalInteger(conditions.supplyID, "備品ID", "supplyID");
  if (!["", "ON_LOAN", "OVERDUE", "RETURNED", "UNRETURNED"].includes(strip(conditions.status))) {
    throw new InputError("貸出状況を選択し直してください。", "status");
  }
  for (const [from, to, label] of [["borrowedFrom", "borrowedTo", "貸出日"], ["returnedFrom", "returnedTo", "返却日"]]) {
    const start = date(conditions[from], `${label}の開始日`, from);
    const end = date(conditions[to], `${label}の終了日`, to);
    if (start !== null && end !== null && start > end) {
      throw new InputError(`${label}の開始日は終了日以前を入力してください。`, from);
    }
  }
}

export function clearInputErrors(form) {
  for (const field of form.querySelectorAll('[aria-invalid="true"]')) { field.removeAttribute("aria-invalid"); }
}

export function showInputError(form, errorElement, error) {
  clearInputErrors(form);
  errorElement.textContent = `${error.message} 入力内容を確認し、再度入力してください。`;
  errorElement.hidden = false;
  const field = error.field ? form.elements.namedItem(error.field) : null;
  if (field && typeof field.focus === "function") { field.setAttribute("aria-invalid", "true"); field.focus(); }
}

export function attachValidationFeedback(form, errorElement) {
  form.addEventListener("invalid", function (event) {
    const field = event.target;
    const label = field.labels?.[0]?.textContent.trim() || field.getAttribute("aria-label") || "入力項目";
    errorElement.textContent = `${label}：${field.validationMessage} 入力内容を確認し、再度入力してください。`;
    errorElement.hidden = false;
    field.setAttribute("aria-invalid", "true");
  }, true);
  form.addEventListener("input", function (event) { event.target.removeAttribute("aria-invalid"); });
  form.addEventListener("change", function (event) { event.target.removeAttribute("aria-invalid"); });
}
