const fs=require('fs'),path=require('path'),assert=require('assert');
const {chromium}=require('playwright');
const assets=path.resolve('assets');
const read=x=>fs.readFileSync(x,'utf8');
const prev=read('tests/browserfixture.js');
const spec=prev.slice(prev.indexOf(' const test='),prev.indexOf(' const get='));
const old=prev.replace("const status=parent.document.querySelector('#status');","const status=document.createElement('output');status.id='status';document.body.append(status);")
 .replace("if(action==='discard')","if(action==='abandon'){receive('abandoned',state());} if(action==='discard')");
const mock=spec+`
test[1].extras=[{id:'d'.repeat(32),label:'历年证书',revision:true,pages:1,ext:'jpg',created:1900}];
test[0].stage='高中';test[3].stage='大学';
let testPacks=[];
const st=()=>({items:JSON.parse(JSON.stringify(test)),packs:testPacks,health:{time:1800000000000,dirty:2,interval:30}});
window.log=[];
window.MedalBook={post(a,body){
 let d=JSON.parse(body);log.push({a,...d});
 if(a==='ready')receive('init',st());
 if(a==='prefs')receive('prefs',d);
 if(a==='pin'){const x=test.find(v=>v.id===d.id);x.pinned=!x.pinned;receive('pinned',st());}
 if(a==='activate'){let x=test.find(x=>x.id===d.id);x.activeFile=d.file;x.displayId=d.file;x.checkedVersion=true;x.versionLabel='历年证书';x.expires=d.expires;receive('side',st());}
 if(a==='tag'){test.filter(x=>d.ids.includes(x.id)).forEach(x=>x.category=d.category);receive('tagged',st());}
 if(a==='audit')receive('audit',{checked:7,bad:[]});
 if(a==='poster')receive('done','完成');
 if(a==='restore')receive('recovery',{added:1,same:3,changes:[{name:'私密档案',id:test[2].id,from:'2027-05-01',to:'2031-05-01',fields:['back','valid','note'],values:{note:['本机新备注','旧备注'],valid:['2027-05-01','2031-05-01']}}]});
 if(a==='applyRestore')receive('restored',st());
 if(a==='pack'){testPacks=[{...d,id:'a'.repeat(32)}];receive('packs',st());}
 if(a==='previewPage')receive('pageReady',{request:d.request,bytes:60157,token:Math.random().toString().slice(2)});
 if(a==='register')receive('register',{kind:'id',id:'f'.repeat(32),textOnly:true,review:true,name:'个人证件'});
 if(a==='save'){test.unshift({...d,textOnly:true,bytes:0});receive('saved',st());}
 if(a==='keep'||a==='abandon')receive(a==='keep'?'kept':'abandoned',st());
 if(a==='typing')receive('drafted',d);
 if(a==='doc')receive('done','已导出文件');
}};
`;
const art=fs.readFileSync('work/qa/sample.jpg');
let b,p,fails=[],tests=0;
function ok(cond,desc){assert(cond,desc);tests++}
async function run(width,height){
 p=await b.newPage({viewport:{width,height},deviceScaleFactor:1,isMobile:true,hasTouch:true});
 p.setDefaultTimeout(3300);
 p.on('pageerror',e=>{console.error(e.message);fails.push(e.message)});
 await p.route(/shelf\.invalid/,r=>{
  const url=new URL(r.request().url()),name=url.pathname.slice(1);
  if(name==='mock.js')return r.fulfill({contentType:'application/javascript',body:url.search==='?album'?old:mock});
  if(name==='index.html')return r.fulfill({contentType:'text/html; charset=utf-8',body:read(assets+'/index.html').replace('<script src="book.js">','<script src="mock.js'+url.search+'"></script><script src="book.js">')});
  if(/^(thumb|view|proof)\//.test(name))return r.fulfill({contentType:'image/jpeg',body:art});
  if(['book.css','plus.css','ribbon.svg','album.svg','book.js','plus.js','life.css','life.js','gallery.js','gallery.css'].includes(name))return r.fulfill({path:assets+'/'+name});
  r.abort();
 });
 const click=async(a,n=0)=>p.locator('[data-do="'+a+'"]').nth(n).click();
 const many=async(...actions)=>{for(const a of actions)await click(a)};
 const checkUI=async(label)=>{
  await p.waitForTimeout(240);let over=await p.evaluate(()=>document.documentElement.scrollWidth>innerWidth+1||!!document.querySelector('.sheet')&&document.querySelector('.sheet').scrollWidth>document.querySelector('.sheet').clientWidth+2);
  ok(!over,'overflow '+label);
  if(width===360||label==='preview')await p.screenshot({path:'work/v48/'+label+width+'.png'});
 };
 const last=async a=>p.evaluate(a=>log.filter(x=>x.a===a).at(-1),a);
 if(width===360){
  await p.goto('https://shelf.invalid/index.html?album');
  let res=await p.textContent('#status');console.log(res);ok(res.includes('21'),'existing QA '+res);
 }
 await p.goto('https://shelf.invalid/index.html?new');
 await checkUI('home');
 await many('me','about');await checkUI('about');
 ok((await p.innerText('.zeMark')).includes('ZeMedalBook'),'branded offline about');
 await click('privacyInfo');await checkUI('privacy');
 ok((await p.innerText('.zeInfo')).includes('撤销')&&(await p.innerText('.zeInfo')).includes('永久删除'),'permission and deletion instructions');
 await p.locator('#overlay [data-do="about"]').click();await click('usageInfo');await checkUI('usage');
 ok((await p.innerText('.zeInfo')).includes('只校验'),'verify backup before retiring device');
 await p.locator('#overlay [data-do="about"]').click();await click('licenseMenu');await checkUI('licenses');
 const notices=['project','components','paddle','rapid','runtime','notices'];
 ok(await p.locator('[data-do="noticePage"]').count()===notices.length,'all packaged notices discoverable');
 for(let i=0;i<notices.length;i++){
  await click('noticePage',i);
  const req=await last('licenseText');
  ok(req.name===notices[i],'notice key');
  await p.evaluate(key=>{
   receive('licenseText',{name:key,text:'<b>Ze</b> '+ 'A'.repeat(150)});
   receive('licenseText',{name:'stale',text:'ignore'});
  },req.name);
  ok((await p.textContent('#noticeText')).startsWith('<b>Ze</b>')&&!(await p.locator('#noticeText b').count()),'license rendered as plain text');
  await click('licenseMenu');
 }
 await many('dismiss','home');
 await p.evaluate(()=>receive('licenseText',{name:'project',text:'late'}));
 ok(!await p.locator('#noticeText').count(),'closed license stays closed');
 const privacy=await p.evaluate(()=>{
  const oldHolder=items[2].holder;
  items[2].holder='隐藏姓名';items[2].location='隐藏位置';items[6].review=true;items[6].holder='待校对姓名';
  library();filters();
  const names=[...document.querySelectorAll('.sheet option')].map(o=>o.textContent);
  dismiss();detail(items[0].id);edit(current(),false);
  Object.defineProperty(document,'hidden',{value:true,configurable:true});
  document.dispatchEvent(new Event('visibilitychange'));
  let noEdits=log.filter(x=>x.a==='typing').length;
  document.querySelector('#name').value='后台临时草稿';
  document.dispatchEvent(new Event('visibilitychange'));delete document.hidden;
  const hasEdits=log.filter(x=>x.a==='typing').length;
  receive('init',st());
  return [names,noEdits,hasEdits];
 });
 ok(!privacy[0].some(x=>/隐藏姓名|隐藏位置|待校对姓名/.test(x)),'private filters');
 ok(privacy[1]===0&&privacy[2]===1,'visibility flush only when changed');
 await p.evaluate(()=>receive('recovery',{added:0,same:2,repairs:1,changes:[],packs:0}));
 await checkUI('repair');
 ok(await p.isEnabled('[data-do=applyRestore]'),'repair-only backup');
 await p.uncheck('#repairFiles');ok(await p.isDisabled('[data-do=applyRestore]'),'opt out of repairs');
 await p.check('#repairFiles');await click('applyRestore');ok((await last('applyRestore')).repair===true,'repair choice');
 await p.evaluate(()=>receive('audit',{checked:3,bad:[items[0].id],damaged:1,repairable:1}));
 ok(await p.locator('[data-do=repairMenu]').count()===1,'backup restore after audit');
 await click('rebuild');ok((await last('audit')).rebuild===true,'thumbnail rebuild');await click('dismiss');

 await many('backupMenu','restore');
 await checkUI('restore');
 await p.check('.compare input.every');await p.uncheck('.compare .one[value=note]');await click('applyRestore');ok((await last('applyRestore')).accept[0].pick.join(',')==='back,valid','recovery acceptance');
 await many('backupMenu','restore','dismiss');ok(!!await last('cancelRestore'),'dismiss preview');
 await many('packs','newPack');
 await p.fill('#packName','求职材料');await many('packAdd','packAdd','moveDown');
 await checkUI('packs');await click('packSave');ok((await last('pack')).ids[0].endsWith('2'),'sort');
 await many('openPack','packUse');await p.selectOption('#mode','pdf');
 await p.selectOption('#limit','2');await p.fill('#watermark','仅供入学审核');
 await p.check('#acknowledge');await checkUI('options');await click('saveDoc');
 await p.waitForSelector('#rendered:visible');await checkUI('preview');
 const box=await p.locator('#rendered').boundingBox();
 await p.mouse.move(box.x+box.width*.12,box.y+box.height*.47);await p.mouse.down();await p.mouse.move(box.x+box.width*.56,box.y+box.height*.61,{steps:4});await p.mouse.up();
 await p.waitForFunction(()=>window.log.filter(x=>x.a==='previewPage').length>=2&&document.querySelector('#rendered')?.style.visibility==='visible');
 let a=await last('previewPage'),m=Object.values(a.marks)[0][0];console.log('box',m);ok(Math.abs(m[0]-1200)<90&&Math.abs(m[1]-4700)<100,'normalized mask');
 await click('confirmPage');await p.waitForSelector('#rendered:visible');await click('confirmPage');await p.waitForSelector('#rendered:visible');await click('confirmPage');
 a=await last('doc');ok(a.mode==='pdf'&&a.limit===2&&a.watermark==='仅供入学审核'&&a.checked&&a.ids.length===2&&Object.keys(a.marks).length===1,'checked export data');
 await click('wall');await checkUI('wall');
 ok(await p.locator('.displayAward').count()===4,'public awards only');
 await click('pin',1);ok(await p.locator('.pin.set').count()===1,'pinned');
 await click('wallMode',2);ok(await p.locator('.list article').count()===4,'list');
 await click('wallYear',1);await checkUI('annual');
 await many('posterSetup','makePoster');await p.waitForSelector('.posterScroll img');
 await click('savePoster');a=await last('poster');ok(a.jpg.length>3000&&!a.ids.some(id=>id.endsWith('3')),'poster');
 if(width===360)fs.writeFileSync('work/v48/poster.jpg',Buffer.from(a.jpg,'base64'));
 await click('posterSetup');await p.check('#posterPhotos');await click('makePoster');await p.waitForSelector('.posterScroll img');await click('savePoster');
 ok((await last('poster')).jpg.length>10000,'photo poster');
 await click('appearance');await p.locator('label.swatch').nth(4).click();await click('saveLook');await checkUI('dark');
 await many('back','me','enrollment');await p.fill('#enter2','2025');await click('saveYears');
 await many('audit','dismiss','library');await click('detail',0);await click('edit');
 await p.locator('#education').evaluate(e=>e.open=true);
 ok((await p.inputValue('#gradeYear'))==='高一'&&(await p.inputValue('#term'))==='下学期','school term');
 await p.fill('#gradeYear','自定义');await p.fill('#date','2026-10-10');ok(await p.inputValue('#gradeYear')==='自定义','retain manual');
 await p.fill('#location','书架');await p.locator('.expand').nth(1).evaluate(e=>e.open=true);await p.fill('#story','测试心得');await many('back','keep');
 ok((await last('keep')).location==='书架'&&(await last('keep')).story==='测试心得','history saved');
 await many('back','choose','selectAll','bulkTag');await p.fill('#category','新标签');await click('tagAll');await click('dismiss');ok((await last('tag')).ids.length===7,'tag');
 await click('detail',1);await many('versions');await click('version',1);await p.fill('#vExpires','2031-06-30');await click('activate');
 ok((await last('activate')).file==='d'.repeat(32),'switch current');
 await click('single');await p.selectOption('#mode','xlsx');await p.check('#includePlace');await click('saveDoc');
 a=await last('doc');ok(a.location&&a.mode==='xlsx'&&a.sources[0]==='d'.repeat(32),'xlsx active');
 await click('single');await p.selectOption('#mode','pdf');await p.check('#addIndex');await click('saveDoc');await p.waitForSelector('#rendered:visible');
 ok((await last('previewPage')).index===true&&(await last('previewPage')).item===0,'toc');
 await many('dismiss','back','me','appearance');await p.locator('label.swatch').first().click();await click('saveLook');
 await many('library');await click('detail',1);ok(await p.locator('.files').count(),'attachments');await many('openFile','closeZoom','moreFile');
 await p.fill('#fileLabel','续证版本');await p.selectOption('#fileRole','revision');await click('attachPick');ok((await last('pick')).revision,'version');
 await click('back');await click('detail',2);await many('privateCopy','saveDoc');await p.waitForSelector('#rendered:visible');await click('confirmPage');
 ok((await last('doc')).privateCopy===true,'protected single');
 await many('back','stats');await click('growth',1);
 ok(await p.locator('.timeline button').count()===1,'stage filter');
 await many('add','register');ok(await p.locator('.editpic').count()===0,'text only');
 await p.fill('#name','学生证');await p.fill('#expires','2030-01-31');await p.selectOption('#remind','提前 60 天');
 await p.waitForTimeout(450);ok((await last('typing')).name==='学生证','autosave');await click('save');await click('detail');
 ok(await p.locator('.noPhoto').count()&&!(await p.locator('[data-do="export"]').count()),'no hidden file export');
 await many('back','library');await click('detail',1);await many('edit');await p.fill('#name','继续填写');await many('back','keep');ok((await last('keep')).name==='继续填写','keep');
 ok(fails.length===0,'runtime errors');
 console.log('PASS',width,tests);
 await p.close();
}
(async()=>{try{b=await chromium.launch({channel:'chrome',headless:true});await run(360,758);await run(320,640);await run(412,875)}catch(e){console.log(e);if(p&&!p.isClosed())await p.screenshot({path:'work/v48/fail.png'});process.exitCode=1}finally{await b?.close()}})();
