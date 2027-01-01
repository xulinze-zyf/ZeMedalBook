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


   window.actions=[];window.roots=[];window.testCount=165;window.tokenCounter=0;
   window.savedCols=3;window.holdResult=false;window.missing=false;window.err=false;
   window.MedalBook={post(action,raw){
    const d=JSON.parse(raw);actions.push({action,...d});
    function reply(e,m){setTimeout(()=>receive(e,m),e==='pdfFolderChange'?80:2);}
    if(action==='ready')return receive('init',{items:rows,packs:[],health:{}});
    if(action==='galleryOpen')return reply('galleryIndex',{seq:d.seq,state:'need',partialSupported:true});
    if(action==='pdfLayout')window.savedCols=d.columns;
    if(action==='pdfBrowse'){
     if(holdResult)return;
     if(window.err){window.err=false;return reply('pdfFolderError',d.seq);}
     const token=String(++tokenCounter).padStart(32,'0');
     const files=roots.length?Array.from({length:testCount},(_,i)=>{
      const n=i+1,name=['学校科技节一等奖.pdf','英语四级成绩单.pdf','志愿服务证明.pdf','毕业证书.pdf','读书节获奖证书.pdf','竞赛证书 <b>甲</b>.pdf'][i]||('资格证 '+n+'.pdf');
      return {id:i,ref:'doc'+i,groups:[roots[i%roots.length].key],folder:i%3===1?'考试成绩':'',size:251461,
       name,modified:1765000000000-i*1234567,blocked:i===8};
     }).filter(f=>!missing||f.id!==2):[];
     for(let i=0;i===0||i<files.length;i+=120)reply('pdfCatalog',{seq:d.seq,token,columns:window.savedCols,folders:i===0?roots:null,files:files.slice(i,i+120),last:i+120>=files.length});
    }
    if(action==='pdfConnect'){
     roots.push({key:'R'+roots.length,name:roots.length?'培训机构':'学校证书'});
     reply('pdfFolderChange','已记住文件夹');
    }
    if(action==='pdfDisconnect'){roots=roots.filter(r=>r.key!==d.key);reply('pdfFolderChange','已移除文件夹授权');}
    if(action==='pdfSystem')reply('cancel',null);
    if(action==='pdfFolderImport'){
     if(window.failImport){window.failImport=false;return reply('error','读取失败');}
     if(d.privateImport||d.back||d.ids.length===1)return reply('draft',{id:'9'.repeat(32),ext:'pdf',name:'示例',pages:1,kind:'award'});
     reply('batch',{items:rows,ids:[],message:''});
    }
   }};
  },model);
  await p.route('**/*',r=>{
   let u=new URL(r.request().url()),f=u.pathname.slice(1);
   if(u.hostname!=='shelf.invalid')return r.abort();
   if(/^(thumb|view|proof|pdfview|pdffile)\//.test(f))return r.fulfill({body:art,contentType:'image/jpeg'});
   if(/^(index\.html|(?:book|life|plus|gallery)\.(?:js|css)|(?:album|ribbon)\.svg)$/.test(f))return r.fulfill({path:path.join(app,'assets',f)});
   return r.abort();
  });
  const button=a=>p.locator('[data-do="'+a+'"]:visible').first();
  const click=a=>button(a).click();
  await p.goto('https://shelf.invalid/index.html');

  const back=()=>p.evaluate(()=>window.goBack());
  const last=a=>p.evaluate(a=>actions.filter(x=>x.action===a).at(-1),a);

  const shot=async key=>{if(process.env.PDF_ART){await p.waitForTimeout(180);await p.screenshot({path:path.join(process.env.PDF_ART,key+width+'.png')});}};
  const available=()=>p.waitForSelector('#shelfWindow .shelfFile');
  const ready=()=>p.waitForSelector('#busy',{state:'hidden'});
  // The old tiles remain visible until the folder change callback starts a new scan.
  const refreshed=async count=>{
   await ready();
   await p.waitForFunction(n=>document.querySelector('#shelfGroup').options.length===n+1,count);
   await available();
  };
  const tile=i=>p.locator('.shelfTile[data-ref=doc'+i+'] .shelfFile');
  const external=()=>p.evaluate(()=>actions.filter(d=>['pick','pdfSystem','pdfConnect','pdfMore','pdfPick'].includes(d.action)).length);
  const imported=async()=>{await ready();return last('pdfFolderImport');};
  const fits=()=>p.evaluate(()=>[document.documentElement,document.querySelector('#pdfBrowser'),document.querySelector('#shelfWindow')].every(node=>node.scrollWidth<=node.clientWidth+1));
  await click('add');await click('pdfPick');await button('shelfAdd').waitFor();
  ok(await external()===0,'initial tap never launches external intent');
  ok(await p.locator('#pdfBrowser').isVisible()&&await button('shelfSystem').isVisible(),'local empty state');
  await shot('first');
  await click('shelfAdd');await refreshed(1);
  ok(await external()===1,'tree picker only on explicit request');
  ok(await p.locator('#shelfTotal').innerText()==='共 165 份','multi-block loading');
  ok(await fits(),'default layout fits');
  await tile(0).click();await tile(2).click();await shot('shelf');
  ok((await button('shelfImport').innerText())==='导入 2 份','multi-select');
  ok(await tile(8).isDisabled(),'oversized blocked');
  ok(!await p.locator('.shelfLabel b b').count(),'escape title');
  await click('shelfZoom');ok((await p.locator('.viewer img').getAttribute('src')).endsWith('/0/large'),'zoom cover');
  ok(await p.locator('#counter').innerText()==='1 / 164','skip blocked PDF in browse sequence');
  await p.keyboard.press('ArrowRight');
  ok((await p.locator('.viewer img').getAttribute('src')).endsWith('/1/large'),'next document');
  ok((await p.locator('.viewer .top').innerText()).includes('英语四级成绩单.pdf'),'name tracks preview');
  await p.locator('.photoChoose').click();
  ok(await tile(1).getAttribute('aria-pressed')==='true','select visible document from preview');
  await p.locator('.photoChoose').click();await click('prev');
  await p.locator('.photoChoose').click();await back();
  ok(await tile(0).getAttribute('aria-pressed')==='false','revoke from preview');
  await p.fill('#shelfQuery','成绩单');ok(await p.locator('.shelfFile').count()===1,'filename search');
  await click('shelfZoom');
  ok(!await p.locator('#counter').count()&&(await p.locator('.viewer img').getAttribute('src')).endsWith('/1/large'),'respect filtered documents');
  await back();
  await tile(1).click();await p.fill('#shelfQuery','考试成绩');
  ok(await p.locator('.shelfFile').count()===55,'subdirectory search');
  await p.fill('#shelfQuery','notfound');await click('shelfReset');
  await click('shelfSelected');ok(await p.locator('.shelfFile').count()===2,'selected only across search');
  await click('shelfSelected');
  for(const n of ['4','5','1','3']){
   await p.selectOption('#shelfLayout',n);ok(await fits(),'fits layout '+n);
   if(n==='1')await shot('list');
  }
  await p.selectOption('#shelfOrder','old');ok(await tile(164).isVisible(),'oldest first');
  await p.selectOption('#shelfOrder','new');
  for(let i=0;i<3;i++){await p.evaluate(()=>{const list=document.querySelector('#shelfWindow');list.scrollTop=list.scrollHeight;});await p.waitForTimeout(100);}
  ok(await tile(164).isVisible(),'last result reachable');
  await click('shelfManage');await click('shelfAdd');await refreshed(2);
  ok(await external()===2,'explicit add from management');
  await p.selectOption('#shelfGroup','R1');
  ok(await p.locator('#shelfTotal').innerText()==='共 82 份','root filter');
  await tile(3).click();
  await click('shelfSystem');await click('shelfSwitch');await ready();
  ok(await external()===3&&await button('shelfImport').innerText()==='导入 3 份','cancel external retains choices');
  await p.evaluate(()=>{window.missing=true;receive('pauseDraft',null);receive('resumeDraft',null);});await available();
  ok(await button('shelfImport').innerText()==='导入 2 份','refresh drops unavailable file');
  await p.evaluate(()=>window.failImport=true);await click('shelfImport');await ready();
  ok(await p.locator('#pdfBrowser').isVisible(),'failed read keeps UI');
  await click('shelfImport');const batch=await imported();
  ok(batch.ids.join()==='1,3'&&!await p.locator('#pdfBrowser').count(),'only selected paths passed to archive');
  await p.evaluate(()=>home());await click('add');await click('pdfPick');await available();
  ok(await external()===3,'second open after grant uses no system intent');
  await click('shelfManage');await click('shelfForget');await back();
  ok(!(await last('pdfDisconnect')),'cancel removal');
  await click('shelfManage');await click('shelfForget');await click('shelfRemove');await refreshed(1);
  ok(await p.evaluate(()=>roots.length===1),'confirmed disconnect');
  await back();await p.locator('#pdfBrowser').waitFor({state:'detached'});
  await click('add');await click('privateMenu');await click('privatePdf');await available();
  await tile(0).click();await tile(3).click();await click('shelfImport');const priv=await imported();
  ok(priv.privateImport&&priv.ids.join()==='3','identity front single');
  await p.evaluate(()=>detail(items[4].id));await click('addBack');await click('backPdf');await available();
  await tile(0).click();await click('shelfImport');const rear=await imported();
  ok(rear.back===model[4].id&&rear.ids.length===1,'back-side single');
  await p.evaluate(()=>detail(items[0].id));await click('moreFile');await p.fill('#fileLabel','新版本');await p.selectOption('#fileRole','revision');
  await click('attachPdf');await available();await back();
  ok(await p.inputValue('#fileLabel')==='新版本'&&await p.inputValue('#fileRole')==='revision','attachment context retained');
  await click('attachPdf');await available();await tile(4).click();await click('shelfImport');const att=await imported();
  ok(att.attach==='新版本'&&att.revision&&att.back===model[0].id,'attachment destination');
  await p.evaluate(()=>{items=[];home();window.err=true;});await click('pdfPick');await button('shelfReload').waitFor();
  await p.waitForFunction(()=>document.querySelector('#shelfEmpty').innerText.includes('暂时无法'));
  await click('shelfReload');await available();ok(await external()===3,'all ordinary entry points stay in-app');
  await p.selectOption('#shelfLayout','4');
  await tile(0).click();await back();await click('shelfQuit');
  ok(!await p.locator('#pdfBrowser').count(),'exit without importing');
  await click('gallery');await p.locator('[data-ga=pdf]').click();await available();
  ok(await external()===3,'switching from gallery opens app PDF selector only');
  ok(await p.inputValue('#shelfLayout')==='4','column setting persists across openings');
  ok(await fits(),'gallery to PDF layout');await back();
  await p.evaluate(()=>window.holdResult=true);await click('pdfPick');await back();
  await p.evaluate(()=>receive('pdfCatalog',{seq:999,folders:[],token:'old',files:[],last:true}));
  ok(!await p.locator('#pdfBrowser').count(),'late result ignored');
  ok(!failures.length,JSON.stringify(failures));
  console.log('Folder browser PASS',width,passed);
 }finally{await browser.close();}
}
(async()=>{for(const w of (process.env.WIDTH?[Number(process.env.WIDTH)]:[360,320,412]))await run(w);})().catch(e=>{console.error(e);process.exitCode=1});
