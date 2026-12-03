import { requireText } from "./validation.js";

function positiveId(value) {
  const text = String(value);
  const number = Number(text);
  if (!/^\d+$/.test(text) || !Number.isSafeInteger(number) || number < 1 || number > 2147483647) {
    throw new Error("有効な備品ID・カテゴリを指定してください。");
  }
  return number;
}

export function readSupplyId(search) {
  const values = new URLSearchParams(search).getAll("supplyID");
  if (values.length !== 1) {
    throw new Error("備品IDが指定されていません。一覧から対象を選択してください。");
  }
  return positiveId(values[0]);
}

export function createPayload(operation, values, supplyID) {
  if (operation === "register") {
    const payload = { supplyName: requireText(values.get("supplyName"), "備品名", "supplyName") };
    if (values.get("categoryMode") === "existing") {
      payload.categoryID = positiveId(values.get("categoryID"));
    } else if (values.get("categoryMode") === "new") {
      payload.newCategoryName = requireText(values.get("newCategoryName"), "新カテゴリ名", "newCategoryName");
    } else {
      throw new Error("カテゴリの指定方法を選択してください。");
    }
    return payload;
  }
  if (operation === "edit") {
    return {
      supplyID: positiveId(supplyID),
      supplyName: requireText(values.get("supplyName"), "備品名", "supplyName"),
      categoryID: positiveId(values.get("categoryID")),
    };
  }
  if (operation === "borrow") {
    return { supplyID: positiveId(supplyID), borrowerName: requireText(values.get("borrowerName"), "借りる方の氏名", "borrowerName", true) };
  }
  throw new Error("この画面の操作を実行できません。");
}
