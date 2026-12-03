import { getCategories, getSupplyById, registerSupply, modifySupply, borrowSupply } from "./api.js";
import { createPayload, readSupplyId } from "./form-data.js";
import { InputError, attachValidationFeedback, clearInputErrors, showInputError } from "./validation.js";

const form = /** @type {HTMLFormElement} */ (document.getElementById("supply-form"));
const operation = form.dataset.operation;
const fields = /** @type {HTMLFieldSetElement} */ (document.getElementById("form-fields"));
const submit = /** @type {HTMLButtonElement} */ (document.getElementById("submit-button"));
const status = document.getElementById("form-status");
const errorMessage = document.getElementById("form-error");
const successMessage = document.getElementById("form-success");
const retry = document.getElementById("load-retry");
attachValidationFeedback(form, errorMessage);
let supplyID;
/** @type {import("./contracts").Supply} */
let selectedSupply;
let ready = false;
let submitting = false;
let completed = false;

const dateFormatter = new Intl.DateTimeFormat("ja-JP", {
  timeZone: "Asia/Tokyo", year: "numeric", month: "2-digit", day: "2-digit",
  hour: "2-digit", minute: "2-digit", hourCycle: "h23",
});

function updateControls() {
  fields.disabled = !ready || submitting || completed;
  submit.disabled = fields.disabled;
  if (operation === "register") {
    const newCategory = /** @type {RadioNodeList} */ (form.elements.namedItem("categoryMode")).value === "new";
    const category = /** @type {HTMLSelectElement} */ (document.getElementById("category"));
    const newName = /** @type {HTMLInputElement} */ (document.getElementById("new-category"));
    category.disabled = newCategory;
    category.required = !newCategory;
    newName.disabled = !newCategory;
    newName.required = newCategory;
  }
}

function showError(error) {
  if (error instanceof InputError || error.status === 400 || error.code === "CATEGORY_ALREADY_EXISTS") {
    showInputError(form, errorMessage, error);
    return;
  }
  const warning = error.uncertain ? " 処理が完了している可能性があります。一覧で結果を確認してから再操作してください。" : "";
  errorMessage.textContent = error.message + warning;
  errorMessage.hidden = false;
}

/** @param {import("./contracts").Category[]} categories @param {string|number} [selectedId] */
function fillCategories(categories, selectedId = "") {
  const select = /** @type {HTMLSelectElement} */ (document.getElementById("category"));
  const options = [new Option("選択してください", "", true, true)];
  options[0].disabled = true;
  for (const category of categories) {
    options.push(new Option(category.categoryName, String(category.categoryId)));
  }
  select.replaceChildren(...options);
  select.value = String(selectedId);
}

function fillBorrowSummary(supply) {
  document.getElementById("target-name").textContent = supply.supplyName;
  document.getElementById("target-id").textContent = supply.supplyId;
  document.getElementById("target-category").textContent = supply.categoryName;
  const summaryStatus = document.getElementById("target-status");
  summaryStatus.className = "status status-available";
  summaryStatus.textContent = "在庫あり";
  if (supply.status === "ON_LOAN") {
    summaryStatus.className = supply.overdue ? "status status-overdue" : "status status-on-loan";
    summaryStatus.textContent = supply.overdue ? "期限切れ" : "貸出中";
  }
}

async function loadPage() {
  ready = false;
  updateControls();
  errorMessage.hidden = true;
  retry.hidden = true;
  status.textContent = "情報を読み込んでいます…";
  try {
    if (operation === "register") {
      const selectedCategory = /** @type {HTMLSelectElement} */ (document.getElementById("category")).value;
      fillCategories(await getCategories(), selectedCategory);
    } else {
      supplyID = readSupplyId(location.search);
      if (operation === "edit") {
        const results = await Promise.all([getCategories(), getSupplyById(supplyID)]);
        selectedSupply = results[1];
        fillCategories(results[0], selectedSupply.categoryID);
        /** @type {HTMLInputElement} */ (document.getElementById("supply-id")).value = String(supplyID);
        /** @type {HTMLInputElement} */ (document.getElementById("supply-name")).value = selectedSupply.supplyName;
      } else {
        selectedSupply = await getSupplyById(supplyID);
        fillBorrowSummary(selectedSupply);
        if (selectedSupply.status !== "AVAILABLE") {
          throw new Error("この備品は貸出中です。一覧で最新の状況を確認してください。");
        }
      }
    }
    ready = true;
    status.textContent = "";
  } catch (error) {
    status.textContent = "情報を取得できませんでした。";
    showError(error);
    retry.hidden = false;
  } finally {
    updateControls();
  }
}

