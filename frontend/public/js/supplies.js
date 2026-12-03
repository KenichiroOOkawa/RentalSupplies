import { getCategories, searchSupplies, returnLoan } from "./api.js";
import { attachValidationFeedback, clearInputErrors, showInputError, validateSupplySearch } from "./validation.js";

const form = /** @type {HTMLFormElement} */ (document.getElementById("search-form"));
const categorySelect = /** @type {HTMLSelectElement} */ (document.getElementById("category"));
const categoryMessage = document.getElementById("category-message");
const categoryError = document.getElementById("category-error");
const categoryRetry = document.getElementById("retry-categories");
const searchButton = /** @type {HTMLButtonElement} */ (document.getElementById("search-button"));
const clearButton = /** @type {HTMLButtonElement} */ (document.getElementById("clear-search"));
const tableBody = document.getElementById("supply-rows");
const listMessage = document.getElementById("list-message");
const listError = document.getElementById("list-error");
const resultCount = document.getElementById("result-count");
let latestSearch = 0;
let listLoading = false;
let returning = false;
let appliedConditions;
const returnStatus = document.getElementById("return-status");
const returnError = document.getElementById("return-error");
const returnSuccess = document.getElementById("return-success");
attachValidationFeedback(form, listError);

const dateFormatter = new Intl.DateTimeFormat("ja-JP", {
  timeZone: "Asia/Tokyo",
  year: "numeric", month: "2-digit", day: "2-digit",
  hour: "2-digit", minute: "2-digit", hourCycle: "h23",
});

async function loadCategories() {
  const selectedId = categorySelect.value;
  categorySelect.disabled = true;
  categoryMessage.hidden = false;
  categoryMessage.textContent = "カテゴリを読み込んでいます…";
  categoryError.hidden = true;
  categoryRetry.hidden = true;
  try {
    const categories = await getCategories();
    const options = [new Option("すべて", "")];
    for (const category of categories) {
      options.push(new Option(category.categoryName, String(category.categoryId)));
    }
    categorySelect.replaceChildren(...options);
    categorySelect.value = options.some(function (option) { return option.value === selectedId; }) ? selectedId : "";
    categorySelect.disabled = false;
    categoryMessage.textContent = "";
    categoryMessage.hidden = true;
  } catch (error) {
    categoryMessage.textContent = "";
    categoryMessage.hidden = true;
    categoryError.textContent = `カテゴリを取得できませんでした。${error.message} 備品名のみの検索は利用できます。`;
    categoryError.hidden = false;
    categoryRetry.hidden = false;
  }
}

function showTableMessage(message) {
  const row = document.createElement("tr");
  const cell = document.createElement("td");
  cell.colSpan = 6;
  cell.className = "empty-result";
  cell.textContent = message;
  row.append(cell);
  tableBody.replaceChildren(row);
}

function createCell(value, className = "") {
  const cell = document.createElement("td");
  cell.textContent = String(value);
  cell.className = className;
  return cell;
}

function updateControls() {
  searchButton.disabled = listLoading || returning;
  clearButton.disabled = listLoading || returning;
  for (const button of /** @type {NodeListOf<HTMLButtonElement>} */ (tableBody.querySelectorAll("button[data-return-loan-id]"))) {
    button.disabled = listLoading || returning;
  }
}

/** @param {import("./contracts").Supply} supply */
async function handleReturn(supply) {
  if (returning || listLoading) { return; }
  // 表示時の貸出IDを使う。再取得した別の貸出IDへ返却要求を置き換えない。
  const loanID = supply.activeLoanId;
  returning = true;
  returnError.hidden = true;
  returnSuccess.hidden = true;
  returnStatus.textContent = "返却しています…";
  updateControls();
  try {
    const result = await returnLoan(loanID);
    returnSuccess.textContent = `${supply.supplyName}を返却しました（貸出ID：${result.loanID}、返却日時：${dateFormatter.format(new Date(result.returnDate))}）。`;
    returnSuccess.hidden = false;
  } catch (error) {
    const warning = error.uncertain ? " 返却済みの可能性があります。一覧を確認してから再操作してください。" : "";
    const correction = error.status === 400 ? " 一覧を再読み込みし、対象を選び直してください。" : "";
    returnError.textContent = `${supply.supplyName}を返却できませんでした。${error.message}${warning}${correction}`;
    returnError.hidden = false;
  } finally {
    returnStatus.textContent = "一覧を更新しています…";
    // 成功・返却済み・不存在・通信失敗でも、読み直すのは一覧のみ。返却は自動再送しない。
    await loadSupplies(appliedConditions);
    returning = false;
    returnStatus.textContent = "";
    updateControls();
  }
}

