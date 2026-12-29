const fs=require('fs'),path=require('path'),assert=require('assert');
const {chromium}=require('playwright');
const app=process.env.APP_ROOT||path.resolve(__dirname,'..');
const art=fs.readFileSync('work/qa/sample.jpg');
const model=['参赛奖状','长期未到期','将到期','还未校对','证件正面'].map((name,i)=>({
 id:String(i+1).padStart(32,'0'),name,kind:['award','career','career','other','id'][i],
 ext:'jpg',bytes:20000,date:'2024-01-01',pages:1,issuer:'示例学校',turn:0,
 expires:['','2099-01-01','2025-01-01','2025-02-01',''][i],review:i===3,privateImport:i===4,
 created:20001-i
}));
let passed=0;
function ok(a,msg){assert(a,msg);passed++;}
async function run(width){
 const browser=await chromium.launch({channel:'chrome',headless:true});
 try{
  const p=await browser.newPage({viewport:{width,height:760},isMobile:true,hasTouch:true});
  const failures=[];
  p.on('pageerror',e=>failures.push(e.message));p.setDefaultTimeout(3500);
  await p.addInitScript(rows=>{
   window.actions=[];window.result='cancel';
   window.MedalBook={post(action,raw){
    let d=JSON.parse(raw);actions.push({action,...d});
    if(action==='ready')receive('init',{items:rows,packs:[],health:{}});
    if(action==='doc')receive(window.result,window.result==='done'?'已导出文件':'');
    if(action==='previewPage')receive('pageReady',{request:d.request,token:String(d.request),bytes:1234});
    if(action==='typing')receive('drafted',d);
   }};
  },model);
  await p.route('**/*',r=>{
   let u=new URL(r.request().url()),f=u.pathname.slice(1);
   if(u.hostname!=='shelf.invalid')return r.abort();
   if(/^(thumb|view|proof)\//.test(f))return r.fulfill({body:art,contentType:'image/jpeg'});
   if(/^(index\.html|(?:book|life|plus|gallery)\.(?:js|css)|(?:album|ribbon)\.svg)$/.test(f))return r.fulfill({path:path.join(app,'assets',f)});
   return r.abort();
  });
  const button=a=>p.locator('[data-do="'+a+'"]').first();
  const click=a=>button(a).click();
  await p.goto('https://shelf.invalid/index.html');
  const initial=await p.evaluate(()=>{
    items[1].archived=true;
    packs=[{id:'d'.repeat(32),name:'材料包测试',ids:items.map(x=>x.id)}];packMenu();
    const menu=$('.sheet').textContent;
    $('[data-do="openPack"]').click();
    const before=!!$('.sheet .warning');
    $('[data-do="moveDown"]').click();
    const after=!!$('.sheet .warning');
    const listed=[...document.querySelectorAll('.orderrow span')].map(el=>el.textContent);
    return {before,after,listed,menu};
  });
  await click('packSave');
  const sent=await p.evaluate(()=>actions.filter(x=>x.action==='pack').length);
  console.log(width,'warning before/after reorder',initial.before,initial.after,'automatic save',sent);
  if(process.env.BASELINE){
   const history=await p.evaluate(()=>{
    busy.hidden=true;dismiss();home();library();$('[data-do=choose]').click();
    $('[data-do=selectAll]').click();const n=chosen.size;
    $('#query').value='没有匹配';$('#query').dispatchEvent(new Event('input'));$('.noresult button').click();
    return [n,chosen.size];
   });
   console.log('selected after clearing no matches',history);return;
  }
  ok(initial.before&&initial.after,'warning survives reorder');
  ok(!sent,'unavailable rows are not dropped without confirmation');
  ok(initial.listed.join(',')==='将到期,参赛奖状','archived, private and pending excluded');
  ok(initial.menu.includes('2 份可用')&&initial.menu.includes('5 份'),'available count');
  await click('editPackAgain');
  ok(await p.evaluate(()=>packEdit.ids[0]===items[2].id&&packEdit.unavailable===3),'return keeps order and warning');
  await click('packUse');
  ok(await p.evaluate(()=>packet.ids.join()===items[2].id+','+items[0].id),'export only eligible files');
  await p.evaluate(()=>{dismiss();bundleEditor(packs[0]);});
  await click('packSave');await click('confirmPackSave');
  ok(await p.evaluate(()=>actions.filter(x=>x.action==='pack').length===1&&actions.find(x=>x.action==='pack').ids.length===2),'explicit save');
  ok(await p.evaluate(()=>!busy.hidden&&packEdit&&!!$('[data-do=confirmPackSave]')),'keep the editor until storage replies');
  await p.evaluate(()=>{
   const {id,name,ids}=actions.find(x=>x.action==='pack');
   receive('packs',{items,packs:[{id,name,ids}],health:{},message:'材料包已保存'});
  });
  ok(await p.evaluate(()=>busy.hidden&&!packEdit&&!!$('[data-do=openPack]')),'saved bundle returns to the pack menu');
  await click('dismiss');await p.evaluate(()=>library());
  await click('choose');await click('selectAll');
  ok(await p.evaluate(()=>chosen.size===2),'only visible public records allowed');
  await p.fill('#query','不匹配的词');
  ok(await p.evaluate(()=>$('#selectionScope').textContent.includes('2 份')),'nonvisible selection count');
  await p.locator('.noresult button').click();
  ok(await p.evaluate(()=>chosen.size===2&&choosing&&$('#query').value===''),'selection survives clearing no matches');
  await p.fill('#query','参赛奖状');
  await click('bulkTag');
  ok(await p.evaluate(()=>$('.sheet').textContent.includes('将到期')&&$('.sheet').textContent.includes('参赛奖状')),'bulk tag shows both names');
  await p.evaluate(()=>dismiss());
  await click('visibleOnly');await click('material');
  ok(await p.evaluate(()=>packet.ids.length===1&&packet.ids[0]===items[0].id),'limit export to visible selection');
  await p.evaluate(()=>{dismiss();home();detail(items[1].id);});
  await click('single');
  ok(await p.evaluate(()=>!$('[data-do="saveCombination"]')&&!!$('#mode')),'archive still exportable without empty bundle');
  await p.evaluate(()=>{dismiss();home();receive('audit',{checked:5,bad:[items[0].id],copies:1,damaged:1});});
  await click('localRepair');
  ok(await p.evaluate(()=>!actions.some(x=>x.localRepair)),'repair waits for explicit confirmation');
  await click('confirmLocalRepair');
  ok(await p.evaluate(()=>actions.filter(x=>x.action==='audit'&&x.localRepair).length===1),'confirm triggers repair once');
  ok(failures.length===0,JSON.stringify(failures));
 }finally{await browser.close()}
}
(async()=>{await run(360);if(!process.env.BASELINE){await run(320);await run(412);}console.log('selection assertions',passed);})().catch(e=>{console.error(e);process.exitCode=1});
