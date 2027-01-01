// Run with Playwright/Chrome after Example.java has generated the sample image.
const fs=require('fs'),path=require('path'),assert=require('assert');
const {chromium}=require('playwright');
const app=process.env.APP_ROOT||path.resolve(__dirname,'..');
const art=fs.readFileSync('work/qa/sample.jpg');
let checks=0;
function ok(value,label){assert(value,label);checks++;}
async function run(browser,width){
 const p=await browser.newPage({viewport:{width,height:740},isMobile:true,hasTouch:true});
 try{
  const failures=[];
  p.on('pageerror',e=>{failures.push(e.message);console.error(e);});
  p.setDefaultTimeout(6500);
  await p.addInitScript(()=>{
   window.calls=[];
   window.make=(i,patch)=>({id:String(i+1).padStart(32,'0'),name:'示例证书 '+String(i+1).padStart(3,'0'),kind:i%2?'career':'award',
    ext:'jpg',date:'2025-05-09',created:5000-i,turn:i%8===2?1:0,issuer:i%3===0?'模拟学院':'示例学校',star:i<23,pages:1,bytes:32100,...patch});
   window.startOver=(records,cursor={})=>{
    window.records=records;window.cursor=cursor;window.fail='';window.pending=[];
    receive('init',snapshot());
   };
   window.snapshot=()=>JSON.parse(JSON.stringify({items:records,reviewPosition:cursor,health:{time:12},packs:[]}));
   window.MedalBook={post(action,raw){
    const d=JSON.parse(raw);calls.push({action,...d});
    if(action==='ready')return startOver(Array.from({length:100},(_,i)=>make(i)));
    if(action==='reviewPosition')window.cursor=d;
    if(action===window.fail){window.fail='';return receive('error','模拟存储空间不足');}
    if(action==='keep'||action==='typing'){
     const r=records.find(x=>x.id===d.id);r.writing={name:d.name,kind:d.kind,note:d.note};
     if(action==='typing')return receive('drafted',d);
     return receive('kept',snapshot());
    }
    if(action==='save'){
     const r=records.find(x=>x.id===d.id);Object.assign(r,d);delete r.writing;
     return receive('saved',snapshot());
    }
    if(action==='reviewEvidence'){
     const reply=()=>receive('reviewEvidence',{...d,raw:'示例识别原文',fields:{name:'原名称',issuer:'模拟学院'}});
     if(window.holdEvidence)window.returnEvidence=reply;else reply();
     return;
    }
    if(action==='previewPage'){
     const reply=()=>receive('pageReady',{request:d.request,token:String(d.request),bytes:3291});
     if(window.holdProof)pending.push(reply);else setTimeout(reply,2);
    }
    if(action==='doc')receive('cancel',null);
    if(action==='applyRestore'){
     const state=snapshot();
     if(window.omitCursor)delete state.reviewPosition;
     receive('restored',state);
    }
    if(action==='star'){
     const row=records.find(x=>x.id===d.id);row.star=!row.star;receive('star',snapshot());
    }
   }};
  });
  await p.route('**/*',route=>{
   const u=new URL(route.request().url()),f=u.pathname.slice(1);
   if(u.hostname!=='shelf.invalid')return route.abort();
   if(/^(thumb|view|proof)\//.test(f))return route.fulfill({body:art,contentType:'image/jpeg'});
   if(/^(index\.html|(?:book|life|plus|gallery)\.(?:js|css)|(?:album|ribbon)\.svg)$/.test(f))return route.fulfill({path:path.join(app,'assets',f)});
   return route.abort();
  });
  const b=(key,scope='')=>p.locator(scope+' [data-do="'+key+'"]').first();
  const click=(key,scope)=>b(key,scope).click();
  const value=selector=>p.locator(selector).inputValue();
  const back=()=>p.evaluate(()=>window.goBack());
  const fits=()=>p.evaluate(()=>document.documentElement.scrollWidth<=window.innerWidth+1&&(!document.querySelector('.sheet')||document.querySelector('.sheet').scrollWidth<=document.querySelector('.sheet').clientWidth+1));
  const proof=()=>p.waitForFunction(()=>!!document.querySelector('#rendered')&&pageReady&&!opening&&document.querySelector('#rendered').style.visibility==='visible');
  const draw=async (x,y,w,h)=>{
   const img=await p.locator('#rendered').boundingBox();
   const pane=await p.locator('.proofbox').boundingBox();
   const ax=Math.max(img.x,pane.x+10)+x,ay=Math.max(img.y,pane.y+10)+y;
   await p.mouse.move(ax,ay);await p.mouse.down();await p.mouse.move(ax+w,ay+h,{steps:4});await p.mouse.up();
  };
  await p.goto('https://shelf.invalid/index.html');await p.waitForSelector('.banner .stats');
  const stats=await p.evaluate(()=>Array.from(document.querySelectorAll('.stats strong'),n=>{
   const r=document.createRange();r.selectNodeContents(n);return [n.innerText,new Set(Array.from(r.getClientRects(),b=>Math.round(b.top))).size];
  }));
  ok(JSON.stringify(stats)===JSON.stringify([['100',1],['23',1]]),'multi-digit totals stay intact');
  ok(await fits(),'home no overflow');
  await b('backupMenu','.head').focus();await p.keyboard.press('Enter');
  ok(await p.evaluate(()=>document.activeElement.dataset.do==='dismiss'&&screenEl.hasAttribute('inert')),'dialog focus enters');
  await p.keyboard.press('Shift+Tab');
  ok(await p.evaluate(()=>overlay.contains(document.activeElement)&&document.activeElement.id==='interval'),'focus wraps backwards');
  await p.keyboard.press('Tab');await p.keyboard.press('Escape');
  ok(await p.evaluate(()=>document.activeElement.dataset.do==='backupMenu'&&!screenEl.hasAttribute('inert')),'dismiss returns focus');
  await click('packs');await click('newPack');await p.fill('#packName','求职申请');
  ok(await fits()&&(await p.locator('.choice').count())===100,'pack chooser and actions fit');
  // Complete the entrance animation before taking the scroll measurement.
  await p.locator('.sheet').evaluate(el=>Promise.all(el.getAnimations().map(a=>a.finished)));
  const top=await p.evaluate(()=>{
   const area=document.querySelector('.available'),target=area.children[79];
   area.scrollTop=target.offsetTop-area.children[0].offsetTop;
   return area.scrollTop;
  });
  await p.locator('.choice').nth(79).click();
  ok(await p.evaluate(y=>Math.abs(document.querySelector('.available').scrollTop-y)<3,top),'add item 80 without resetting candidates');
  ok((await p.locator('.choice').nth(79).innerText()).includes('081'),'candidate 81 follows');
  await p.locator('.choice').nth(79).click();
  await p.fill('#packQuery','模拟学院');await p.selectOption('#packKind','award');
  ok(await p.locator('.choice').count()===17,'issuer search intersected with type');
  await p.locator('.choice').first().click();
  await p.evaluate(()=>receive('fontScale',1.8));await p.waitForFunction(()=>document.documentElement.classList.contains('extraType'));
  ok(await fits()&&await p.evaluate(()=>packEdit.ids.length===3&&overlay.contains(document.activeElement)),'live font changes preserve material state and focus');
  await p.evaluate(()=>receive('fontScale',1));
  ok(await value('#packName')==='求职申请'&&await value('#packKind')==='award'&&await value('#packQuery')==='模拟学院','add keeps search and type');
  ok(await p.locator('#packTotal').innerText()==='已选 3 份','multi-add retains previous choices');
  await click('moveDown','.lineup');
  ok(await p.evaluate(()=>packEdit.ids[0]===records[80].id&&packEdit.ids[1]===records[79].id),'reorder by identity');
  await back();ok(await p.locator('#exitPrompt').isVisible(),'guard unsaved pack');
  await click('stayHere');
  ok(await value('#packQuery')==='模拟学院'&&await fits(),'resume pack editing');
  await back();await click('confirmExit');
  await p.evaluate(()=>startOver([make(0,{name:'长跑比赛'}),make(1,{name:'长跑成绩',archived:true}),make(2,{name:'长跑证件',trashed:1})]));
  await click('library');await p.fill('#query','长跑');
  ok(await p.locator('.grid .card').count()===1&&(await p.locator('#archiveHint').innerText()).includes('1 份'),'parallel archive matches exclude trash');
  await click('archived');ok(await value('#query')==='长跑'&&(await p.locator('.grid').innerText()).includes('长跑成绩'),'archived query');
  await back();ok(await value('#query')==='长跑'&&(await p.locator('.grid').innerText()).includes('长跑比赛'),'return to original scope');
  await p.evaluate(()=>startOver(Array.from({length:3},(_,i)=>make(i,{review:true,scanned:74,hasReviewText:true}))));
  await click('group','.todoRow');
  ok(await p.locator('.reviewBadge').count()===3,'number pending records without a cursor on upgrade');
  await click('detail','#reviewResume');await p.fill('#name','保留我输入的标题');
  await click('reviewEvidence');
  ok((await p.locator('.raw').textContent()).includes('示例识别原文'),'review raw text on demand');await back();
  ok(await value('#name')==='保留我输入的标题'&&(await p.locator('#scanStatus').textContent()).includes('1 个'),'compare without overwriting');
  await p.fill('#issuer','手动单位');
  ok(!(await p.locator('#scanStatus').textContent()).includes('标色'),'no highlight claim at zero');
  await p.evaluate(()=>window.fail='keep');await click('skipReview');
  ok(await value('#name')==='保留我输入的标题'&&await p.evaluate(()=>busy.hidden&&selected===records[0].id),'failed draft write does not advance');
  await click('skipReview');ok(await p.evaluate(()=>selected===records[1].id&&cursor.later[0]===records[0].id),'skip with preserved draft');
  await p.evaluate(()=>receive('init',snapshot()));await click('group','.todoRow');await click('detail','#reviewResume');
  ok(await p.evaluate(()=>selected===records[1].id),'resume after cold start');
  await p.fill('#name','');await click('saveNext');
  ok(await p.evaluate(()=>selected===records[1].id&&document.activeElement.id==='name'),'blank title blocks advance');
  await p.fill('#name','新名称');await p.evaluate(()=>window.fail='save');await click('saveNext');
  ok(await value('#name')==='新名称'&&await p.evaluate(()=>selected===records[1].id&&!saveInFlight),'storage failure leaves form open');
  await click('saveNext');ok(await p.evaluate(()=>selected===records[2].id&&records[1].name==='新名称'),'saved then advanced');
  await click('saveNext');ok((await p.locator('#reviewResume').innerText()).includes('处理跳过项'),'return to skipped drafts');
  await click('detail','#reviewResume');ok(await value('#name')==='保留我输入的标题','skipped title recovered');
  await click('saveNext');ok(await p.evaluate(()=>page==='home'&&records.every(x=>!x.review)),'completion lands on home');
  await p.evaluate(()=>startOver([make(0,{kind:'id',review:true,privateImport:true,scanned:11,hasReviewText:true})]));
  await click('group','.todoRow');await click('detail');
  ok(!await p.locator('[data-do=reviewEvidence]').count(),'private item suppresses recognition history');

  const filteredReview=async()=>p.evaluate(()=>{
   const data=Array.from({length:4},(_,i)=>make(i,{review:true,scanned:31,hasReviewText:true}));
   const ids=[data[3].id,data[2].id,data[1].id];
   startOver(data,{ids,at:ids[1],later:[ids[0]]});
   group('review');
  });
  await filteredReview();
  await p.evaluate(()=>detail(records[0].id));await back();
  ok(await p.evaluate(()=>cursor.at===records[2].id&&cursor.ids.length===3&&cursor.later[0]===records[3].id),
   'opening an older ungrouped draft cannot replace the unfinished queue');
  for(const legacy of [false,true]){
   await p.evaluate(flag=>{
    window.omitCursor=flag;home();
    receive('recovery',{added:0,repairs:0,same:4,changes:[],hasPreferences:true});
   },legacy);
   await p.check('#restorePreferences');await click('applyRestore');await click('group','.todoRow');
   ok(await p.evaluate(()=>document.querySelector('#reviewResume button').dataset.key===records[2].id&&
    document.querySelector('.grid .reviewType').textContent.includes('已跳过')),'preferences restore retains local cursor and skipped item '+legacy);
  }
  await p.evaluate(()=>window.omitCursor=false);
  await p.fill('#query','003');await click('detail','#reviewResume');
  ok((await p.locator('.reviewStrip').innerText()).includes('1 份')&&!(await b('saveNext').innerText()).includes('下一份'),'one filtered review left');
  await click('saveNext');
  ok(await p.evaluate(()=>page==='library'&&filter==='review'&&query==='003'&&rows().length===0&&
    !records[2].review&&cursor.at===records[1].id&&cursor.later[0]===records[3].id),'save ends at the same search without opening a hidden record');
  await click('clearQ');await click('detail','#reviewResume');
  ok(await p.evaluate(()=>selected===records[1].id),'clear filter resumes unskipped record');
  await filteredReview();await p.fill('#query','003');await click('detail','#reviewResume');await click('skipReview');
  ok(await p.evaluate(()=>page==='library'&&query==='003'&&cursor.later.length===2&&cursor.at===records[1].id),'skip stays within search');
  await filteredReview();await p.evaluate(()=>group('cert'));await click('detail','.grid');
  ok(await p.evaluate(()=>selected===records[1].id),'start with a category filter');
  await click('saveNext');
  ok(await p.evaluate(()=>page==='library'&&filter==='cert'&&records[2].review),'ignore other categories and previously skipped files');
  await p.evaluate(()=>{
   startOver([make(0,{review:true,scanned:91,hasReviewText:true,ext:'pdf',pages:3,scanPage:1})]);
   detail(records[0].id);
  });
  await p.fill('#name','保留手填');
  await p.selectOption('#type',{label:'个人证件'});
  ok(!await b('reviewEvidence').isVisible(),'hide original evidence after changing to ID');
  await p.selectOption('#type',{label:'荣誉奖状'});
  ok(await b('reviewEvidence').isVisible(),'recover evidence after undoing type');
  await click('reviewEvidence');await back();
  await p.selectOption('#type',{label:'个人证件'});
  ok(!await b('seeRaw').isVisible()&&!await b('suggest').isVisible(),'hide opened evidence and suggestions for ID');
  await p.selectOption('#type',{label:'荣誉奖状'});
  await p.selectOption('#whichPage','0');
  ok(!await b('reviewEvidence').isVisible()&&!await b('seeRaw').isVisible(),'do not reuse a different page');
  await p.selectOption('#whichPage','1');
  ok(await b('reviewEvidence').isVisible()&&await value('#name')==='保留手填','page round trip recovers evidence and typed title');
  await click('reviewEvidence');
  ok(await p.evaluate(()=>calls.filter(x=>x.action==='reviewEvidence').at(-1).page===1),'request original OCR page');
  await back();
  await p.evaluate(()=>{
   startOver([make(0,{review:true,scanned:99,hasReviewText:true})]);detail(records[0].id);
   window.holdEvidence=true;
   const title=document.querySelector('#name');title.value='刚输入的标题';
   title.dispatchEvent(new Event('input',{bubbles:true}));
   document.querySelector('[data-do=reviewEvidence]').click();
  });
  ok(await p.evaluate(()=>!busy.hidden&&records[0].writing?.name==='刚输入的标题'),'write outstanding edits before waiting for OCR evidence');
  await p.evaluate(()=>{window.holdEvidence=false;returnEvidence();});await back();
  ok(await value('#name')==='刚输入的标题'&&(await p.locator('#draftState').innerText()).includes('草稿已保存'),'no stuck draft status after delayed evidence');
  await p.evaluate(()=>{
   const data=Array.from({length:4},(_,i)=>make(i,{review:true,kind:i===2?'career':'award'}));
   startOver(data,{ids:data.map(x=>x.id),at:data[0].id});group('award');detail(data[0].id);
   records[1].kind='id';records[2].kind='award';
   for(const row of records.slice(1,3))receive('reviewed',{item:row,id:row.id,raw:'示例',fields:{kind:row.kind}});
  });
  await click('saveNext');
  ok(await p.evaluate(()=>selected===records[3].id),'skip both new matches and records no longer matching after OCR');
  await click('saveNext');
  ok(await p.evaluate(()=>page==='library'&&filter==='award'&&records[1].review&&records[2].review),'leave out-of-scope records pending');
  await p.evaluate(()=>{
   const writing={kind:'award',name:'手填 Audit440',issuer:'手填学校',number:'未确认编号',holder:'未确认姓名'};
   startOver([make(0,{review:true,writing}),make(1,{review:true,writing:{...writing,kind:'id'}}),
     make(2,{review:true,privateImport:true,kind:'id',writing}),make(3,{writing})]);group('review');
  });
  await p.fill('#query','audit440');
  ok(await p.evaluate(()=>rows().length===1&&rows()[0].id===records[0].id&&
    !document.querySelector('.grid').innerText.includes('Audit440')),'find typed title without revealing draft contents in grid');
  await p.fill('#query','手填学校');
  ok(await p.evaluate(()=>rows().length===1&&rows()[0].id===records[0].id),'find pending issuer without indexing private drafts');
  await p.fill('#query','未确认');
  ok(await p.evaluate(()=>rows().length===0),'draft holder and number excluded');
  await p.evaluate(()=>group('all'));await p.fill('#query','audit440');
  ok(await p.evaluate(()=>rows().length===1&&rows()[0].id===records[0].id),'unsaved changes to confirmed records stay out of search');
  await click('detail','.grid');ok(await value('#name')==='手填 Audit440','open matching draft directly');
  await p.evaluate(()=>startOver([make(0,{ext:'pdf',pages:3})]));
  await p.evaluate(()=>detail(items[0].id));await click('single');
  await p.selectOption('#mode','pdf');await click('saveDoc');await proof();
  ok(await p.locator('#jumpProof option').count()===3,'quick page selection');
  await p.selectOption('#jumpProof','2');await proof();
  ok(await p.evaluate(()=>packet.current===2&&packet.seen.size===2),'non-sequential preview');
  await click('editMasks');
  ok(await p.evaluate(()=>packet.precise.scale===2&&packet.seen.size===1&&document.querySelector('#jumpProof').disabled),'working canvas cannot count as checked');
  const start=await p.evaluate(()=>calls.filter(c=>c.action==='previewPage').length);
  await draw(6,15,32,23);await draw(61,46,36,26);await draw(125,75,29,22);
  ok(await p.locator('.localBox').count()===3,'three distinct masks');
  ok(await p.evaluate(n=>calls.filter(c=>c.action==='previewPage').length===n,start),'draw without repeated native renders');
  await p.selectOption('#pickBox','1');
  const original=await p.evaluate(()=>packet.precise.marks[1].slice());
  await p.locator('[data-do=nudgeBox][data-key=right]').click();
  ok(await p.evaluate(prev=>packet.precise.marks[1][0]===prev[0]+30&&packet.precise.marks[1][2]===prev[2]+30,original),'nudge selected mask');
  await p.locator('[data-do=nudgeBox][data-key=grow]').click();
  ok(await p.evaluate(prev=>packet.precise.marks[1][2]===prev[2]+60,original),'resize selected mask');
  await click('scaleProof');await click('panProof');await draw(16,11,40,23);
  ok(await p.evaluate(()=>packet.precise.pan&&packet.precise.scale===3&&packet.precise.marks.length===3),'pan cannot draw');
  await click('panProof');ok(await fits(),'precision controls fit');
  await p.evaluate(()=>{window.holdProof=true;writeDocument(packet);});await click('confirmPage');
  ok(await p.evaluate(()=>!packet.precise&&opening&&!pageReady&&packet.seen.size===1&&!calls.some(c=>c.action==='doc')),'wait for final masked render');
  await p.evaluate(()=>{receive('pageReady',{request:requestId-1,token:'expired'});writeDocument(packet);});
  ok(await p.evaluate(()=>opening&&!pageReady&&!calls.some(c=>c.action==='doc')),'ignore stale result');
  await p.evaluate(()=>{window.holdProof=false;pending.shift()();});await proof();
  ok(await p.evaluate(()=>packet.seen.size===2&&document.querySelector('.proofProgress').value===2),'seen after render');
  await click('editMasks');await proof();
  ok(await p.evaluate(()=>Object.values(calls.filter(c=>c.action==='previewPage').at(-1).marks).flat().length===0&&packet.precise.marks.length===3),'re-edit starts from a clean background and overlay');
  await click('dropBox');await click('changeOpts');await click('confirmExit');await proof();
  ok(await p.evaluate(()=>!packet.precise&&Object.values(packet.marks).flat().length===3),'cancel restores masks');
  await click('confirmPage');await proof();
  ok(await p.evaluate(()=>packet.current===1&&packet.seen.size===3),'advance to missed page');
  await click('confirmPage');
  ok(await p.evaluate(()=>{const docs=calls.filter(c=>c.action==='doc');return docs.length===1&&docs[0].checked&&Object.values(docs[0].marks).flat().length===3;}),'only verified masks sent');
  await p.evaluate(()=>{dismiss();receive('busy','开始');receive('storageProgress','正在回读校验  59%');});
  ok((await p.locator('#busy').innerText()).includes('59%'),'visible readback progress');
  await p.evaluate(()=>receive('recovery',{added:0,repairs:0,same:1,changes:[],hasPreferences:true}));
  ok(!await p.locator('#restorePreferences').isChecked()&&await b('applyRestore').isDisabled(),'settings opt-in default off');
  await p.check('#restorePreferences');await click('applyRestore');
  ok(await p.evaluate(()=>calls.some(c=>c.action==='applyRestore'&&c.restorePreferences&&!c.accept.length)),'restore preferences only');
  await p.evaluate(()=>{receive('storageProgress','late');receive('recovery',{added:3,repairs:0,same:0,changes:[]});});
  ok(await p.evaluate(()=>busy.hidden)&&!await p.locator('#restorePreferences').count(),'no stale progress or setting option on legacy backup');
  await click('applyRestore');
  ok(await p.evaluate(()=>!calls.filter(c=>c.action==='applyRestore').at(-1).restorePreferences),'old backup restore works');
  await p.evaluate(()=>startOver(Array.from({length:1000},(_,i)=>make(i))));
  await p.evaluate(()=>{byId(records[0].id);items[0]={...items[0],name:'替换后名称'};});
  ok(await p.evaluate(()=>byId(records[0].id).name==='替换后名称'),'lookup reflects in-place OCR replacement');
await click('packs');await click('newPack');
  ok(await p.locator('.choice').count()===120&&await p.locator('#packFound').innerText()==='1000 份','bound initial material candidates');
  await p.fill('#packQuery','1000');
  ok(await p.locator('.choice').count()===1,'search includes candidates beyond first chunk');
  await p.fill('#packQuery','');
  await p.locator('.available').evaluate(el=>{el.scrollTop=el.scrollHeight;});
  await p.waitForFunction(()=>document.querySelectorAll('.choice').length>=240);
  ok(await p.locator('.choice').nth(239).evaluate(n=>n.dataset.key===records[239].id),'pack scrolling crosses chunks');
  await back();
  await click('library');
  ok(await p.locator('.card').count()===144&&await p.evaluate(()=>rows().length===1000),'bounded initial list');
  ok(await p.evaluate(()=>{const img=document.querySelectorAll('.card .pic img')[2];return img.style.height===img.parentNode.clientWidth+'px';}),'rotated cards fit');
  await p.evaluate(()=>{appendCards();window.starNode=document.querySelectorAll('.card .star')[230];starNode.focus();starNode.scrollIntoView({block:'center'});});
  const starY=await p.evaluate(()=>window.scrollY);
  await p.evaluate(()=>starNode.click());
  ok(await p.evaluate(top=>starNode.isConnected&&document.activeElement===starNode&&starNode.getAttribute('aria-label')==='取消收藏'&&
   rendered>=288&&Math.abs(scrollY-top)<3,starY),'favorite in later chunk preserves card, position and focus');
  await p.evaluate(()=>window.scrollTo(0,0));
  await click('choose');await p.evaluate(()=>window.oldFirst=document.querySelector('.card'));
  await click('toggle');
  ok(await p.evaluate(()=>chosen.size===1&&oldFirst===document.querySelector('.card')),'toggle without recreating tiles');
  await click('selectAll');
  ok(await p.evaluate(()=>chosen.size===1000),'select all includes records not yet rendered');
  await p.fill('#query','1000');
  ok((await p.locator('#selectionScope').innerText()).includes('999')&&await p.locator('.card.chosen').count()===1,'selection across search');
  await click('visibleOnly');ok(await p.evaluate(()=>chosen.size===1&&chosen.has(records[999].id)),'narrow selection');
  await p.fill('#query','');
  await p.evaluate(()=>{while(rendered<cardResults.length)appendCards();});
  ok(await p.locator('.card').count()===1000&&await p.locator('.card').last().evaluate(n=>n.classList.contains('chosen')),'last card reachable and selected');
  ok(await fits(),'large list fits');

  // Simulate a semester's worth of imports, then restart the JS runtime with only
  // the persisted records and device-local review position.
  await p.reload();
  await p.evaluate(()=>{
   const batch=Array.from({length:30},(_,i)=>make(i,{review:true,scanned:100+i,
    ext:['jpg','png','pdf'][i%3],pages:i%3===2?2:1}));
   startOver(batch,{ids:batch.map(x=>x.id),at:batch[0].id,later:[]});
  });
  await click('group','.todoRow');
  ok(await p.locator('.reviewBadge').count()===30&&!await p.locator('.grid .card img').count(),'mixed batch shows no unverified originals');
  await click('detail','#reviewResume');
  for(let i=0;i<30;i++){
   if(i===15){
    const persisted=await p.evaluate(()=>snapshot());
    await p.reload();
    await p.evaluate(d=>startOver(d.items,d.reviewPosition),persisted);
    await click('group','.todoRow');
    ok((await p.locator('#reviewResume').innerText()).includes('继续校对'),'reload halfway offers resume');
    await click('detail','#reviewResume');
   }
   ok(await p.evaluate(n=>selected===records[n].id&&page==='edit',i),'review in import order #'+(i+1));
   if(i===2){
    await p.fill('#name','第 3 份留待核实');await click('skipReview');
    continue;
   }
   if(i===21){
    await p.fill('#name','第 22 份手填标题');
    await p.evaluate(()=>window.fail='save');await click('saveNext');
    ok(await value('#name')==='第 22 份手填标题'&&await p.evaluate(()=>!saveInFlight&&selected===records[21].id),'long batch failed save retains typed fields');
   }
   await click('saveNext');
  }
  ok(await p.evaluate(()=>records.filter(x=>x.review).length===1&&records[2].review&&cursor.later[0]===records[2].id),'only skipped PDF remains');
  await click('detail','#reviewResume');
  ok(await value('#name')==='第 3 份留待核实','skipped PDF keeps its draft across reload');
  await click('saveNext');
  ok(await p.evaluate(()=>page==='home'&&records.every(x=>!x.review&&!x.writing)&&records[21].name==='第 22 份手填标题'),'all 30 completed after retry');

  // Jump to the last page and ensure a missed page still prevents early export.
  await p.evaluate(()=>startOver([make(0,{ext:'pdf',pages:40})]));
  await p.evaluate(()=>detail(items[0].id));await click('single');
  await p.selectOption('#mode','pdf');await click('saveDoc');await proof();
  await p.selectOption('#jumpProof','39');await proof();
  ok(await p.evaluate(()=>packet.current===39&&packet.seen.size===2&&packet.pages.length===40),'jump to final page leaves 38 unreviewed');
  for(let i=1;i<39;i++){
   await click('confirmPage');await proof();
   ok(await p.evaluate(n=>packet.current===n&&packet.seen.size===n+2&&!calls.some(c=>c.action==='doc'),i),'next missed page '+(i+1));
  }
  ok(await p.locator('.proofProgress').evaluate(x=>x.value===40&&x.max===40),'all 40 pages visited');
  await click('confirmPage');
  ok(await p.evaluate(()=>calls.filter(c=>c.action==='doc'&&c.checked).length===1),'one export after final confirmation');
  ok(failures.length===0,JSON.stringify(failures));
  console.log('Experience PASS',width,checks);
 }finally{await p.close();}
}
(async()=>{
 const browser=await chromium.launch({channel:'chrome',headless:true});
 try{for(const width of (process.env.WIDTH?[Number(process.env.WIDTH)]:[360,320,412]))await run(browser,width);}
 finally{await browser.close();}
})().catch(e=>{console.error(e);process.exitCode=1;});
