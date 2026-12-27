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
    if(action==='previewPage'&&!window.holdProof)receive('pageReady',{request:d.request,token:String(d.request),bytes:1234});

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
  if(!process.env.BASELINE)await p.evaluate(()=>{window.extraTests=true;});
  const results=await p.evaluate(()=>{
   const snap=()=>({items:JSON.parse(JSON.stringify(items)),health:{},packs:[]});
   const click=a=>document.querySelector('[data-do="'+a+'"]').click();
   const type=t=>{$('#note').value=t;$('#note').dispatchEvent(new Event('input',{bubbles:true}));};
   const r={};
   const x=items[0];detail(x.id);click('star');
   if(busy.hidden){click('edit');type('新修改');}
   const edited=page==='edit';
   let ack=snap();ack.items[0].star=true;receive('star',ack);
   r.starInterrupt=edited&&(page!=='edit'||!$('#note')||$('#note').value!=='新修改');
   home();detail(items[1].id);click('archive');click('archive');
   r.archiveRequests=actions.filter(a=>a.action==='archive').length;
   busy.hidden=true;home();detail(items[0].id);click('edit');type('第一版');flushDraft();
   const req=actions.filter(a=>a.action==='typing').at(-1);
   type('第二版');receive('drafted',{id:req.id,seq:req.seq});
   r.staleAcknowledged=$('#draftState').textContent.includes('草稿已保存');
   clearTimeout(draftTimer);flushDraft();
   const n=actions.filter(a=>a.action==='typing').length;
   Object.defineProperty(document,'hidden',{value:false,configurable:true});
   document.dispatchEvent(new Event('visibilitychange'));
   r.retryOnReturn=actions.filter(a=>a.action==='typing').length-n;
   if(window.extraTests){
    const typing=()=>actions.filter(a=>a.action==='typing');
    const newer=typing().at(-1);
    r.retriedLatest=newer.seq>req.seq&&newer.note==='第二版';
    receive('draftError',req);
    r.oldErrorIgnored=!$('#draftState').textContent.includes('未保存');
    receive('drafted',newer);
    const count=typing().length;
    receive('resumeDraft',null);
    r.confirmedUnchanged=typing().length===count&&$('#draftState').textContent.includes('草稿已保存');
    type('刚输入还没有到时间');
    receive('pauseDraft',null);
    const pending=typing().at(-1);
    r.pausedEarly=pending.note==='刚输入还没有到时间'&&typing().length===count+1;
    receive('draftError',pending);
    r.failureVisible=$('#draftState').textContent.includes('未保存');
    receive('resumeDraft',null);
    const retried=typing().at(-1);
    r.retryFailure=retried.seq>pending.seq&&retried.note===pending.note;
    receive('drafted',retried);
    type('正式保存前');flushDraft();
    const old=typing().at(-1);
    click('save');receive('draftError',old);
    r.draftErrorIsolated=!busy.hidden;
    receive('saved',snap());
    const done=typing().length;
    receive('resumeDraft',null);
    r.noResurrection=typing().length===done&&page==='detail';
   }
   home();detail(items[0].id);
   const fresh=snap();fresh.items[0].scanned=123;fresh.items[0].hasRaw=true;
   receive('scan',{id:items[0].id,items:fresh.items,raw:'后来完成的识别',fields:{}});
   r.rawVisible=!!$('[data-do=raw]');
   items[0].writing={kind:'id'};detail(items[0].id);
   r.privateRawButton=!!$('[data-do=raw]');
   home();detail(items[1].id);click('edit');
   type('日期错误时也要保留');$('#date').value='2025-02-30';
   const typed=actions.filter(a=>a.action==='typing').length;
    const saves=()=>actions.filter(a=>a.action==='save').length;
    const before=saves();click('save');
    if(window.extraTests){
      const draft=actions.filter(a=>a.action==='typing').at(-1);
      r.invalidDateDraft=!!draft&&draft.note==='日期错误时也要保留'&&draft.date==='2025-02-30'&&saves()===before&&busy.hidden;
      $('#name').value='';type('未填名称的编辑也保留');click('save');
      const unnamed=actions.filter(a=>a.action==='typing').at(-1);
      r.unnamedDraft=!!unnamed&&unnamed.name===''&&unnamed.note==='未填名称的编辑也保留'&&saves()===before&&busy.hidden;
    }
    receive('error','请检查日期');
   clearTimeout(draftTimer);
   r.failedSaveDraft=actions.filter(a=>a.action==='typing').length>typed;
   busy.hidden=true;home();detail(items[0].id);click('edit');type('不要影响保存');click('save');
   receive('pageReady',{request:98765,token:'123',bytes:123});
   r.stalePreviewUnlock=busy.hidden;
   return r;
  });
  if(process.env.BASELINE){console.log('results',width,results);return;}
  const expected={starInterrupt:false,archiveRequests:1,staleAcknowledged:false,retryOnReturn:1,rawVisible:true,
    privateRawButton:false,failedSaveDraft:true,invalidDateDraft:true,unnamedDraft:true,stalePreviewUnlock:false,retriedLatest:true,oldErrorIgnored:true,
   confirmedUnchanged:true,pausedEarly:true,failureVisible:true,retryFailure:true,draftErrorIsolated:true,noResurrection:true};
  for(const [k,expectedValue] of Object.entries(expected))ok(results[k]===expectedValue,k+' at '+width);
  await p.evaluate(()=>{
   receive('pageFailed',{request:98765,message:'旧错误'});
  });
  ok(await p.evaluate(()=>!busy.hidden),'late preview failure cannot dismiss save');
  await p.evaluate(()=>{receive('saved',{items,packs:[],health:{}});home();detail(items[1].id);window.holdProof=true;});
  await click('single');await p.selectOption('#mode','pdf');await click('saveDoc');
  ok(await p.evaluate(()=>opening&&!!packet&&!!$('#rendered')),'preview waiting');
  await p.evaluate(()=>{receive('pageFailed',{request:requestId-1,message:'错误的页面'});});
  ok(await p.evaluate(()=>opening&&!$('#renderStatus').textContent.includes('错误的页面')),'earlier failure ignored');
  await p.evaluate(()=>{receive('pageFailed',{request:requestId,message:'模拟预览失败'});});
  ok(await p.evaluate(()=>!opening&&!pageReady&&$('#renderStatus').textContent.includes('模拟预览失败')),'matching preview failure permits retry');
  await p.evaluate(()=>{window.holdProof=false;});
  await click('confirmPage');await p.waitForSelector('#rendered:visible');
  ok(await p.evaluate(()=>pageReady&&!opening&&packet.seen.size===1),'new proof visible on retry');
  await p.evaluate(()=>{window.goBack();home();detail(items[1].id);});
  await click('edit');
  await p.fill('#note','跨编辑页');
  await p.evaluate(()=>{flushDraft();window.formRequest=actions.filter(a=>a.action==='typing').at(-1);detail(selected);edit(current(),false);});
  await p.fill('#note','未保存的新内容');
  await p.evaluate(()=>{flushDraft();receive('drafted',formRequest);});
  ok(await p.evaluate(()=>!$('#draftState').textContent.includes('草稿已保存')),'old editor reply with same id ignored');
  await p.evaluate(()=>{receive('drafted',actions.filter(a=>a.action==='typing').at(-1));});
  ok(await p.evaluate(()=>$('#draftState').textContent.includes('草稿已保存')),'latest draft confirmed');
  ok(failures.length===0,JSON.stringify(failures));
  console.log('async checks passed at',width);
 }finally{await browser.close()}
}
(async()=>{await run(360);if(!process.env.BASELINE){await run(320);await run(412);}console.log('async assertions',passed);})().catch(e=>{console.error(e);process.exitCode=1});