function showSuccess(result) {
  if (operation === "register") {
    successMessage.textContent = `備品を登録しました（備品ID：${result.supplyID}）。`;
    document.getElementById("register-another").hidden = false;
  } else if (operation === "edit") {
    /** @type {HTMLInputElement} */ (document.getElementById("supply-id")).value = String(result.supplyID);
    /** @type {HTMLInputElement} */ (document.getElementById("supply-name")).value = result.supplyName;
    /** @type {HTMLSelectElement} */ (document.getElementById("category")).value = String(result.categoryID);
    successMessage.textContent = `備品情報を更新しました（備品ID：${result.supplyID}）。`;
  } else {
    successMessage.textContent = "貸出が確定しました。一覧に戻ると最新の貸出状況を確認できます。";
    document.getElementById("loan-id").textContent = result.loanID;
    for (const item of [["borrow-start", result.borrowStartDate], ["borrow-due", result.expectedReturnDate]]) {
      const time = /** @type {HTMLTimeElement} */ (document.getElementById(item[0]));
      time.dateTime = item[1];
      time.textContent = dateFormatter.format(new Date(item[1]));
    }
    document.getElementById("loan-result").hidden = false;
    fillBorrowSummary({ ...selectedSupply, status: "ON_LOAN", overdue: false });
  }
  successMessage.hidden = false;
}

form.addEventListener("submit", async function (event) {
  event.preventDefault();
  if (!ready || submitting || completed || !form.reportValidity()) { return; }
  clearInputErrors(form);
  let payload;
  try {
    // 無効化する前に入力値を読み、対象IDはURLから取得した値に固定する。
    payload = createPayload(operation, new FormData(form), supplyID);
  } catch (error) {
    showInputError(form, errorMessage, error);
    return;
  }
  submitting = true;
  errorMessage.hidden = true;
  status.textContent = "送信しています…";
  updateControls();
  try {
    const actions = { register: registerSupply, edit: modifySupply, borrow: borrowSupply };
    const result = await actions[operation](payload);
    completed = true;
    showSuccess(result);
    status.textContent = "";
  } catch (error) {
    status.textContent = "送信を完了できませんでした。";
    showError(error);
    if (operation === "register" && error.code === "CATEGORY_ALREADY_EXISTS") {
      const selectedCategory = /** @type {HTMLSelectElement} */ (document.getElementById("category")).value;
      status.textContent = "カテゴリ一覧を更新しています…";
      try {
        fillCategories(await getCategories(), selectedCategory);
      } catch (categoryError) {
        errorMessage.textContent += ` カテゴリ一覧を更新できませんでした。${categoryError.message} 情報を再取得してください。`;
        retry.hidden = false;
      } finally {
        status.textContent = "送信を完了できませんでした。";
      }
    }
    if (error.status === 404 || (operation === "borrow" && error.code === "SUPPLY_ALREADY_ON_LOAN")) {
      ready = false;
      retry.hidden = false;
      if (operation === "borrow" && error.code === "SUPPLY_ALREADY_ON_LOAN") {
        fillBorrowSummary({ ...selectedSupply, status: "ON_LOAN", overdue: false });
      }
    }
  } finally {
    submitting = false;
    updateControls();
  }
});

if (operation === "register") {
  for (const radio of form.querySelectorAll('input[name="categoryMode"]')) {
    radio.addEventListener("change", updateControls);
  }
}
retry.addEventListener("click", loadPage);
window.addEventListener("pageshow", function (event) {
  if (event.persisted && !submitting) {
    loadPage();
  }
});
loadPage();
