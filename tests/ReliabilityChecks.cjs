// v4.3.3. Drive the shipped pages in a phone-sized browser with a synthetic native bridge.
const assert=require('node:assert/strict'),path=require('node:path'),fs=require('node:fs');
const {chromium}=require('playwright');
const assets=path.join(process.env.APP_ROOT||path.resolve(__dirname,'..'),'assets');
const art=fs.readFileSync('work/qa/sample.jpg');
const row=(n,extra={})=>({id:String(n).padStart(32,'0'),name:'校级荣誉 '+n,kind:'award',issuer:'示例学校',
 ext:'jpg',pages:1,bytes:art.length,created:100000-n,turn:0,date:'2026-05-16',...extra});
const sample=amount=>Array.from({length:amount},(_,i)=>row(i+1));
let count=0;
function check(value,why){assert.ok(value,why);count++;}
async function run(browser,width){
 const p=await browser.newPage({viewport:{width,height:width===320?640:758},isMobile:true,hasTouch:true});
 const errors=[];
 p.on('pageerror',e=>errors.push(e.message));
 p.setDefaultTimeout(5000);
 await p.addInitScript(()=>{
  window.log=[];window.response='cancel';window.defer=false;
  window.MedalBook={post(action,raw){
   const data=JSON.parse(raw);window.log.push({action,...data});
   if(action==='ready')receive('init',{items:[],packs:[],health:{}});
   if(action==='prefs')receive('prefs',data);
   if(action==='typing')receive('drafted',data);
   if(action==='previewPage'&&!defer)receive('pageReady',{request:data.request,token:String(data.request),bytes:1000});
   if(action==='doc')receive(response,response==='done'?'已导出文件':'');
  }};
 });
 await p.route('**/*',r=>{
  const u=new URL(r.request().url()),name=u.pathname.slice(1);
  if(u.hostname!=='shelf.invalid')return r.abort();
  if(/^(view|proof|thumb)\//.test(name))return r.fulfill({contentType:'image/jpeg',body:art});
  if(/^(index\.html|(?:book|gallery|plus|life)\.(?:js|css)|(?:album|ribbon)\.svg)$/.test(name))
   return r.fulfill({path:path.join(assets,name)});
  return r.abort();
 });
 const btn=(a,i=0)=>p.locator('[data-do="'+a+'"]:visible').nth(i);
 const click=(a,i)=>btn(a,i).click(),back=()=>p.evaluate(()=>goBack());
 const emit=(e,v)=>p.evaluate(([e,v])=>receive(e,v),[e,v]);
 const state=(items,extras={})=>({items,health:{time:0,dirty:items.length},packs:[],preferences:{},...extras});
 const load=(rows,opts)=>emit('init',state(rows,opts));
 const has=selector=>p.locator(selector).isVisible();
 const last=a=>p.evaluate(a=>log.filter(e=>e.action===a).slice(-1)[0],a);
 const validate=async name=>{
  await p.waitForTimeout(200);
  check(await p.evaluate(()=>[document.documentElement,...document.querySelectorAll('.sheet,#exitPrompt section,#firstBackup')].every(e=>e.scrollWidth<=e.clientWidth+1)),name+' width '+width);
  if(process.env.RELIABILITY_ART){
   await p.locator('#toast').waitFor({state:'hidden'});
   await p.screenshot({path:path.join(process.env.RELIABILITY_ART,name+'-'+width+'.png')});
  }
 };
 const ready=()=>p.waitForFunction(()=>pageReady&&!opening&&document.querySelector('#rendered')?.naturalWidth>0);
 await p.goto('https://shelf.invalid/index.html');
 check(await btn('restore').isVisible()&&!await has('#firstBackup'),'fresh home offers recovery');
 await click('restore');check(!!await last('restore'),'restore is wired to the existing flow');await emit('cancel',null);
 const archived=row(2,{archived:true,name:'外语演讲'}),deleted=row(3,{trashed:100,archived:true});
 await load([deleted]);
 check(await btn('trash').isVisible()&&!await has('#firstBackup')&&!await btn('archived').isVisible(),'trash is not a backup candidate');
 check((await p.locator('.kicker').innerText()).includes('都在回收站'),'trash-only title');
 await click('trash');await back();check(await p.evaluate(()=>page==='home'),'trash back to home');
 await load([archived,deleted],{preferences:{theme:'dark'}});
 check(await btn('archived').isVisible()&&await btn('trash').isVisible()&&!await has('.intro'),'mixed inactive home');
 check((await p.locator('.kicker').innerText()).includes('已归档与回收站')&&(await p.locator('.stats strong').innerText())==='2','mixed home counts both groups once');
 check(!(await p.locator('#screen').innerText()).includes('外语演讲'),'no archived title on home');
 await validate('archived');await click('archived');
 check(await p.locator('.card').count()===1,'trashed archive excluded');
 await back();check(await p.evaluate(()=>page==='home'),'archive back to home');
 await load([archived]);check(await has('#firstBackup'),'archive eligible for first backup');
 check((await p.locator('.kicker').innerText()).includes('全部档案已归档'),'archive-only title');
 await load([row(1),archived]);await validate('first-backup');
 await click('backup');check(!!await last('backup'),'first backup uses normal writer');await emit('cancel',null);
 check(await has('#firstBackup'),'cancel keeps guidance');
 await click('laterBackup');const pref=await last('prefs');
 check(!await has('#firstBackup')&&pref.backupGuideAfter>Date.now()+6*86400000,'postpone persists for seven days');
 check(!await last('backupInterval'),'no implicit notification changes');
 await load([row(1)],{preferences:{backupGuideAfter:pref.backupGuideAfter}});
 check(!await has('#firstBackup'),'postpone survives restart');
 await load([row(1)],{preferences:{backupGuideAfter:Date.now()-1}});
 check(await has('#firstBackup'),'offer again after postponement');
 await emit('health',state([row(1)],{health:{dirty:1,time:Date.now()}}));
 check(!await has('#firstBackup')&&(await btn('backupMenu').innerText()).includes('待备份'),'verified backup suppresses only the first-use hint');
 await load([row(1),archived]);await click('library');await p.fill('#query','外语');
 await click('archived');
 check(await p.inputValue('#query')==='外语'&&await p.locator('.card').count()===1,'archive continues search');
 await back();check(await p.inputValue('#query')==='外语'&&await p.locator('.card').count()===0,'back restores previous search');
 await click('me');await click('archived');await back();check(await p.evaluate(()=>page==='me'),'my archive back to my page');

 for(const personal of [false,true]){
  await load([]);const shot=row(4,{fromCamera:true,kind:personal?'id':'award',privateImport:personal});
  await emit('draft',shot);await p.fill('#name','未完成的档案');await back();
  check(!await btn('discard').isVisible()&&await btn('doTrash').isVisible(),'camera exit is recoverable');
  if(personal)await validate('shot');
  await click('dismiss');check(await p.inputValue('#name')==='未完成的档案','keep editing unchanged');
  await back();await click('doTrash');
  check((await last('trash')).id===shot.id&&!await last('abandon'),'camera never abandons');
  check(!(await last('typing')).fromCamera&&(await last('typing')).name==='未完成的档案','flush edits without saving camera flag');
  await emit('trash',state([{...shot,trashed:400,review:true}]));
  await click('trash');await click('detail');await click('undo');
  check((await last('undo')).id===shot.id,'same camera row restored');
  await emit('undo',state([{...shot,review:true}]));
  await click('home');await click('detail');await back();
  check(!await btn('doTrash').isVisible(),'reopened review does not behave as fresh capture');
 }
 await load([]);await emit('draft',row(6,{fromCamera:true}));await back();await click('keep');
 check((await last('keep')).id===row(6).id,'can keep photo draft');await emit('kept',state([{...row(6),review:true}]));
 await emit('draft',row(7));await back();await click('discard');
 check((await last('abandon')).drop&&(await last('abandon')).id===row(7).id,'normal file import can still be abandoned');
 await emit('abandoned',state([]));

 await load(sample(3));
 const editName=()=>p.inputValue('#packName'),openNew=async()=>{await click('packs');await click('newPack');};
 await openNew();await back();check(!await has('#exitPrompt')&&!await has('#packName'),'no alert on an untouched pack');
 await openNew();await p.fill('#packName','毕业求职');await back();
 check(await has('#exitPrompt')&&await btn('stayHere').evaluate(e=>e===document.activeElement),'name alone needs confirmation with safe default');
 await back();check(!await has('#exitPrompt')&&await editName()==='毕业求职','back closes only confirmation');
 await click('packAdd');await click('packAdd');await click('moveDown');
 const ids=await p.evaluate(()=>packEdit.ids.slice());
 await click('dismiss');await validate('pack-guard');
 await p.keyboard.press('Escape');
 check(await editName()==='毕业求职'&&await p.evaluate(v=>packEdit.ids.join()===v.join(),ids),'Escape preserves name, order and selection');
 await p.mouse.click(3,3);check(await has('#exitPrompt'),'sheet backdrop guarded');await p.mouse.click(3,3);
 check(!await has('#exitPrompt')&&await has('#packName'),'dialog backdrop stays in editor');
 await click('packUse');check(!await btn('saveCombination').isVisible(),'cannot overwrite unsaved edits with a second pack');
 await click('returnPack');check(await editName()==='毕业求职','export settings can return to editor');
 await click('packUse');await click('saveDoc');check(await has('#mode'),'cancel file picker keeps export settings');
 await p.evaluate(()=>response='done');await click('saveDoc');
 check(await editName()==='毕业求职'&&await p.evaluate(v=>packEdit.ids.join()===v.join(),ids),'export success restores unsaved pack');
 await click('packSave');check(!!await last('pack')&&await has('#packName'),'wait for native save');
 await emit('error','模拟存储空间不足');check(await editName()==='毕业求职','save failure leaves editor intact');
 await click('packSave');const pack={id:'p1',name:'毕业求职',ids};
 await emit('packs',state(sample(3),{packs:[pack]}));await click('openPack');
 await click('moveDown');await click('packDelete');await click('dismiss',1);
 check(await has('#packName')&&await p.evaluate(()=>!!packChanged()),'cancel delete returns unsaved order');
 await back();check(await has('#exitPrompt'),'reordering alone is guarded');await click('stayHere');
 await click('moveDown');await back();check(!await has('#exitPrompt'),'restoring original order is clean');
 await click('packs');await click('openPack');await click('packRemove');await back();
 check(await has('#exitPrompt'),'removal alone is guarded');await click('confirmExit');
 check(await p.evaluate(()=>!packEdit&&overlay.hidden&&packs[0].ids.length===2&&!screenEl.hasAttribute('inert')),'confirmed discard leaves saved pack untouched');

 const startPreview=async n=>{
  await load(sample(n));await p.evaluate(()=>material(items.map(x=>x.id)));
  await p.selectOption('#mode','pdf');await p.check('#addIndex');await click('saveDoc');await ready();
 };
 const draw=async ()=>{
  const b=await p.locator('#rendered').boundingBox(),old=(await last('previewPage')).request;
  await p.mouse.move(b.x+b.width*.16,b.y+b.height*.17);await p.mouse.down();
  await p.mouse.move(b.x+b.width*.77,b.y+b.height*.23,{steps:4});await p.mouse.up();
  await p.waitForFunction(id=>requestId>id,old);await ready();
 };
 const next=async action=>{await click(action||'pageNext');await ready();};
 const docs=()=>p.evaluate(()=>log.filter(x=>x.action==='doc').length);
 const before=await docs();
 await startPreview(2);await draw();await back();await validate('proof-guard');
 check(await has('#exitPrompt'),'back protects even the first mask');await click('stayHere');
 check(await p.evaluate(()=>packet.current===0&&packet.marks['toc-0'].length===1),'kept the first mask');
 await next();await draw();await click('dismiss');await click('stayHere');
 check(await p.evaluate(()=>packet.current===1&&packet.seen.size===2),'close preserves current page and progress');
 await click('changeOpts');await click('saveCombination');check(await has('#exitPrompt'),'creating a combination warns about marks');await click('stayHere');
 await click('moveDown');
 check(await has('#directoryNotice')&&await p.evaluate(()=>!packet.marks['toc-0']&&packet.recheck.has('toc-0')),'stale directory mask cleared');
 await p.uncheck('#addIndex');check(!await has('#directoryNotice'),'no notice on a document without a directory');
 await p.check('#addIndex');check(await has('#directoryNotice'),'toggling index cannot bypass review');
 await click('saveDoc');await ready();await validate('toc-review');
 check((await btn('confirmPage').innerText()).includes('已重新核对本页')&&await p.evaluate(()=>!packet.seen.has('toc-0')),'changed page requires explicit review');
 await next();await next();await next('confirmPage');
 check(await docs()===before&&await p.evaluate(()=>packet.current===0&&packet.recheck.size===1),'page navigation cannot skip a required review');
 await draw();check((await p.locator('#verified').innerText()).includes('已重新框选 1 处'),'counts only newly drawn marks');
 await click('confirmPage');
 check(await docs()===before&&(await btn('confirmPage').innerText()).includes('确认导出'),'review and export are separate actions');
 await p.evaluate(()=>response='cancel');await click('confirmPage');
 const doc=await last('doc');
 check(doc.checked&&doc.ids[1]===row(1).id&&doc.marks[row(1).id+'-0'].length===1&&doc.marks['toc-0'].length===1,'body mask follows the original file and only new directory mask is sent');
 check(await p.evaluate(()=>packet.seen.size===3)&&await has('#rendered'),'cancel export retains progress');
 await p.evaluate(()=>response='done');await click('confirmPage');
 check(await docs()===before+2&&await p.evaluate(()=>!packet&&overlay.hidden),'explicit completion releases preview');

 await startPreview(33);
 for(let j=0;j<3;j++){if(j)await next();await draw();}
 await click('changeOpts');await click('moveDown',15);
 check(await p.evaluate(()=>packet.recheck.size===2&&!packet.marks['toc-0']&&!packet.marks['toc-1']&&packet.marks['toc-2'].length===1),'only two affected directory pages invalidated across a page boundary');
 check((await p.locator('#directoryNotice').innerText()).includes('1、2'),'affected page numbers are shown');
 await back();await click('confirmExit');check(await p.evaluate(()=>!packet&&overlay.hidden),'discard export by explicit confirmation');
 await startPreview(2);await next();await back();check(await has('#exitPrompt'),'multi-page progress alone is guarded');await click('confirmExit');
 await startPreview(2);await draw();await click('undoBox');await ready();await back();
 check(await p.evaluate(()=>!packet&&!exitPrompt),'single unmarked page does not nag');
 await startPreview(2);await draw();
 await p.evaluate(()=>defer=true);await click('pageNext');
 const pending=await last('previewPage');
 await back();check(await has('#exitPrompt'),'back during loading still guards existing marks');
 await click('confirmExit');await p.evaluate(()=>defer=false);await startPreview(2);
 const fresh=await last('previewPage');
 await emit('pageReady',{request:pending.request,token:'old',bytes:42000});
 check(await p.evaluate(r=>!opening&&pageReady&&packet.current===0&&document.getElementById('rendered').src.endsWith('/'+r),fresh.request),'a late response cannot replace a new preview');
 await back();
 await load(sample(2));await p.evaluate(()=>material(items.map(x=>x.id)));await click('moveDown');await back();
 check(await has('#exitPrompt'),'temporary export order alone is guarded');await click('stayHere');await click('saveCombination');await back();
 check(await has('#exitPrompt'),'preselected documents count as a new unsaved pack');await click('confirmExit');
 check(errors.length===0,errors.join('\n'));await p.close();
}
(async()=>{
 const browser=await chromium.launch({channel:'chrome',headless:true});
 try{for(const w of [360,320,412])await run(browser,w);}
 finally{await browser.close();}
 console.log('reliability assertions',count);
})().catch(e=>{console.error(e);process.exitCode=1;});
