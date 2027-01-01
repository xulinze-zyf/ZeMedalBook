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
  p.on('pageerror',e=>{console.error(e.message);failures.push(e.message);});p.setDefaultTimeout(3500);
  await p.addInitScript(rows=>{

   window.actions=[];window.cancelNext=false;window.errorOnce=false;
   let files=[],token='';let single=false;
   const emit=(e,x)=>setTimeout(()=>receive(e,x),4);
   window.MedalBook={post(action,raw){
    let d=JSON.parse(raw);actions.push({action,...d});
    if(action==='pdfBrowse')return emit('pdfCatalog',{seq:d.seq,token:'temp',files:[],folders:[],last:true});
    if(action==='ready')return receive('init',{items:rows,packs:[],health:{}});
    if(action==='pdfSystem'||action==='pdfMore'){
     if(cancelNext){cancelNext=false;return emit('cancel',null);}
     if(action==='pdfSystem'){
      token=String(actions.length).padStart(32,'0');single=!!(d.back||d.privateImport);
      files=[{id:0,name:'全国青少年科技创新大赛获奖证书.pdf',size:204832}];
      if(!single&&!window.onlyOne)files.push({id:1,name:'志愿服务时长证明_2026.pdf',size:5298271},
      {id:2,name:'英语四级成绩单.pdf',size:-1},{id:3,name:'培训证书 <b>甲</b>.pdf',size:1024},
      {id:4,name:'超大文件.pdf',size:90000000,blocked:true},{id:5,name:'空白.pdf',size:0,blocked:true});
     }else if(!window.repeat)files.push({id:files.length,name:'补选的毕业证书.pdf',size:19382});
     emit('pdfReview',{files:structuredClone(files),token,single});
    }
    if(action==='pdfImport'){
     if(window.errorOnce){window.errorOnce=false;emit('error','请重新选择');return;}
     if(d.ids.length===1)emit('draft',{id:'9'.repeat(32),ext:'pdf',pages:1,kind:'award',name:'奖状示例',turn:0,created:123});
     else emit('batch',{items:rows,ids:[],message:'已收录'});
    }
   }};
  },model);
  await p.route('**/*',r=>{
   let u=new URL(r.request().url()),f=u.pathname.slice(1);
   if(u.hostname!=='shelf.invalid')return r.abort();
   if(/^(thumb|view|proof|pdfview)\//.test(f))return r.fulfill({body:art,contentType:'image/jpeg'});
   if(/^(index\.html|(?:book|life|plus|gallery)\.(?:js|css)|(?:album|ribbon)\.svg)$/.test(f))return r.fulfill({path:path.join(app,'assets',f)});
   return r.abort();
  });
  const button=a=>p.locator('[data-do="'+a+'"]:visible').first();
  const click=a=>button(a).click();
  await p.goto('https://shelf.invalid/index.html');

  const back=()=>p.evaluate(()=>window.goBack());
  const last=a=>p.evaluate(a=>actions.filter(x=>x.action===a).at(-1),a);
  const input=i=>p.locator('#pdfList input[value="'+i+'"]');
  const shot=async key=>{if(process.env.PDF_ART)await p.screenshot({path:path.join(process.env.PDF_ART,key+width+'.png')});};
  const ready=()=>p.waitForSelector('#busy',{state:'hidden'});
  const fits=()=>p.evaluate(()=>{
   let b=document.querySelector('[data-do=pdfSubmit]').getBoundingClientRect(),l=document.querySelector('#pdfList');
   return b.bottom<=innerHeight+1&&l.scrollWidth<=l.clientWidth+1&&l.clientHeight>45;
  });
  await click('add');await p.waitForTimeout(280);await shot('add');
  ok(await button('pick').isVisible()&&await button('pdfPick').isVisible(),'both file routes');
  await p.evaluate(()=>window.cancelNext=true);await click('pdfPick');await click('shelfSystem');await ready();
  ok(await button('shelfSystem').isVisible()&&!await p.locator('#pdfList').count(),'cancel returns to in-app picker');
  await click('shelfSystem');await p.waitForSelector('#pdfList');await p.waitForTimeout(290);await shot('review');
  ok(await fits(),'review fits screen');
  ok(await input(0).isChecked()&&await input(2).isChecked(),'available PDF preselected');
  ok(await input(4).isDisabled()&&await input(5).isDisabled(),'oversize and zero disabled');
  ok((await button('pdfSubmit').innerText()).includes('4 份'),'selection count');
  ok(await p.locator('.pdfRow b b').count()===0,'name escaped');
  await input(1).uncheck();await p.fill('#pdfSearch','证书');
  ok(await p.locator('.pdfRow').count()===2,'search selected names');
  await click('pdfAll');ok((await button('pdfSubmit').innerText()).includes('1 份'),'current search only');
  await p.fill('#pdfSearch','无匹配结果');ok(await p.locator('.pdfNone').isVisible(),'clear no results');
  await p.fill('#pdfSearch','');
  await button('pdfZoom').click();ok((await p.locator('.viewer img').getAttribute('src')).endsWith('/0/large'),'preview first page');
  ok(await p.locator('#counter').innerText()==='1 / 4','blocked files not previewed');
  await click('next');
  ok((await p.locator('.viewer img').getAttribute('src')).endsWith('/1/large'),'switch PDF from system review');
  await p.locator('.photoChoose').click();ok(await input(1).isChecked(),'can include a PDF from preview');
  await p.locator('.photoChoose').click();
  await p.keyboard.press('ArrowLeft');ok(await p.locator('#counter').innerText()==='1 / 4','keyboard previous document');
  await back();ok(!await input(1).isChecked(),'preview preserves choices');
  await p.evaluate(()=>window.cancelNext=true);await click('pdfMore');await ready();
  ok(await input(2).isChecked()&&!await input(0).isChecked(),'cancel more preserved choices');
  await click('pdfMore');await ready();
  ok(await input(6).isChecked()&&!await input(0).isChecked(),'append without resetting');
  await p.evaluate(()=>window.repeat=true);await click('pdfMore');await ready();
  ok(await p.locator('.pdfRow').count()===7,'repeated selection ignored');
  await p.evaluate(()=>window.errorOnce=true);await click('pdfSubmit');await ready();
  ok(await input(2).isChecked()&&await input(6).isChecked(),'retry after read error');
  await click('pdfSubmit');await ready();
  ok((await last('pdfImport')).ids.join()==='2,6','only checked entries imported');
  ok(!await p.locator('#pdfList').count(),'success closes review');
  await p.evaluate(()=>home());
  await click('add');await click('privateMenu');await click('privatePdf');await click('shelfSystem');await ready();await p.waitForTimeout(285);await shot('single');
  ok((await last('pdfSystem')).privateImport&&!await button('pdfMore').count(),'private front single');
  ok(await fits(),'single review fits screen');
  await back();ok(!!await last('pdfClose'),'cancel releases session');
  await p.evaluate(()=>detail(items[4].id));await click('addBack');await click('backPdf');await click('shelfSystem');await ready();
  ok((await last('pdfSystem')).back===model[4].id,'certificate back destination');await back();
  await p.evaluate(()=>detail(items[0].id));await click('moreFile');await p.fill('#fileLabel','续证');await p.selectOption('#fileRole','revision');
  await click('attachPdf');await click('shelfSystem');await ready();const a=await last('pdfSystem');
  ok(a.attach==='续证'&&a.revision&&a.back===model[0].id,'attachment destination');await back();
  await p.evaluate(()=>{items=[];window.onlyOne=true;home();});await click('pdfPick');await click('shelfSystem');await ready();
  ok(await button('pdfMore').isVisible(),'can add more on first run');await click('pdfSubmit');await ready();
  ok(await p.evaluate(()=>page==='edit'&&editing.ext==='pdf'),'one PDF opens editor');
  ok(!failures.length,JSON.stringify(failures));
  console.log('PDF selection',width,passed);
 }finally{await browser.close();}
}
(async()=>{for(const w of (process.env.WIDTH?[Number(process.env.WIDTH)]:[360,320,412]))await run(w);})().catch(e=>{console.error(e);process.exitCode=1});
