import test from "node:test";
import assert from "node:assert/strict";
import { requireText, validateHistoryFilters, validateSupplySearch, showInputError, attachValidationFeedback } from "../public/js/validation.js";
import { createPayload } from "../public/js/form-data.js";

test("登録・編集の備品名は未入力とJavaの空白だけを拒否する", function () {
  for (const operation of ["register", "edit"]) {
    for (const name of [null, "", "　 \t\n", "\u001c\u2000"]) {
      assert.throws(function () { createPayload(operation, new Map(Object.entries({ supplyName: name, categoryMode: "existing", categoryID: "1" })), 1); }, { field: "supplyName" });
    }
  }
});

test("新カテゴリ名の空白だけを拒否し、既存カテゴリ選択時の未使用欄は検証しない", function () {
  assert.throws(function () { createPayload("register", new Map(Object.entries({ supplyName: "本", categoryMode: "new", newCategoryName: "　\t" }))); }, { field: "newCategoryName" });
  assert.equal(createPayload("register", new Map(Object.entries({ supplyName: "本", categoryMode: "existing", categoryID: "1", newCategoryName: "" }))).categoryID, 1);
});

test("貸出氏名は除去対象の空白だけを拒否し、文字を含む氏名は変更しない", function () {
  for (const name of [null, "", " \t　", "\u00a0\u2007\u202f"]) {
    assert.throws(function () { createPayload("borrow", new Map([["borrowerName", name]]), 1); }, { field: "borrowerName" });
  }
  assert.equal(createPayload("borrow", new Map([["borrowerName", " 山　田 " ]]), 1).borrowerName, " 山　田 ");
});

test("保存文字列の受理条件を広げず狭めず、正規化はバックエンドへ任せる", function () {
  for (const text of [" 本 ", "\u00a0", "\ufeff", "\u0085"]) { assert.equal(requireText(text, "備品名", "supplyName"), text); }
});

test("一覧検索は任意条件と2種類の検索方式を受け付ける", function () {
  for (const conditions of [{}, { nameMatch: "partial" }, { nameMatch: "　exact\t", categoryID: "1" }, { nameMatch: "", supplyName: "" }]) { assert.doesNotThrow(function () { validateSupplySearch(conditions); }); }
  assert.throws(function () { validateSupplySearch({nameMatch:"invalid"}); }, {field:"nameMatch"});
  assert.throws(function () { validateSupplySearch({categoryID:"1.5"}); }, {field:"categoryID"});
});

test("履歴のIDは既存API同様に符号付き32ビット整数の範囲で判定する", function () {
  for (const value of ["", "1", "0", "-1", "-2147483648", "2147483647"]) { assert.doesNotThrow(function () { validateHistoryFilters({supplyID:value}); }); }
  for (const value of ["1.5", "1e2", "abc", "2147483648", "-2147483649"]) { assert.throws(function () { validateHistoryFilters({supplyID:value}); }, {field:"supplyID"}); }
});

test("履歴の状態は既存4種類または未指定", function () {
  for (const status of [undefined, "", "　", "ON_LOAN", "OVERDUE", "RETURNED", " UNRETURNED "]) { assert.doesNotThrow(function () { validateHistoryFilters({status}); }); }
  assert.throws(function () { validateHistoryFilters({status:"AVAILABLE"}); }, {field:"status"});
});

test("履歴の日付は実在日・閏日・同日境界・片側指定を判定する", function () {
  for (const conditions of [{}, {borrowedFrom:"2028-02-29",borrowedTo:"2028-02-29"}, {returnedFrom:"2000-02-29"}, {returnedTo:"　2026-11-23　"}]) { assert.doesNotThrow(function () { validateHistoryFilters(conditions); }); }
  for (const day of ["2026-02-29", "1900-02-29", "2026-04-31", "2026-00-01", "2026-1-01", "2026-11-00"]) { assert.throws(function () { validateHistoryFilters({borrowedFrom:day}); }, {field:"borrowedFrom"}); }
});

test("貸出日・返却日それぞれの範囲逆転を拒否する", function () {
  for (const [from,to] of [["borrowedFrom","borrowedTo"],["returnedFrom","returnedTo"]]) { assert.throws(function () { validateHistoryFilters({[from]:"2026-11-24",[to]:"2026-11-23"}); }, {field:from}); }
});

test("エラー表示は再入力を促し、該当欄へフォーカスする", function () {
  let focused = false;
  const attributes = {};
  const field = { setAttribute: function (name,value) { attributes[name]=value; }, focus: function () { focused=true; } };
  const form = { querySelectorAll: function () { return []; }, elements: { namedItem: function () { return field; } } };
  const element = { hidden:true };
  showInputError(form,element,{message:"備品名を入力してください。",field:"supplyName"});
  assert.equal(element.hidden,false); assert.match(element.textContent,/再度入力/); assert.equal(attributes["aria-invalid"],"true"); assert.equal(focused,true);
});

test("HTML標準のinvalidでも画面内に再入力案内を表示する", function () {
  const handlers = {};
  const form = { addEventListener: function (name,handler) { handlers[name]=handler; } };
  const element = {hidden:true}; let invalid;
  attachValidationFeedback(form,element);
  handlers.invalid({target:{labels:[{textContent:"備品名"}],validationMessage:"入力してください",setAttribute:function(name,value){invalid=value;}}});
  assert.equal(element.hidden,false); assert.match(element.textContent,/備品名.*再度入力/); assert.equal(invalid,"true");
});
