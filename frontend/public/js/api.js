import { API_BASE_URL } from "./config.js";

/** @param {import("./contracts").SupplyFilters} [conditions] */
export function buildSearchUrl(conditions = {}) {
  const url = new URL("/searchSupply", API_BASE_URL);
  for (const name of ["nameMatch", "supplyName", "categoryID"]) {
    const value = conditions[name];
    if (value !== undefined && value !== null && value !== "") {
      url.searchParams.set(name, String(value));
    }
  }
  return url;
}

export class ApiError extends Error {
  constructor(message, { status = 0, code = "", uncertain = false } = {}) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.code = code;
    this.uncertain = uncertain;
  }
}

async function requestJson(url, method = "GET", payload) {
  const controller = new AbortController();
  const timeout = setTimeout(function () { controller.abort(); }, 10000);
  const writing = method !== "GET";
  try {
    /** @type {RequestInit} */
    const options = {
      method,
      headers: { Accept: "application/json" },
      credentials: "omit",
      signal: controller.signal,
    };
    if (payload !== undefined) {
      options.headers["Content-Type"] = "application/json";
      options.body = JSON.stringify(payload);
    }
    const response = await fetch(url, options);
    let body;
    try {
      body = await response.json();
    } catch {
      throw new ApiError("APIから正しいJSON形式の応答を取得できませんでした。", { status: response.status, uncertain: writing });
    }
    if (!response.ok) {
      throw new ApiError(body?.message || `処理に失敗しました（HTTP ${response.status}）。`, {
        status: response.status, code: body?.code || "", uncertain: writing && response.status >= 500,
      });
    }
    return body;
  } catch (error) {
    if (error.name === "AbortError") {
      throw new ApiError("通信がタイムアウトしました。時間をおいて再度お試しください。", { uncertain: writing });
    }
    if (error instanceof TypeError) {
      throw new ApiError("通信に失敗しました。APIの起動状態と接続設定を確認してください。", { uncertain: writing });
    }
    throw error;
  } finally {
    clearTimeout(timeout);
  }
}

async function getArray(url) {
  const body = await requestJson(url);
  if (!Array.isArray(body)) {
    throw new ApiError("APIの応答形式が正しくありません。");
  }
  return body;
}

/** @returns {Promise<import("./contracts").Category[]>} */
export function getCategories() {
  return getArray(new URL("/api/categories", API_BASE_URL));
}

/** @param {import("./contracts").SupplyFilters} [conditions] @returns {Promise<import("./contracts").Supply[]>} */
export function searchSupplies(conditions) {
  return getArray(buildSearchUrl(conditions));
}

/** @param {number} supplyID @returns {Promise<import("./contracts").Supply>} */
export async function getSupplyById(supplyID) {
  const supplies = await searchSupplies();
  const supply = supplies.find(function (item) { return item.supplyId === supplyID; });
  if (!supply) {
    throw new ApiError("指定した備品が見つかりません。一覧から対象を選び直してください。", { status: 404, code: "SUPPLY_NOT_FOUND" });
  }
  return supply;
}

/** @returns {Promise<import("./contracts").RegisterResult>} */
export function registerSupply(payload) {
  return requestJson(new URL("/registSupply", API_BASE_URL), "POST", payload);
}

/** @returns {Promise<import("./contracts").ModifyResult>} */
export function modifySupply(payload) {
  return requestJson(new URL("/modifySupply", API_BASE_URL), "PUT", payload);
}

/** @returns {Promise<import("./contracts").BorrowResult>} */
export function borrowSupply(payload) {
  return requestJson(new URL("/borrowSupply", API_BASE_URL), "POST", payload);
}

/** @param {number} loanID @returns {Promise<import("./contracts").ReturnResult>} */
export function returnLoan(loanID) {
  if (!Number.isInteger(loanID) || loanID < 1 || loanID > 2147483647) {
    throw new ApiError("有効な貸出IDを指定してください。", { status: 400, code: "BAD_REQUEST" });
  }
  return requestJson(new URL(`/api/loans/${loanID}/return`, API_BASE_URL), "PUT");
}

/** @param {import("./contracts").HistoryFilters} [conditions] @param {number} [page] */
export function buildHistoryUrl(conditions = {}, page = 1) {
  if (!Number.isInteger(page) || page < 1 || page > 2147483647) {
    throw new ApiError("ページ番号は1以上の整数を指定してください。", { status: 400, code: "BAD_REQUEST" });
  }
  const url = new URL("/rentalLog", API_BASE_URL);
  for (const name of ["supplyID", "supplyName", "borrowerName", "borrowedFrom", "borrowedTo", "returnedFrom", "returnedTo", "status"]) {
    const value = conditions[name];
    if (value !== undefined && value !== null && value !== "") {
      url.searchParams.set(name, String(value));
    }
  }
  url.searchParams.set("page", String(page));
  return url;
}

/** @param {import("./contracts").HistoryFilters} [conditions] @param {number} [page] @returns {Promise<import("./contracts").HistoryResult>} */
export async function searchHistory(conditions, page) {
  const body = await requestJson(buildHistoryUrl(conditions, page));
  if (!body || !Array.isArray(body.items) || typeof body.hasNext !== "boolean") {
    throw new ApiError("履歴APIの応答形式が正しくありません。");
  }
  return body;
}
