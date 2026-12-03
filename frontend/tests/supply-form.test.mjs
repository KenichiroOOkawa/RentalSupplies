import test from "node:test";
import assert from "node:assert/strict";
import vm from "node:vm";
import fs from "node:fs/promises";
import { createPayload } from "../public/js/form-data.js";
import { InputError } from "../public/js/validation.js";

const source=(await fs.readFile(new URL("../public/js/supply-form.js",import.meta.url),"utf8")).replace(/^import .*;\r?\n/gm,"");
async function settle(){for(let i=0;i<12;i++){await new Promise(function(resolve){setImmediate(resolve);});}}
async function screen(operation="register"){
  const elements=new Map();const handlers={};const windowHandlers={};
  const state={categories:[{categoryId:1,categoryName:"既存"}],categoryCalls:0,writes:0,failCategories:false,supply:{supplyId:1,supplyName:"元の名前",categoryID:1,categoryName:"既存",status:"AVAILABLE",overdue:false}};
  function element(id){if(!elements.has(id)){elements.set(id,{value:"",textContent:"",hidden:true,disabled:false,options:[],handlers:{},dataset:{},addEventListener:function(name,fn){this.handlers[name]=fn;},replaceChildren:function(...options){this.options=options;}});}return elements.get(id);}
  const form=element("supply-form");form.dataset.operation=operation;form.addEventListener=function(name,fn){handlers[name]=fn;};form.reportValidity=function(){return true;};
  const values={categoryMode:"existing"};form.elements={namedItem:function(name){return {value:values[name]};}};form.querySelectorAll=function(){return [];};
  const context={document:{getElementById:element},window:{addEventListener:function(name,fn){windowHandlers[name]=fn;}},location:{search:"?supplyID=1"},Intl,Option:class{constructor(text,value){this.text=text;this.value=value;}},InputError,
    attachValidationFeedback:function(){},clearInputErrors:function(){},showInputError:function(_form,target,error){target.textContent=error.message;target.hidden=false;},
    createPayload,readSupplyId:function(){return 1;},FormData:class extends Map{constructor(){super(Object.entries({supplyName:element("supply-name").value,newCategoryName:element("new-category").value,categoryID:element("category").value,categoryMode:values.categoryMode,borrowerName:element("borrower-name").value}));}},
    getCategories:async function(){state.categoryCalls++;if(state.failCategories){throw new Error("カテゴリ通信失敗");}return state.categories;},
    getSupplyById:async function(){return state.supply;},
    registerSupply:async function(){state.writes++;if(state.conflict){throw {status:409,code:"CATEGORY_ALREADY_EXISTS",message:"同名のカテゴリが存在します"};}return {supplyID:20};},modifySupply:async function(){},borrowSupply:async function(){},
  };
  vm.runInNewContext(source,context);await settle();
  return {state,element,values,windowHandlers,submit:async function(){await handlers.submit({preventDefault:function(){}});},restore:async function(){assert.equal(typeof windowHandlers.pageshow,"function","キャッシュ復元イベントが必要");windowHandlers.pageshow({persisted:true});await settle();},retry:async function(){await element("load-retry").handlers.click();await settle();}};
}

test("同名カテゴリ409ではカテゴリだけを再取得し入力内容・指定方法を維持する",async function(){
  const s=await screen();s.state.categories.push({categoryId:2,categoryName:"追加されたカテゴリ"});s.state.conflict=true;s.values.categoryMode="new";s.element("supply-name").value="入力中の備品";s.element("new-category").value="追加されたカテゴリ";
  await s.submit();assert.equal(s.state.categoryCalls,2);assert.equal(s.state.writes,1);assert.ok(s.element("category").options.some(function(option){return option.value==="2";}));assert.equal(s.element("supply-name").value,"入力中の備品");assert.equal(s.element("new-category").value,"追加されたカテゴリ");assert.equal(s.values.categoryMode,"new");assert.equal(s.element("form-error").hidden,false);assert.equal(s.element("submit-button").disabled,false);
});

test("重複後のカテゴリ再取得失敗を表示し、再取得ボタンでは登録要求を再送しない",async function(){
  const s=await screen();s.state.conflict=true;s.state.failCategories=true;s.values.categoryMode="new";s.element("supply-name").value="備品";s.element("new-category").value="新カテゴリ";
  await s.submit();assert.equal(s.element("load-retry").hidden,false);assert.match(s.element("form-error").textContent,/カテゴリ/);s.state.failCategories=false;await s.retry();assert.equal(s.state.writes,1);assert.equal(s.element("supply-name").value,"備品");assert.equal(s.element("new-category").value,"新カテゴリ");
});

test("登録画面のキャッシュ復元では入力とカテゴリ選択を維持して選択肢を更新する",async function(){
  const s=await screen();s.element("supply-name").value="入力中";s.element("category").value="1";s.state.categories.push({categoryId:2,categoryName:"新規"});await s.restore();assert.equal(s.state.categoryCalls,2);assert.equal(s.element("category").value,"1");assert.equal(s.element("supply-name").value,"入力中");assert.equal(s.state.writes,0);
});

test("貸出画面のキャッシュ復元では貸出中を反映し申請を無効にする",async function(){
  const s=await screen("borrow");s.state.supply={...s.state.supply,status:"ON_LOAN",overdue:true};await s.restore();assert.equal(s.element("target-status").textContent,"期限切れ");assert.equal(s.element("submit-button").disabled,true);assert.equal(s.state.writes,0);
});

test("編集画面のキャッシュ復元では最新の備品名を表示する",async function(){
  const s=await screen("edit");s.state.supply={...s.state.supply,supplyName:"更新後"};await s.restore();assert.equal(s.element("supply-name").value,"更新後");assert.equal(s.state.writes,0);
});

test("登録完了後のキャッシュ復元でも登録済み状態を維持し自動再送しない",async function(){
  const s=await screen();s.element("supply-name").value="備品";s.element("category").value="1";await s.submit();await s.restore();assert.equal(s.state.writes,1);assert.equal(s.element("submit-button").disabled,true);assert.equal(s.element("form-success").hidden,false);
});
