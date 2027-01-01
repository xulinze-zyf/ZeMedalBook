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

   window.actions=[];window.level='need';window.cols=4;window.access='granted';window.limit=12643;window.dropped='';window.delay=false;
   let current=[],session,seq=0;
   window.MedalBook={post(a,raw){
    const d=JSON.parse(raw);actions.push({a,...d});
    const emit=(e,o)=>setTimeout(()=>receive(e,o),3);
    if(a==='ready')return receive('init',{items:rows,packs:[],health:{}});
    if(a==='galleryOpen'){
     if(window.delay)return;
     if(level==='need')return emit('galleryIndex',{seq:d.seq,state:level,partialSupported:true});
     session=String(++seq).padStart(32,'0');
     let albums=[{key:'1',name:'相机',count:Math.ceil(limit/2)},{key:'2',name:'微信保存的照片和截图',count:Math.floor(limit/2)}];
     emit('galleryIndex',{seq:d.seq,state:'ready',session,columns:cols,limited:level==='limited',size:limit,block:240,
       albums,kept:d.keep.filter(k=>k!==dropped)});
    }
    if(a==='galleryAsk'){
     if(access==='granted')level='limited';
     emit('galleryPermission',{seq:d.seq,state:access,partialSupported:true});
    }
    if(a==='galleryColumns')cols=d.columns;
    if(a==='galleryList'||a==='galleryRows'){
     if(a==='galleryList')current=Array.from({length:limit},(_,i)=>String(i+1)).filter(k=>(!d.album||String(2-k%2)===d.album)&&
       (!d.month||(Number(k)<=30?202612:202611)===d.month)&&k!==dropped);
     let off=d.offset||0;
     emit('galleryRows',{session,serial:d.serial,total:current.length,offset:off,ids:current.slice(off,off+240),
        months:off===0?[202612,202611]:null});
    }
    if(a==='galleryImport'||a==='pick')emit('cancel',null);
   }};
  },model);
  await p.route('**/*',r=>{
   let u=new URL(r.request().url()),f=u.pathname.slice(1);
   if(u.hostname!=='shelf.invalid')return r.abort();
   if(/^(thumb|view|proof|pict)\//.test(f))return r.fulfill({body:art,contentType:'image/jpeg'});
   if(/^(index\.html|(?:book|life|plus|gallery)\.(?:js|css)|(?:album|ribbon)\.svg)$/.test(f))return r.fulfill({path:path.join(app,'assets',f)});
   return r.abort();
  });
  const button=a=>p.locator('[data-do="'+a+'"]').first();
  const click=a=>button(a).click();
  await p.goto('https://shelf.invalid/index.html');

  const ga=a=>p.locator('[data-ga="'+a+'"]:visible').first().click();
  const tile=k=>p.locator('.photoCell[data-id="'+k+'"]');
  const shot=async key=>{if(process.env.GALLERY_ART)await p.screenshot({path:path.join(process.env.GALLERY_ART,key+width+'.png')});};
  const wait=()=>p.waitForFunction(()=>!!document.querySelector('.photoCell'));
  const num=()=>p.evaluate(()=>document.querySelector('.photoRow').children.length);
  const last=a=>p.evaluate(a=>actions.filter(x=>x.a===a).at(-1),a);
  const back=()=>p.evaluate(()=>window.goBack());
  const imported=async()=>{await p.waitForSelector('#busy',{state:'hidden'});return last('galleryImport');};
  await click('add');await shot('add');await click('gallery');
  await p.waitForSelector('#photoEmpty [data-ga=ask]');await shot('consent');
  ok(!(await last('galleryAsk')),'no prompt before consent');
  await p.evaluate(()=>window.access='denied');await ga('ask');
  await p.waitForSelector('[data-ga=settings]');
  ok(await p.locator('[data-ga=settings]').isVisible(),'settings offered on denial');
  await ga('files');ok(!!(await last('pick')),'file fallback');
  await p.evaluate(()=>window.access='granted');
  await click('add');await click('gallery');await ga('ask');
  await wait();ok(await num()===4,'default four columns');
  ok(await p.locator('#photoLimited').isVisible(),'limited access notice');
  await tile(2).click();await tile(7).click();await tile(10).click();
  await shot('four');
  ok(await tile(7).innerText()==='2','selection numbers');
  await tile(7).click();
  ok(await tile(10).innerText()==='2','renumber after removal');
  await p.selectOption('#photoCols','6');ok(await num()===6,'six columns');
  await p.waitForTimeout(200);await shot('six');
  const visible=await p.evaluate(()=>{
   const r=document.querySelector('#photoList').getBoundingClientRect();
   return [...document.querySelectorAll('.photoCell')].filter(t=>t.getBoundingClientRect().bottom<=r.bottom).length;
  });
  ok(visible>=42,'compact grid shows many complete photos');
  await p.selectOption('#photoDir','2');await wait();await tile(6).click();
  ok(await tile(6).innerText()==='3','cross album keeps choices');
  await p.selectOption('#photoMonth','202611');await wait();ok(await tile(32).isVisible(),'filter month');
  await tile(32).click();
  await ga('preview');await p.waitForSelector('.photoChoose');
  ok(await p.locator('#counter').innerText()==='1 / 4','preview order');
  await click('next');ok((await p.locator('.viewer img').getAttribute('src')).endsWith('/10/large'),'preview URL');
  await p.locator('.photoChoose').click();await back();
  ok(await p.locator('[data-ga=import]').innerText()==='导入 3 张照片','preview changes synced');
  await p.evaluate(()=>{const l=document.querySelector('#photoList');l.scrollTop=l.scrollHeight;});
  await tile(12642).waitFor();
  ok(await p.locator('.photoCell').count()<130,'bounded nodes for 12k photos');
  ok((await last('galleryRows')).offset>=6000,'deep scroll');
  await tile(12642).click();
  await p.selectOption('#photoCols','3');ok(await num()===3,'three columns');
  await tile(12642).waitFor();
  await p.selectOption('#photoCols','5');ok(await num()===5,'five columns');
  await p.evaluate(()=>{window.dropped='2';receive('pauseDraft',null);receive('resumeDraft',null);});
  await p.waitForFunction(()=>document.querySelector('[data-ga=import]').textContent==='导入 3 张照片');
  await wait();ok(await num()===5,'user preference');
  await tile(12642).waitFor();
  const top=await p.evaluate(()=>{
    const area=document.getElementById('photoList');
    area.scrollTop=area.clientWidth*4;
    return area.scrollTop;
  });
  await p.waitForFunction(()=>actions.some(a=>a.a==='galleryRows'&&a.offset===0));
  await p.waitForTimeout(250);
  ok(await p.evaluate(y=>Math.abs(document.getElementById('photoList').scrollTop-y)<3,top),
    'returning to the first photo block after resume keeps the requested row');
  ok(await tile(232).isVisible(),'correct first-block thumbnails after a long scroll');
  await ga('files');ok(await p.locator('[data-do=galleryFiles]').isVisible(),'warn before abandoning');
  await back();await ga('import');
  ok(JSON.stringify((await imported()).ids)==='["6","32","12642"]','only authorized selections and order');

  await p.evaluate(()=>{window.level='all';window.dropped='';});
  await click('add');await click('privateMenu');await click('privateGallery');await wait();
  ok(!await p.locator('#photoLimited').isVisible(),'full access');
  await tile(1).click();await tile(2).click();await ga('import');
  const pri=await imported();ok(pri.privateImport&&pri.ids.join()==='2','single private front');
  await p.evaluate(()=>detail(items[4].id));await click('addBack');await click('backGallery');await wait();
  await tile(1).click();await tile(3).click();await ga('import');
  const backFile=await imported();ok(backFile.back===model[4].id&&backFile.ids.join()==='3','single back');
  await p.evaluate(()=>detail(items[0].id));await click('moreFile');await p.fill('#fileLabel','版次二');
  await p.selectOption('#fileRole','revision');await click('attachGallery');await wait();await back();
  ok(await p.inputValue('#fileLabel')==='版次二'&&await p.inputValue('#fileRole')==='revision','attachment draft');
  await click('attachGallery');await wait();await tile(1).click();await tile(4).click();await ga('import');
  const att=await imported();
  ok(att.revision&&att.attach==='版次二'&&att.back===model[0].id&&att.ids.join()==='4','single attachment');
  await p.evaluate(()=>{items=[];home();});await click('gallery');await wait();
  let box=await tile(1).boundingBox();
  await p.mouse.move(box.x+12,box.y+12);await p.mouse.down();await p.waitForTimeout(520);await p.mouse.up();
  ok(await p.locator('.photoChoose').isVisible(),'long press full image');
  const swipe=()=>p.locator('.viewpic').evaluate(el=>{
   const t=x=>new Touch({identifier:1,target:el,clientX:x,clientY:220});
   for(const [type,x] of [['touchstart',250],['touchmove',160],['touchend',60]]){
    const point=t(x);el.dispatchEvent(new TouchEvent(type,{touches:type==='touchend'?[]:[point],changedTouches:[point],bubbles:true,cancelable:true}));
   }
  });
  await swipe();ok((await p.locator('.viewer img').getAttribute('src')).endsWith('/2/large'),'swipe in full album');
  await click('zoomStep');await swipe();
  ok((await p.locator('.viewer img').getAttribute('src')).endsWith('/2/large'),'magnified pan stays on photo');
  await click('prev');
  await p.locator('.photoChoose').click();await back();ok(await tile(1).innerText()==='1','select from preview');
  await tile(1).click();ok(await tile(1).getAttribute('aria-pressed')==='false','immediate click after closing preview');
  box=await tile(1).boundingBox();
  await p.mouse.move(box.x+12,box.y+12);await p.mouse.down();await p.waitForTimeout(520);await p.mouse.up();
  await p.evaluate(()=>viewer.move(239));await p.keyboard.press('ArrowRight');
  await p.waitForFunction(()=>document.querySelector('.viewer img').src.endsWith('/241/large'));
  ok(await p.locator('#counter').innerText()==='241 / 12643','preview loads next block');
  await p.locator('.photoChoose').click();await back();
  await tile(241).waitFor();
  ok(await tile(241).getAttribute('aria-pressed')==='true','preview followed to selected tile in next block');
  await back();await click('galleryDiscard');
  ok(!await p.locator('#photoPicker').count(),'discard selection');
  await p.evaluate(()=>window.limit=0);await click('gallery');
  await p.waitForFunction(()=>document.getElementById('photoEmpty').innerText.includes('相册中没有照片'));
  ok(await p.locator('[data-ga=files]').first().isVisible(),'empty collection fallback');
  await back();
  await p.evaluate(()=>window.delay=true);await click('gallery');await back();
  await p.evaluate(()=>receive('galleryIndex',{seq:actions.filter(a=>a.a==='galleryOpen').at(-1).seq,state:'error'}));
  ok(!await p.locator('#photoPicker').count(),'ignore stale result');
  ok(failures.length===0,JSON.stringify(failures));
  console.log('Gallery PASS',width,visible,'fully visible, cumulative checks',passed);
 }finally{await browser.close();}
}
(async()=>{for(const w of (process.env.WIDTH?[Number(process.env.WIDTH)]:[360,320,412]))await run(w);})().catch(e=>{console.error(e);process.exitCode=1});
