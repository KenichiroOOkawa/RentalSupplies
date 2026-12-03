import test from "node:test";
import assert from "node:assert/strict";
import { returnLoan, buildHistoryUrl, searchHistory } from "../public/js/api.js";

test("返却は貸出IDをURLに入れ、本文とJSONヘッダーを付けない", async function (context) {
  context.mock.method(globalThis, "fetch", async function (url, options) {
    assert.equal(url.href, "http://localhost:8080/api/loans/203/return");
    assert.equal(options.method, "PUT");
    assert.equal(options.body, undefined);
    assert.equal(options.headers["Content-Type"], undefined);
    assert.equal(options.credentials, "omit");
    return Response.json({ loanID: 203, returnDate: "2026-11-23T10:00:00+09:00" });
  });
  assert.equal((await returnLoan(203)).loanID, 203);
});

test("不正な貸出IDは返却要求を送る前に拒否する", function (context) {
  const mock = context.mock.method(globalThis, "fetch");
  for (const id of [null, 0, -1, 1.5, "203", 2147483648, "1/return"]) {
    assert.throws(function () { returnLoan(id); }, { code: "BAD_REQUEST" });
  }
  assert.equal(mock.mock.callCount(), 0);
});

for (const scenario of [{ status: 409, code: "LOAN_ALREADY_RETURNED" }, { status: 404, code: "LOAN_NOT_FOUND" }]) {
  test("返却エラー" + scenario.status + "のコードを維持し再送しない", async function (context) {
    const mock = context.mock.method(globalThis, "fetch", async function () {
      return Response.json({ code: scenario.code, message: "対象の貸出を返却できません" }, { status: scenario.status });
    });
    await assert.rejects(returnLoan(203), { status: scenario.status, code: scenario.code, uncertain: false });
    assert.equal(mock.mock.callCount(), 1);
  });
}

test("返却の接続不能は結果不明として扱い自動再送しない", async function (context) {
  const mock = context.mock.method(globalThis, "fetch", async function () { throw new TypeError("offline"); });
  await assert.rejects(returnLoan(203), { uncertain: true });
  assert.equal(mock.mock.callCount(), 1);
});

test("履歴の初期取得は1ページ目を指定する", function () {
  assert.equal(buildHistoryUrl().href, "http://localhost:8080/rentalLog?page=1");
});

test("履歴の全条件を正しい名前で送信し、入力オブジェクトを変更しない", function () {
  const conditions = Object.freeze({ supplyID: "12", supplyName: "本 & %_ +", borrowerName: "山 田　太郎", borrowedFrom: "2026-11-01", borrowedTo: "2026-11-23", returnedFrom: "2026-11-02", returnedTo: "2026-11-23", status: "RETURNED" });
  for (const page of [1, 2]) {
    const url = buildHistoryUrl(conditions, page);
    for (const [name, value] of Object.entries(conditions)) { assert.equal(url.searchParams.get(name), value); }
    assert.equal(url.searchParams.get("page"), String(page));
    assert.equal(url.searchParams.has("supplyId"), false);
  }
  assert.equal(conditions.page, undefined);
});

test("空の履歴条件と未定義の項目は送らない", function () {
  assert.equal(buildHistoryUrl({ supplyName: "", status: null, borrowerName: undefined, page: 99, unknown: "x" }, 2).search, "?page=2");
});

test("履歴の不正なページ番号を拒否する", function () {
  for (const page of [0, -1, 1.5, "2", 2147483648]) {
    assert.throws(function () { buildHistoryUrl({}, page); }, { code: "BAD_REQUEST" });
  }
});

test("履歴0件とhasNext=falseを正常に受け取る", async function (context) {
  context.mock.method(globalThis, "fetch", async function (url, options) {
    assert.equal(url.searchParams.get("page"), "2");
    assert.equal(options.method, "GET");
    assert.equal(options.credentials, "omit");
    return Response.json({ items: [], hasNext: false });
  });
  assert.deepEqual(await searchHistory({}, 2), { items: [], hasNext: false });
});

test("hasNext=trueをそのまま受け取る", async function (context) {
  context.mock.method(globalThis, "fetch", async function () { return Response.json({ items: [{ loanID: 1 }], hasNext: true }); });
  assert.equal((await searchHistory()).hasNext, true);
});

test("履歴の不正な応答形式を0件として扱わない", async function (context) {
  const mock = context.mock.method(globalThis, "fetch", async function () { return Response.json([]); });
  await assert.rejects(searchHistory(), /履歴APIの応答形式/);
  mock.mock.mockImplementation(async function () { return Response.json({ items: [], hasNext: "false" }); });
  await assert.rejects(searchHistory(), /履歴APIの応答形式/);
});
