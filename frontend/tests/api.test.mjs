import test from "node:test";
import assert from "node:assert/strict";
import { buildSearchUrl, getCategories, searchSupplies } from "../public/js/api.js";

test("初期一覧は検索条件なしで取得する", function () {
  assert.equal(buildSearchUrl().href, "http://localhost:8080/searchSupply");
});

test("検索条件はAPI詳細の項目名でエンコードし、空の条件は省略する", function () {
  const url = buildSearchUrl({ nameMatch: "exact", supplyName: "本 & + %_ Ａ", categoryID: "3" });
  assert.equal(url.pathname, "/searchSupply");
  assert.equal(url.searchParams.get("nameMatch"), "exact");
  assert.equal(url.searchParams.get("supplyName"), "本 & + %_ Ａ");
  assert.equal(url.searchParams.get("categoryID"), "3");
  assert.equal(url.searchParams.has("categoryId"), false);
  assert.equal(buildSearchUrl({ nameMatch: "partial", supplyName: "", categoryID: "" }).search, "?nameMatch=partial");
});

test("カテゴリAPIのオブジェクト配列を受け取り、認証情報を送信しない", async function (context) {
  context.mock.method(globalThis, "fetch", async function (url, options) {
    assert.equal(url.href, "http://localhost:8080/api/categories");
    assert.equal(options.credentials, "omit");
    assert.equal(options.method, "GET");
    assert.equal(options.headers.Accept, "application/json");
    assert.ok(options.signal instanceof AbortSignal);
    return Response.json([{ categoryId: 3, categoryName: "本" }]);
  });
  assert.deepEqual(await getCategories(), [{ categoryId: 3, categoryName: "本" }]);
});

test("検索結果0件の配列を正常応答として扱う", async function (context) {
  context.mock.method(globalThis, "fetch", async function (url) {
    assert.equal(url.searchParams.get("categoryID"), "99");
    return Response.json([]);
  });
  assert.deepEqual(await searchSupplies({ categoryID: "99" }), []);
});

test("HTTPエラーではAPIのメッセージを返す", async function (context) {
  context.mock.method(globalThis, "fetch", async function () {
    return Response.json({ code: "BAD_REQUEST", message: "検索条件が不正です" }, { status: 400 });
  });
  await assert.rejects(searchSupplies(), { message: "検索条件が不正です" });
});

test("接続不能とタイムアウトを画面表示用のエラーへ変換する", async function (context) {
  const fetchMock = context.mock.method(globalThis, "fetch", async function () { throw new TypeError("Failed to fetch"); });
  await assert.rejects(searchSupplies(), /通信に失敗しました/);
  fetchMock.mock.mockImplementation(async function () { throw new DOMException("timeout", "AbortError"); });
  await assert.rejects(getCategories(), /タイムアウト/);
});

test("JSON不正と配列以外の応答をエラーにする", async function (context) {
  const fetchMock = context.mock.method(globalThis, "fetch", async function () { return new Response("<html>error</html>"); });
  await assert.rejects(searchSupplies(), /JSON形式/);
  fetchMock.mock.mockImplementation(async function () { return Response.json({ items: [] }); });
  await assert.rejects(searchSupplies(), /応答形式/);
});