/** @param {import("./contracts").Supply} supply */
function createActions(supply) {
  const cell = document.createElement("td");
  cell.className = "actions";
  const available = supply.status === "AVAILABLE";
  const borrow = document.createElement(available ? "a" : "button");
  borrow.className = "button button-small";
  borrow.textContent = "貸出申請";
  if (available) {
    /** @type {HTMLAnchorElement} */ (borrow).href = `borrow.html?supplyID=${supply.supplyId}`;
  } else {
    borrow.type = "button";
    /** @type {HTMLButtonElement} */ (borrow).disabled = true;
  }
  const returnButton = document.createElement("button");
  returnButton.type = "button";
  returnButton.className = "button button-small";
  returnButton.textContent = "返却";
  returnButton.disabled = available;
  if (!available && Number.isInteger(supply.activeLoanId) && supply.activeLoanId > 0) {
    returnButton.dataset.returnLoanId = String(supply.activeLoanId);
    returnButton.addEventListener("click", function () { handleReturn(supply); });
  } else {
    returnButton.disabled = true;
  }
  const edit = document.createElement("a");
  edit.href = `edit.html?supplyID=${supply.supplyId}`;
  edit.textContent = "編集";
  cell.append(borrow, returnButton, edit);
  return cell;
}

/** @param {import("./contracts").Supply[]} supplies */
function renderSupplies(supplies) {
  const fragment = document.createDocumentFragment();
  for (const supply of supplies) {
    const row = document.createElement("tr");
    const status = document.createElement("span");
    status.className = "status status-available";
    status.textContent = "在庫あり";
    if (supply.status === "ON_LOAN") {
      status.className = supply.overdue ? "status status-overdue" : "status status-on-loan";
      status.textContent = supply.overdue ? "期限切れ" : "貸出中";
    }
    const statusCell = document.createElement("td");
    statusCell.append(status);
    const dueDate = supply.dueAt === null ? "-" : dateFormatter.format(new Date(supply.dueAt));
    row.append(
      createCell(supply.supplyName),
      createCell(supply.supplyId),
      createCell(supply.categoryName),
      statusCell,
      createCell(dueDate, supply.overdue ? "date overdue-date" : "date"),
      createActions(supply),
    );
    fragment.append(row);
  }
  tableBody.replaceChildren(fragment);
}

async function loadSupplies(conditions) {
  const searchId = ++latestSearch;
  listLoading = true;
  updateControls();
  tableBody.setAttribute("aria-busy", "true");
  resultCount.textContent = "取得中";
  listMessage.textContent = "備品一覧を読み込んでいます…";
  listError.hidden = true;
  showTableMessage("読み込み中…");
  try {
    const supplies = await searchSupplies(conditions);
    if (searchId !== latestSearch) { return; }
    renderSupplies(supplies);
    appliedConditions = conditions === undefined ? undefined : { ...conditions };
    resultCount.textContent = `${supplies.length}件`;
    listMessage.textContent = `${supplies.length}件の備品を表示しています。`;
    if (supplies.length === 0) {
      showTableMessage("該当する備品はありません。");
    }
  } catch (error) {
    if (searchId !== latestSearch) { return; }
    resultCount.textContent = "取得失敗";
    listMessage.textContent = "";
    if (error.status === 400) {
      showInputError(form, listError, error);
    } else {
      listError.textContent = `備品一覧を取得できませんでした。${error.message}`;
      listError.hidden = false;
    }
    showTableMessage("備品一覧を取得できませんでした。検索ボタンから再度お試しください。");
  } finally {
    if (searchId === latestSearch) {
      listLoading = false;
      updateControls();
      tableBody.setAttribute("aria-busy", "false");
    }
  }
}

form.addEventListener("submit", function (event) {
  event.preventDefault();
  if (returning) { return; }
  const conditions = {
    nameMatch: /** @type {HTMLSelectElement} */ (document.getElementById("name-match")).value,
    supplyName: /** @type {HTMLInputElement} */ (document.getElementById("supply-name")).value,
    categoryID: categorySelect.value,
  };
  clearInputErrors(form);
  try { validateSupplySearch(conditions); }
  catch (error) { showInputError(form, listError, error); return; }
  loadSupplies(conditions);
});
clearButton.addEventListener("click", function () {
  if (returning) { return; }
  form.reset();
  clearInputErrors(form);
  loadSupplies();
});
categoryRetry.addEventListener("click", loadCategories);

window.addEventListener("pageshow", function (event) {
  if (event.persisted) {
    const conditions = {
      nameMatch: /** @type {HTMLSelectElement} */ (document.getElementById("name-match")).value,
      supplyName: /** @type {HTMLInputElement} */ (document.getElementById("supply-name")).value,
      categoryID: categorySelect.value,
    };
    loadCategories();
    loadSupplies(conditions);
  }
});

loadCategories();
loadSupplies();
