const fs=require('fs'),path=require('path'),assert=require('assert');
const {chromium}=require('playwright');
const app=process.env.APP_ROOT||path.resolve(__dirname,'..');
const art=fs.readFileSync('work/qa/sample.jpg');
const failures=[];
let passed=0;
async function run(browser,width){
 const p=await browser.newPage({viewport:{width,height:720},isMobile:true,hasTouch:true});
 p.on('pageerror',e=>failures.push(width+' script error '+e.message));
 await p.addInitScript(()=>{
  window.actions=[];
  window.MedalBook={post(action,d){
   const payload=JSON.parse(d);actions.push(Object.assign({action},payload));
   if(action==='ready')receive('init',{items:[],packs:[],health:{}});
   if(action==='typing')receive('drafted',payload);
  }};
 });
 await p.route('**/*',r=>{
  const u=new URL(r.request().url()),file=u.pathname.slice(1);
  if(u.hostname!=='shelf.invalid')return r.abort();
  if(/^(thumb|view|proof)\//.test(file))return r.fulfill({body:art,contentType:'image/jpeg'});
  if(/^(index\.html|(?:book|life|plus|gallery)\.(?:js|css)|(?:album|ribbon)\.svg)$/.test(file))return r.fulfill({path:path.join(app,'assets',file)});
  return r.abort();
 });
 await p.goto('https://shelf.invalid/index.html');
 const result=await p.evaluate(()=>{
  const checks=[];
  function ok(value,label){checks.push([!!value,label]);}
  const row=(i,changes={})=>Object.assign({id:String(i).padStart(32,'0'),created:2000-i,name:'测试条目'+i,kind:'career',ext:'jpg',date:'2024-01-01',issuer:'虚构学校',turn:0,pages:1},changes);
  const init=(...list)=>receive('init',{items:list,packs:[],health:{}});
  const click=action=>document.querySelector('[data-do="'+action+'"]').click();
  const set=(key,value)=>{const el=document.getElementById(key);el.value=value;el.dispatchEvent(new Event('change',{bubbles:true}));};
  const blank=row(1);
  const other=row(2,{kind:'school',title:'示例原标题',major:'合成测试专业',subtype:'毕业证'});
  const award=row(3,{kind:'award',subtype:'原创奖项',project:'校园运动会',level:'校级',prize:'冠军'});
  const long=row(4,{ext:'pdf',pages:903,scanPage:511});
  const priv=row(5,{kind:'id',privateImport:true});
  init(blank,other,award,long,priv);
  group('all');
  for(const term of ['示例原标题','合成测试专业']){
   query=term;showCards();
   ok(rows().length===1&&rows()[0].id===other.id,'search for '+term);
  }
  reset();detail(long.id);click('edit');
  ok(scanPage()===511,'restore OCR page beyond 300');
  ok($('.editpic .pic img').getAttribute('src')==='view/'+long.id+'/511','correct page preview over 300');
  zoom();viewer.move(1);viewer.close();
  ok(scanPage()===512,'page selected in zoom is kept beyond 300');
  click('scan');
  ok(actions.filter(x=>x.action==='scan').pop().page===512,'recognition request uses same page as zoom');
  ok(document.documentElement.scrollWidth<=innerWidth+1,'long page selector fits');
  if($('#whichPage').tagName==='INPUT'){
   set('whichPage','903');
   ok(scanPage()===902,'jump to last page');
   set('whichPage','99999');
   ok(scanPage()===902,'out-of-range cannot silently jump');
   set('whichPage','0');
   ok(scanPage()===902,'zero is not a valid page number');
   set('whichPage','');
   ok(scanPage()===902,'empty input restores current page');
   set('whichPage','1');
   ok(scanPage()===0,'return to first page');
  }
  init(blank,other,award,long,priv);detail(award.id);click('edit');
  set('subtype','田径接力');set('type',typeNames.school);set('subtype','学位证');set('type',typeNames.award);
  ok(readForm().project==='校园运动会'&&readForm().level==='校级','temporary type switch preserves project');
  ok(readForm().subtype==='田径接力','temporary type switch preserves edited subtype');
  set('type',typeNames.school);
  ok(readForm().subtype==='学位证','each type keeps its own subtype while editing');
  const dual={...priv,back:{id:'8'.repeat(32),pages:1,ext:'jpg'}};
  init(dual);detail(dual.id);
  ok(!$('#screen').innerText.includes('续证')&&!$('#screen').innerText.includes('附件与版本'),'private attachment hint does not promise a renewal');
  click('reveal');
  ok($('.viewer .top').innerText.includes('证件正面')&&$('.viewer img').alt.includes('正面')&&
     $('.viewer img').getAttribute('src')==='view/'+priv.id+'/0','front caption, image and accessibility label agree');
  click('closeZoom');click('backSide');click('reveal');
  ok($('.viewer .top').innerText.includes('证件背面')&&$('.viewer img').alt.includes('背面')&&
     $('.viewer img').getAttribute('src')==='view/'+dual.back.id+'/0','reverse caption, image and accessibility label agree');
  click('closeZoom');
  delete byId(priv.id).back;detail(priv.id,true);
  ok(!showBack&&!$('[data-do=detach]')&&$('[data-do=reveal]').textContent.includes('正面'),'a removed reverse cannot leave a stale side selected');
  init(priv);detail(priv.id);click('moreFile');
  ok(!$('#fileRole option[value="revision"]'),'private documents have no inactive renewal option');
  ok(!!$('#fileLabel')&&!!$('[data-do=attachPdf]'),'private attachments remain available');
  dismiss();
    click('edit');
    suggestResult({raw:'模拟证书文字',fields:{kind:'award'}});
    ok(!$('#suggestions [data-do=suggest]'),'do not offer an unusable type change on a locked private record');
    suggestResult({raw:'模拟证书文字',fields:{kind:'award',holder:'测试员'}});
    offer();
    ok(!overlay.querySelector('[data-field=kind]')&&!!overlay.querySelector('[data-field=holder]'),'only usable suggestions remain selectable on locked private entries');
    overlay.querySelector('[data-field=holder]').checked=true;useFields();
    ok(readForm().kind==='id'&&readForm().holder==='测试员','private identity survives an accepted name');
  const secret=row(8,{writing:{kind:'id',name:'证件草稿'}});
  init(secret);detail(secret.id);
  ok(!$('[data-do=single]')&&!$('[data-do=privateCopy]'),'no impossible document actions for a draft becoming private');
  ok(!!$('[data-do=export]')&&!$('#viewslot img'),'private draft protects preview but keeps confirmed original export');
  const active=row(9,{displayId:'a'.repeat(32),activeFile:'a'.repeat(32)});
  init(active);detail(active.id);click('edit');
  ok(Array.from($('#type').options).find(x=>x.value===typeNames.id).disabled,'cannot choose an unsavable private type on an active renewal');
    suggestResult({raw:'模拟证书文字',fields:{kind:'id',number:'0117'}});
    offer();
    ok(!overlay.querySelector('[data-field=kind]')&&!!overlay.querySelector('[data-field=number]'),'active renewal suggestions exclude the locked identity type');
    dismiss();
  const line=row(10,{kind:'other',review:true,name:'未校对'});
  init(blank,line);
  receive('batch',{items:[blank,line],ids:[line.id],health:{}});
  const done=Object.assign({},line,{kind:'school',name:'学校证明'});
  receive('reviewed',{id:line.id,item:done,raw:'虚构学校',fields:{name:'学校证明'},health:{dirty:2}});
  ok(byId(line.id).name==='学校证明'&&byId(blank.id).name===blank.name,'batch OCR incremental update keeps unrelated items');
  ok(!scanning.has(line.id),'recognition status cleared');
  ok(!document.body.innerText.includes('学校证明'),'review queue keeps suggested title hidden');
  detail(line.id);
  ok($('#name').value==='学校证明','review opens up-to-date suggestions');
  set('name','手填名称');
  receive('reviewed',{id:line.id,item:done,raw:'示例原文',fields:{name:'迟到的标题'},health:{dirty:2}});
  ok($('#name').value==='手填名称','late OCR leaves typed name intact');
  init(blank,other);
  group('all');query='虚构';showCards();ok(rows().length===2,'regular search');
  const notice={items:[blank,other],packs:[],health:{dirty:0,removed:1,packages:false}};
  receive('init',notice);
  ok($('[data-do=backupMenu]').textContent.includes('待备份'),'removal-only changes visible at home');
  notice.health={dirty:0,removed:0,packages:true};receive('init',notice);
  ok($('[data-do=backupMenu]').textContent.includes('待备份'),'pack-only changes visible at home');
  init(blank);
  ok(!$('[data-do=backupMenu]').textContent.includes('待备份'),'no false indication for a clean archive');
  const simple=row(77,{review:true});
  init(simple);detail(simple.id);set('type',typeNames.career);
  set('expires','2028-05-01');
  $('#long').checked=true;$('#long').dispatchEvent(new Event('change',{bubbles:true}));
  ok(!readForm().expires&&readForm().indefinite&&readForm().remind===0,'long-term flag clears expiry and reminder');
  const mixed=row(78,{major:'机械工程',hours:'36',grade:'二级',score:'92.5',project:'技能认证',level:'省级',prize:'优秀'});
  init(mixed);detail(mixed.id);click('edit');set('note','只改备注');
  const mixedKeys=['major','hours','grade','score','project','level','prize'];
  for(const k of mixedKeys)ok(readForm()[k]===mixed[k]&&!!$('#'+k),'unrelated note edit preserves and displays '+k);
  flushDraft();
  let draft=actions.filter(x=>x.action==='typing'&&x.id===mixed.id).pop();
  ok(draft&&mixedKeys.every(k=>draft[k]===mixed[k]),'mixed metadata survives draft');
  set('type',typeNames.course);
  ok(mixedKeys.every(k=>readForm()[k]===mixed[k]),'reclassification keeps entered fields');
  if($('#major'))set('major','');
  ok(!readForm().major,'explicitly cleared supplemental field remains empty');
  const renew=row(79,{kind:'award',expires:'2031-08-30',remind:60,activeFile:'b'.repeat(32)});
  init(renew);detail(renew.id);click('edit');set('note','只改备注');
  ok(!$('#validity').hidden&&readForm().expires===renew.expires&&readForm().remind===60,'renewed award keeps expiry and notice');
  const forever=row(80,{kind:'award',indefinite:true});
  init(forever);detail(forever.id);click('edit');
  ok(!$('#validity').hidden&&readForm().indefinite,'existing long-term award remains editable');
  const cross=row(81,{review:true,kind:'career'});
  init(cross);detail(cross.id);
  suggestResult({raw:'虚构内容',fields:{kind:'career',major:'交通工程',hours:'30'}});
  ok(readForm().major==='交通工程'&&readForm().hours==='30','fresh OCR can populate supplemental fields');
  set('name','手动命名');
  suggestResult({raw:'虚构内容',fields:{major:'精密仪器',prize:'金奖'}});
  offer();overlay.querySelectorAll('input[data-field]').forEach(el=>el.checked=true);useFields();
  ok(readForm().name==='手动命名'&&readForm().major==='精密仪器'&&readForm().prize==='金奖','explicitly selected OCR values available across kinds');
  init(award);detail(award.id);click('edit');
  suggestResult({raw:'长期有效',fields:{indefinite:true}});
  offer();overlay.querySelector('input[data-field=indefinite]').checked=true;useFields();
  ok(!$('#validity').hidden&&readForm().indefinite,'accepting a validity suggestion makes it visible and durable');
  receive('recovery',{added:0,changes:[],same:2,retained:1});
  ok(overlay.innerText.includes('无需更新')&&overlay.innerText.includes('1 份档案有仅本机保存')&&
    $('[data-do=applyRestore]').disabled&&!overlay.querySelector('.one'),'only local files remain and no false restore action is offered');
  dismiss();
  receive('recovery',{added:0,changes:[{id:blank.id,name:blank.name,fields:['extras'],values:{extras:['1 个文件','2 个文件']}}],same:0,retained:1});
  overlay.querySelector('.one').click();
  ok(!$('[data-do=applyRestore]').disabled&&overlay.innerText.includes('1 个文件 → 2 个文件')&&
    selectedChanges()[0].pick.join()==='extras','actual attachment union is visible and selectable');
  dismiss();
  const rev='d'.repeat(32),renewal=row(99,{extras:[{revision:true,id:rev,ext:'pdf',label:'续证资料',pages:2}]});
  init(renewal);detail(renewal.id);versions();
  ok(overlay.innerText.includes('签发日期 2024-01-01')&&overlay.innerText.includes('日期待核对'),'a known issue date is shown even without an expiration date');
  dismiss();
  const beginRenewal=()=>{init(renewal);detail(renewal.id);versionEditor(rev);set('vNumber','00123');};
  const requests=a=>actions.filter(x=>x.action===a);
  beginRenewal();
  ok($('#vRemind').disabled||!$('#vRemind').offsetHeight,'no ineffective renewal reminder before expiration is set');
  const noticesBefore=requests('notices').length;
  notifications=false;set('vExpires','2029-04-01');set('vRemind','60 天');
  ok(!$('#vRemind').disabled&&requests('notices').length===noticesBefore+1,'renewal uses notification permission flow');
  $('#vLong').checked=true;$('#vLong').dispatchEvent(new Event('change',{bubbles:true}));
  ok(!$('#vExpires').value&&($('#vRemind').disabled||!$('#vRemind').offsetHeight),'no conflicting long term and renewal reminder');
  dismiss();
  for(const [date,expires] of [['2025-02-29',''],['2026-13',''],['2030-03-01','2030-02-28']]){
   beginRenewal();set('vDate',date);set('vExpires',expires);
   const n=requests('activate').length;
   click('activate');
   ok(requests('activate').length===n&&!overlay.hidden&&fieldValue('vNumber')==='00123',
     'invalid renewal retains the form and number '+date);
   busy.hidden=true;dismiss();
  }
  beginRenewal();set('vDate','2028-02-29');set('vExpires','2031-04-01');set('vRemind','90 天');
  click('activate');
  const activeRequest=requests('activate').at(-1);
  ok(activeRequest&&activeRequest.remind===90&&activeRequest.date==='2028-02-29'&&activeRequest.number==='00123','leap-day renewal can be submitted');
  busy.hidden=true;
  const queue=Array.from({length:120},(_,i)=>row(i+300,{kind:'other',review:true}));
  receive('batch',{items:queue.slice(),ids:queue.map(x=>x.id),health:{dirty:120}});
  const firstCard=$('.grid .card'),start=performance.now();
  for(const q of queue.slice(1,31)){
   receive('reviewed',{id:q.id,item:Object.assign({},q,{kind:'award'}),fields:{},raw:'',health:{dirty:120}});
  }
  const elapsed=Math.round(performance.now()-start);
  ok(firstCard===$('.grid .card'),'batch does not recreate unrelated cards for 30 results ('+elapsed+' ms)');
  ok(document.querySelectorAll('.grid .card').length===queue.length,'batch result count preserved');
  query='查询新结果';showCards();
  const matched=Object.assign({},queue[51],{name:query});
  receive('reviewed',{id:matched.id,item:matched,fields:{},raw:'',health:{dirty:120}});
  ok(document.querySelectorAll('.grid .card').length===1,'filtered results refresh on OCR');
  home();
  const pending=queue[0];
  const homeMeta=()=>document.querySelector('.grid button[data-key="'+pending.id+'"] p').textContent;
  ok(homeMeta()==='识别中','home tracks a pending scan');
  receive('reviewed',{id:pending.id,item:Object.assign({},pending,{kind:'id'}),fields:{},raw:'',health:{dirty:120}});
  ok(homeMeta()==='打开核对内容','leaving the review queue while OCR runs refreshes home');
  ok($('[data-do="group"][data-key="cert"] b').textContent==='89','home counters reflect a new classification');
  receive('scanError',{id:queue[1].id,batch:true});
  receive('batch',{items:[line],ids:[line.id],health:{dirty:1}});
  home();
  receive('scanError',{id:line.id,batch:true});
  ok(!document.body.innerText.includes('识别中'),'OCR failures clear the home indicator');
  return checks;
 });
 const proof=await p.evaluate(async()=>{
  const out=[];
  const ok=(value,label)=>out.push([!!value,label]);
  const row={id:'6'.repeat(32),name:'合成文件',ext:'pdf',kind:'career',date:'2025',issuer:'示例',pages:2};
  receive('init',{items:[row],health:{},packs:[]});
  const click=a=>$('[data-do="'+a+'"]').click();
  const show=async()=>{
   const img=$('#rendered');
   const loaded=new Promise((resolve,reject)=>{
    img.addEventListener('load',resolve,{once:true});
    img.addEventListener('error',reject,{once:true});
   });
   receive('pageReady',{request:requestId,token:String(requestId),bytes:5400});
   await loaded;
   await new Promise(resolve=>setTimeout(resolve,0));
   if(!pageReady||opening)throw new Error('preview did not finish loading');
  };
  const ev=(type,n,x,y)=>{
   const el=$('#surface'),r=$('#rendered').getBoundingClientRect();
   el.setPointerCapture=()=>{};
   el.dispatchEvent(new PointerEvent(type,{bubbles:true,pointerId:n,pointerType:'touch',clientX:r.left+r.width*x,clientY:r.top+r.height*y}));
  };
  const begin=async()=>{
   material([row.id]);$('#mode').value='pdf';$('#mode').onchange();
   if($('#acknowledge'))$('#acknowledge').checked=true;
   saveDoc();await show();
  };
  await begin();ev('pointerdown',1,.1,.12);
  ev('pointermove',1,.55,.6);ev('pointerup',2,.8,.7);
  ok(drawing&&!opening&&!Object.keys(packet.marks).length,'second pointer cannot finish another mask');
  dismiss();await begin();ev('pointerdown',3,.2,.3);ev('pointermove',3,.6,.7);
  click('pageNext');
  ok(packet.current===0&&drawing,'page navigation waits for the mask gesture');
  ev('pointerup',3,.6,.7);
  const m=packet.marks[packet.pages[0].key];
  ok(m&&m.length===1&&Math.abs(m[0][0]-2000)<2&&Math.abs(m[0][3]-7000)<2&&!packet.marks[packet.pages[1].key],'mask coordinates bind to the initial page');
  ok(opening&&!pageReady&&packet.seen.size===0,'new mask requires a refreshed preview');
  dismiss();await begin();ev('pointerdown',4,.2,.1);ev('pointercancel',5,.3,.4);
  ok(drawing,'unrelated cancellation ignored');
  ev('lostpointercapture',4,.3,.4);
  ok(!drawing&&!Object.keys(packet.marks).length&&!$('[data-do=pageNext]').disabled,'lost capture ends gesture without writing');
  dismiss();await begin();click('pageNext');await show();
  ev('pointerdown',7,.1,.2);ev('pointermove',7,.5,.6);
  const docs=()=>actions.filter(x=>x.action==='doc');
  const n=docs().length;
  click('confirmPage');
  ok(docs().length===n&&!waitingForDocument,'no unmasked export during an unfinished gesture');
  ev('pointerup',7,.5,.6);
  if(opening&&!waitingForDocument){
   click('confirmPage');ok(docs().length===n,'no export until refreshed proof is loaded');
   await show();click('confirmPage');
   ok(docs().length===n+1&&docs().at(-1).marks[row.id+'-1'].length===1,'confirmed document contains mask on second page');
  }
  if(waitingForDocument)receive('cancel',{});
  dismiss();await begin();ev('pointerdown',8,.1,.12);ev('pointermove',8,.5,.6);
  receive('pauseDraft',null);ev('pointerup',8,.7,.7);
  ok(!drawing&&pageReady&&!Object.keys(packet.marks).length,'background interruption clears the gesture and ignores a late release');
  dismiss();
  const side=row.id.replaceAll('6','5');
  const priv={...row,kind:'id',privateImport:true,back:{id:side,ext:'png',pages:1}};
  receive('init',{items:[priv],health:{},packs:[]});
  detail(priv.id);showBack=true;material([priv.id],true);saveDoc();await show();
  ok(packet.pages[0].key===side+'-0'&&exportData(packet).sources[0]===side,'rear preview and source ID refer to the same side');
  byId(priv.id).back.id='7'.repeat(32);
  ok(exportData(packet).sources[0]===side,'replaced back cannot silently switch the source of an existing proof');
  dismiss();return out;
 });
 for(const [success,msg] of result.concat(proof)){
  if(!success)failures.push(width+' '+msg);else passed++;
 }
 await p.close();
}
(async()=>{
 const browser=await chromium.launch({channel:'chrome',headless:true});
 try{for(const width of process.env.BASELINE?[360]:[320,360,412])await run(browser,width);}
 finally{await browser.close();}
 console.log('Editor checks passed',passed);
 assert(!failures.length,failures.join('\n'));
})().catch(e=>{console.error(e);process.exitCode=1});
