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
  await p.evaluate(()=>{
   const x=items[3];x.pages=3;x.ext='pdf';x.displayId='a'.repeat(32);
   detail(x.id);
  });
  await click('scan');
  await p.selectOption('#whichPage','1');
  const check=await p.evaluate(()=>{
   const stale={id:editing.id,source:editing.displayId,turn:0,fix:'',page:0,raw:'旧页原文',fields:{name:'错误的旧页标题'}};
   receive('scan',stale);
   return {image:$('.editpic .pic img').getAttribute('src'),name:$('#name').value,wasCanceled:actions.some(x=>x.action==='cancelScan')};
  });
  console.log('page switch',width,check);
  if(process.env.BASELINE)return;
  ok(check.image==='view/'+'a'.repeat(32)+'/1','page two preview uses active version');
  ok(check.name==='还未校对'&&check.wasCanceled,'stale OCR ignored');
  await click('scan');
  ok(await p.evaluate(()=>actions.filter(x=>x.action==='scan').at(-1).page===1),'scan selected page');
  await p.evaluate(()=>receive('scan',{id:editing.id,source:editing.displayId,turn:0,fix:'',page:1,raw:'第2页内容',fields:{name:'第二页证书'}}));
  ok(await p.inputValue('#name')==='第二页证书','correct page applied');
  await click('seeRaw');
  ok(await p.evaluate(()=>$('.sheet').textContent.includes('第 2 页')&&$('.sheet').textContent.includes('第2页内容')),'raw text page label');
  await p.evaluate(()=>dismiss());await click('zoom');
  ok(await p.evaluate(()=>$('.viewpic img').src.endsWith('/1')),'zoom opens same page');
  await click('next');await click('closeZoom');
  ok(await p.evaluate(()=>$('#whichPage').value==='2'&&$('.editpic .pic img').src.endsWith('/2')),'zoom page selection propagated');
  ok(await p.evaluate(()=>$('#suggestions').hidden&&!scanFields&&rawText===''),'stale suggestions cleared');
  await click('scan');await click('rotate');
  await p.evaluate(()=>receive('scan',{id:editing.id,source:editing.displayId,turn:0,fix:'',page:2,raw:'过期角度',fields:{name:'错误方向'}}));
  ok(await p.evaluate(()=>$('#suggestions').hidden&&$('#name').value==='第二页证书'),'old rotation cannot apply');
  await p.evaluate(()=>{home();items[3].scanPage=2;items[3].scanned=123;detail(items[3].id);});
  ok(await p.evaluate(()=>$('#whichPage').value==='2'&&$('.editpic .pic img').src.endsWith('/2')),'return to last recognized page');
  await p.evaluate(()=>{home();delete items[3].scanPage;detail(items[3].id);});
  ok(await p.evaluate(()=>$('#whichPage').value==='0'&&$('.editpic .pic img').src.includes('/thumb/')),'legacy record defaults to first page');
  await p.evaluate(()=>{home();items[0].pages=3;items[0].ext='pdf';items[0].displayId='b'.repeat(32);detail(items[0].id);});
  await click('single');await p.selectOption('#mode','pdf');await click('saveDoc');
  await p.waitForSelector('#rendered:visible');
  await click('pageNext');await p.waitForSelector('#rendered:visible');
  const rect=await p.locator('#rendered').boundingBox();
  await p.mouse.move(rect.x+.1*rect.width,rect.y+.35*rect.height);await p.mouse.down();
  await p.mouse.move(rect.x+.8*rect.width,rect.y+.5*rect.height);await p.mouse.up();
  await p.waitForSelector('#rendered:visible');
  await click('confirmPage');await p.waitForSelector('#rendered:visible');
  ok(await p.evaluate(()=>!actions.some(x=>x.action==='doc')&&packet.current===2),'requires every page');
  await click('confirmPage');
  const sent=await p.evaluate(()=>actions.filter(x=>x.action==='doc').at(-1));
  ok(sent.checked&&sent.sources[0]==='b'.repeat(32)&&Object.keys(sent.marks).join()==='b'.repeat(32)+'-1','mask belongs to second page of active version');
  ok(failures.length===0,JSON.stringify(failures));
 }finally{await browser.close()}
}
(async()=>{await run(360);if(!process.env.BASELINE){await run(320);await run(412);}console.log('page assertions',passed);})().catch(e=>{console.error(e);process.exitCode=1});
