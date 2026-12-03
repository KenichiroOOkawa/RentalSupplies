import { searchHistory } from "./api.js";
import { attachValidationFeedback, clearInputErrors, showInputError, validateHistoryFilters } from "./validation.js";

const form = /** @type {HTMLFormElement} */ (document.getElementById("history-form"));
const criteriaFields = /** @type {HTMLFieldSetElement} */ (document.getElementById("history-criteria"));
const search = /** @type {HTMLButtonElement} */ (document.getElementById("history-search"));
const clear = /** @type {HTMLButtonElement} */ (document.getElementById("history-clear"));
const retry = /** @type {HTMLButtonElement} */ (document.getElementById("history-retry"));
const previous = /** @type {HTMLButtonElement} */ (document.getElementById("previous-page"));
const next = /** @type {HTMLButtonElement} */ (document.getElementById("next-page"));
const pageNumber = document.getElementById("history-page");
const count = document.getElementById("history-count");
const message = document.getElementById("history-message");
const errorMessage = document.getElementById("history-error");
const rows = document.getElementById("history-rows");
attachValidationFeedback(form, errorMessage);
let loading = false;
let failed = false;
let currentPage = 1;
let hasNext = false;
let appliedConditions = Object.freeze({});
let lastAttempt = { conditions: appliedConditions, page: 1 };

const dateFormatter = new Intl.DateTimeFormat("ja-JP", {
  timeZone: "Asia/Tokyo", year: "numeric", month: "2-digit", day: "2-digit",
  hour: "2-digit", minute: "2-digit", hourCycle: "h23",
});

function updateControls() {
  criteriaFields.disabled = loading;
  search.disabled = loading;
  clear.disabled = loading;
  previous.disabled = loading || failed || currentPage <= 1;
  next.disabled = loading || failed || !hasNext;
  retry.hidden = !failed || loading;
  pageNumber.textContent = loading ? "取得中" : failed ? "-" : String(currentPage);
}

function showTableMessage(text) {
  const row = document.createElement("tr");
  const cell = document.createElement("td");
  cell.colSpan = 6;
  cell.className = "empty-result";
  cell.textContent = text;
  row.append(cell);
  rows.replaceChildren(row);
}

function cell(text, className = "") {
  const element = document.createElement("td");
  element.textContent = String(text);
  element.className = className;
  return element;
}

/** @param {import("./contracts").HistoryItem[]} items */
function renderHistory(items) {
  const labels = { ON_LOAN: "貸出中", OVERDUE: "期限切れ", RETURNED: "返却済み" };
  const classes = { ON_LOAN: "status-on-loan", OVERDUE: "status-overdue", RETURNED: "status-returned" };
  const fragment = document.createDocumentFragment();
  for (const item of items) {
    const row = document.createElement("tr");
    const status = document.createElement("span");
    status.className = `status ${classes[item.status] || ""}`;
    status.textContent = labels[item.status] || item.status;
    const statusCell = document.createElement("td");
    statusCell.append(status);
    row.append(
      cell(item.supplyName), cell(item.supplyId), cell(item.borrowerName),
      cell(dateFormatter.format(new Date(item.borrow_at)), "date"), statusCell,
      cell(item.return_at === null ? "-" : dateFormatter.format(new Date(item.return_at)), "date"),
    );
    fragment.append(row);
  }
  rows.replaceChildren(fragment);
}

async function loadHistory(conditions, page) {
  if (loading) { return; }
  loading = true;
  failed = false;
  lastAttempt = { conditions: Object.freeze({ ...conditions }), page };
  updateControls();
  rows.setAttribute("aria-busy", "true");
  errorMessage.hidden = true;
  count.textContent = "取得中";
  message.textContent = "履歴を読み込んでいます…";
  showTableMessage("読み込み中…");
  try {
    const result = await searchHistory(lastAttempt.conditions, page);
    renderHistory(result.items);
    appliedConditions = lastAttempt.conditions;
    currentPage = page;
    hasNext = result.hasNext;
    count.textContent = `このページ${result.items.length}件`;
    message.textContent = `${page}ページ目に${result.items.length}件の履歴を表示しています。`;
    if (result.items.length === 0) {
      showTableMessage("該当する履歴はありません。");
    }
  } catch (error) {
    failed = true;
    count.textContent = "取得失敗";
    message.textContent = "";
    if (error.status === 400) {
      showInputError(form, errorMessage, error);
    } else {
      errorMessage.textContent = `履歴を取得できませんでした。${error.message}`;
      errorMessage.hidden = false;
    }
    showTableMessage("履歴を取得できませんでした。再取得または検索をお試しください。");
  } finally {
    loading = false;
    rows.setAttribute("aria-busy", "false");
    updateControls();
  }
}

form.addEventListener("submit", function (event) {
  event.preventDefault();
  if (loading || !form.reportValidity()) { return; }
  const conditions = Object.fromEntries(new FormData(form));
  clearInputErrors(form);
  try { validateHistoryFilters(conditions); }
  catch (error) { showInputError(form, errorMessage, error); return; }
  loadHistory(conditions, 1);
});
clear.addEventListener("click", function () {
  if (loading) { return; }
  form.reset();
  clearInputErrors(form);
  loadHistory({}, 1);
});
previous.addEventListener("click", function () {
  if (!loading && !failed && currentPage > 1) { loadHistory(appliedConditions, currentPage - 1); }
});
next.addEventListener("click", function () {
  if (!loading && !failed && hasNext) { loadHistory(appliedConditions, currentPage + 1); }
});
retry.addEventListener("click", function () { loadHistory(lastAttempt.conditions, lastAttempt.page); });
window.addEventListener("pageshow", function (event) {
  if (event.persisted) { loadHistory(lastAttempt.conditions, lastAttempt.page); }
});
loadHistory({}, 1);
