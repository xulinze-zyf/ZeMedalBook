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
  const link=p.locator('[data-do="group"]').filter({hasText:'即将到期或已过期'});
  ok((await link.textContent()).includes('1 份'),'reminder count');
  await link.click();
  const count=await p.evaluate(()=>rows().length);
  await p.evaluate(()=>{home();detail(items[0].id);});
  await click('single');await p.selectOption('#mode','pdf');await p.fill('#watermark','测试专用');
  await click('saveDoc');await p.waitForSelector('#rendered:visible');
  const rect=await p.locator('#rendered').boundingBox();
  await p.mouse.move(rect.x+.2*rect.width,rect.y+.3*rect.height);await p.mouse.down();
  await p.mouse.move(rect.x+.7*rect.width,rect.y+.6*rect.height);await p.mouse.up();
  await p.waitForSelector('#rendered:visible');
  await click('confirmPage');
  const after=await p.evaluate(()=>({retained:!!packet&&!overlay.hidden,marks:packet&&Object.keys(packet.marks).length,busy:!busy.hidden,doc:actions.find(a=>a.action==='doc')}));
  console.log('width',width,'due rows',count,'mask retained after cancel',after.retained,after.marks);
  if(process.env.BASELINE)return;
  ok(count===1,'home reminder opens matching entries only');
  ok(after.retained&&!after.busy&&after.marks===1,'cancel retains masks and allows retry');
  ok(after.doc.watermark==='测试专用'&&after.doc.checked,'verified watermark');
  await p.evaluate(()=>window.result='error');await click('confirmPage');
  ok(await p.evaluate(()=>!!packet&&busy.hidden&&!overlay.hidden),'write failure permits retry');
  await p.evaluate(()=>window.result='done');await click('confirmPage');
  const docs=await p.evaluate(()=>actions.filter(x=>x.action==='doc'));
  ok(docs.length===3&&docs.every(x=>JSON.stringify(x)===JSON.stringify(docs[0])),'retry keeps identical marks and metadata');
  ok(await p.evaluate(()=>!packet&&overlay.hidden),'release on success');
  await p.evaluate(()=>{window.result='cancel';detail(items[0].id);});
  await click('single');await p.selectOption('#mode','xlsx');await p.check('#includePlace');await click('saveDoc');
  ok(await p.evaluate(()=>!overlay.hidden&&$('#mode').value==='xlsx'&&$('#includePlace').checked),'spreadsheet options survive cancel');
  await p.evaluate(()=>window.goBack());
  ok(await p.evaluate(()=>!packet&&overlay.hidden),'explicit close clears session');
  await p.evaluate(()=>{home();detail(items[4].id);});await click('edit');
  ok(await p.locator('#type').isDisabled(),'private review stays protected');
  await p.evaluate(()=>{suggestResult({raw:'模拟内容',fields:{kind:'award',name:'测试'}});});
  ok(await p.evaluate(()=>typeKey()==='id'),'OCR cannot reclassify private import');
  await p.evaluate(()=>{home();group('due');});
  ok(await p.evaluate(()=>rows().length===3),'general validity still accessible');
  await p.evaluate(()=>{home();detail(items[3].id);$('#name').value='临时校对名';$('#name').dispatchEvent(new Event('input',{bubbles:true}));$('[data-do="remove"]').click();$('[data-do="doTrash"]').click();});
  const result=await p.evaluate(()=>actions.slice(-2));
  ok(result[0].action==='typing'&&result[0].name==='临时校对名'&&result[1].action==='trash','pending review edit flushed before trash');
  ok(failures.length===0,JSON.stringify(failures));
 }finally{await browser.close()}
}
(async()=>{await run(360);if(!process.env.BASELINE){await run(320);await run(412);}console.log('interaction assertions',passed);})().catch(e=>{console.error(e);process.exitCode=1});
