import test from "node:test";
import assert from "node:assert/strict";
import { createPayload, readSupplyId } from "../public/js/form-data.js";
import { registerSupply, modifySupply, borrowSupply, getSupplyById } from "../public/js/api.js";

function values(entries) {
  return new Map(Object.entries(entries));
}

test("URLから正しい備品IDを取得する", function () {
  assert.equal(readSupplyId("?supplyID=12"), 12);
  for (const query of ["", "?supplyID=0", "?supplyID=-1", "?supplyID=1.5", "?supplyID=abc", "?supplyID=2147483648", "?supplyID=1&supplyID=2"]) {
    assert.throws(function () { readSupplyId(query); });
  }
});

test("既存カテゴリで登録するときは新カテゴリ名を送らない", function () {
  assert.deepEqual(createPayload("register", values({ supplyName: " 本 ", categoryMode: "existing", categoryID: "3", newCategoryName: "送らない" })),
    { supplyName: " 本 ", categoryID: 3 });
});

test("新カテゴリで登録するときはカテゴリIDを送らない", function () {
  assert.deepEqual(createPayload("register", values({ supplyName: "本", categoryMode: "new", categoryID: "3", newCategoryName: "新分類" })),
    { supplyName: "本", newCategoryName: "新分類" });
});

test("編集対象IDは入力欄の値で上書きしない", function () {
  assert.deepEqual(createPayload("edit", values({ supplyName: "変更後", categoryID: "4", supplyID: "999" }), 12),
    { supplyID: 12, supplyName: "変更後", categoryID: 4 });
});

test("貸出は1備品IDと氏名を送り、氏名の正規化はバックエンドへ任せる", function () {
  assert.deepEqual(createPayload("borrow", values({ borrowerName: " 山 田　太郎 " }), 12),
    { supplyID: 12, borrowerName: " 山 田　太郎 " });
});

test("不正なカテゴリ・指定方法は送信前に拒否する", function () {
  assert.throws(function () { createPayload("register", values({ supplyName: "本", categoryMode: "existing", categoryID: "" })); }, /有効な備品ID・カテゴリ/);
  assert.throws(function () { createPayload("register", values({ supplyName: "本", categoryMode: "invalid" })); }, /指定方法/);
  assert.throws(function () { createPayload("edit", values({ supplyName: "本", categoryID: "1.5" }), 1); }, /有効な備品ID・カテゴリ/);
});

for (const scenario of [
  { label: "登録", action: registerSupply, path: "/registSupply", method: "POST", payload: { supplyName: "本", categoryID: 3 }, response: { supplyID: 12 }, status: 200 },
  { label: "編集", action: modifySupply, path: "/modifySupply", method: "PUT", payload: { supplyName: "変更", categoryID: 3, supplyID: 12 }, response: { supplyName: "変更", categoryID: 3, supplyID: 12 }, status: 200 },
  { label: "貸出", action: borrowSupply, path: "/borrowSupply", method: "POST", payload: { borrowerName: "山田太郎", supplyID: 12 }, response: { loanID: 21, borrowStartDate: "2026-11-23T10:00:00+09:00", expectedReturnDate: "2026-12-07T10:00:00+09:00" }, status: 201 },
]) {
  test(scenario.label + "APIへ認証情報なしでJSONを送信する", async function (context) {
    context.mock.method(globalThis, "fetch", async function (url, options) {
      assert.equal(url.href, "http://localhost:8080" + scenario.path);
      assert.equal(options.method, scenario.method);
      assert.equal(options.credentials, "omit");
      assert.equal(options.headers["Content-Type"], "application/json");
      assert.deepEqual(JSON.parse(options.body), scenario.payload);
      return Response.json(scenario.response, { status: scenario.status });
    });
    assert.deepEqual(await scenario.action(scenario.payload), scenario.response);
  });
}

test("同名備品があってもURLのIDの備品だけを取り出す", async function (context) {
  context.mock.method(globalThis, "fetch", async function () {
    return Response.json([{ supplyId: 1, supplyName: "本" }, { supplyId: 2, supplyName: "本" }]);
  });
  assert.equal((await getSupplyById(2)).supplyId, 2);
  await assert.rejects(getSupplyById(3), { status: 404, code: "SUPPLY_NOT_FOUND" });
});

test("競合のHTTPステータスとコードを画面処理へ伝える", async function (context) {
  context.mock.method(globalThis, "fetch", async function () {
    return Response.json({ code: "SUPPLY_ALREADY_ON_LOAN", message: "貸出中です" }, { status: 409 });
  });
  await assert.rejects(borrowSupply({ supplyID: 1, borrowerName: "山田" }), { status: 409, code: "SUPPLY_ALREADY_ON_LOAN", uncertain: false });
});

test("更新系の通信失敗は結果不明として扱い自動再送しない", async function (context) {
  const mock = context.mock.method(globalThis, "fetch", async function () { throw new TypeError("network"); });
  await assert.rejects(registerSupply({ supplyName: "本", categoryID: 3 }), { uncertain: true });
  assert.equal(mock.mock.callCount(), 1);
});

test("更新成功後に応答JSONが読めない場合も結果不明として扱う", async function (context) {
  context.mock.method(globalThis, "fetch", async function () { return new Response("invalid"); });
  await assert.rejects(modifySupply({ supplyID: 1, supplyName: "本", categoryID: 3 }), { uncertain: true });
});
