'use strict';
const $ = s => document.querySelector(s);
const screenEl=$('#screen'), overlay=$('#overlay'), busy=$('#busy');
const paths={
 camera:'<path d="M8 5l1.5-2h5L16 5h3.5A2.5 2.5 0 0 1 22 7.5v11a2.5 2.5 0 0 1-2.5 2.5h-15A2.5 2.5 0 0 1 2 18.5v-11A2.5 2.5 0 0 1 4.5 5Z"/><circle cx="12" cy="13" r="4.2"/>',
 image:'<rect x="3" y="3" width="18" height="18" rx="4"/><circle cx="9" cy="9" r="2"/><path d="M3 17l5-4 3 3 5-5 5 5"/>',
 archive:'<rect x="2" y="4" width="20" height="5" rx="1.6"/><path d="M4 9v10q0 2 2 2h12q2 0 2-2V9m-11 4h6"/>',
 lock:'<rect x="5" y="10" width="14" height="11" rx="2.5"/><path d="M8 10V7a4 4 0 0 1 8 0v3m-4 4v3"/>',
 star:'<path d="M12 2.4l3 6.2 6.8 1-4.9 4.8 1.1 6.8-6-3.2-6 3.2 1.1-6.8-4.9-4.8 6.8-1Z"/>',
 add:'<path d="M12 4v16M4 12h16"/>', down:'<path d="M6 9l6 6 6-6"/>',
 right:'<path d="M9 5l7 7-7 7"/>', left:'<path d="M15 5l-7 7 7 7"/>',
 back:'<path d="M20 12H4m7-7-7 7 7 7"/>',close:'<path d="M6 6l12 12M6 18 18 6"/>',
 search:'<circle cx="10.6" cy="10.6" r="7.2"/><path d="M16 16l5 5"/>',
 sort:'<path d="M3 6h13M3 11h9M3 16h5m10-5v10m-4-4 4 4 4-4"/>',
 save:'<path d="M12 3v12m-5-5 5 5 5-5M3 15v4q0 2 2 2h14q2 0 2-2v-4"/>',
 restore:'<path d="M3 4v6h6M3.5 10a9 9 0 1 1 1.2 7M12 8v5l3 1.5"/>',
 trash:'<path d="M3 6h18M9 6V3h6v3M5 6l1 14q0 1 2 1h8q2 0 2-1l1-14m-9 4v7m4-7v7"/>',
 date:'<rect x="3" y="5" width="18" height="16" rx="3"/><path d="M3 10h18M8 3v4m8-4v4m-9 7h3"/>',
 institute:'<path d="M2 9l10-6 10 6H2zm1 12h18M5 18v-6m5 6v-6m4 6v-6m5 6v-6"/>',
 file:'<path d="M5 3h9l5 5v13H5zm9 0v6h5M8 13h8m-8 4h6"/>',
 zoom:'<path d="M4 10V4h6m4 0h6v6m0 4v6h-6m-4 0H4v-6"/>',
 turn:'<path d="M21 4v6h-6m5-1a8.7 8.7 0 1 0 0 7"/>',
 check:'<path d="M4 12l5 5L20 6"/>'
};
function icon(name,size=21,fill='none'){
 return `<svg width="${size}" height="${size}" viewBox="0 0 24 24" aria-hidden="true" fill="${fill}" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">${paths[name]}</svg>`;
}
function medal(big){
 return `<svg viewBox="0 0 72 76" class="${big?'badge':'logo'}" width="34" height="36" aria-hidden="true">
 <defs><linearGradient id="gold${big}" x2="0.83" y2=".9"><stop stop-color="#ffe7a7"/><stop offset=".37" stop-color="#e9a94e"/><stop offset=".66" stop-color="#ffe19c"/><stop offset="1" stop-color="#bd6f24"/></linearGradient></defs>
 <path d="M19 37 9 69l12-5 7 10 10-31 10 31 6-11 13 5-14-33" fill="${big?'#e16452':'#8b263a'}"/>
 <path d="m24 46-6 16m30-18 7 16" stroke="#f5c574" stroke-width="2"/>
 <path d="M36 1l8 4 9 .6 5 8 6 6-.4 9 1 9-7 6-4 8-10 1-8 4-8-4-10-1-4-8-7-6 1-9-.4-9 6-6 5-8 9-.6Z" fill="${big?'url(#goldtrue)':'#a43445'}"/>
 <circle cx="36" cy="29" r="21" fill="${big?'#ba732d':'url(#goldfalse)'}"/>
 <circle cx="36" cy="29" r="18" fill="${big?'url(#goldtrue)':'#98273c'}" stroke="#ffebad" stroke-width="1.3"/>
 <path d="M36 15.5l4.3 8.8 9.7 1.5-7 6.8 1.6 9.5-8.6-4.5-8.6 4.5 1.6-9.5-7-6.8 9.7-1.5Z" fill="${big?'#b76b20':'#ffdb92'}"/></svg>`;
}
const escapeMap={'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'};
function esc(s){return String(s==null?'':s).replace(/[&<>"']/g,a=>escapeMap[a]);}
function toast(text){
 if(!text)return;
 const t=$('#toast'); t.textContent=text;t.hidden=false;clearTimeout(toastTimer);
 toastTimer=setTimeout(()=>t.hidden=true,2800);
}
function wait(msg){$('#busy span').textContent=msg;busy.hidden=false;}
function send(action,payload={},msg){
 if(!busy.hidden)return;
 if(msg)wait(msg);
 window.MedalBook.post(action,JSON.stringify(payload));
}
function thumb(x,large=false,decorative=false){
 return `<img src="thumb/${x.displayId||x.id}${x.fix?'?fix='+x.fix:''}" alt="${decorative?'':esc(x.name||'档案预览')}" loading="${large?'eager':'lazy'}" style="transform:rotate(${(x.turn||0)*90}deg)"><span class="filepdf" ${x.ext==='pdf'?'':'hidden'}>PDF · ${x.pages} 页</span>`;
}
function fitImages(images){
  // Measure before setting styles, so a long list needs a single layout pass.
  const sizes=Array.from(images,img=>{
  const box=img.parentElement,rotated=/rotate\((90|270)deg/.test(img.style.transform);
  return [img,rotated?box.clientHeight:box.clientWidth,rotated?box.clientWidth:box.clientHeight];
 });
 sizes.forEach(([img,w,h])=>{
  img.style.width=w+'px';img.style.height=h+'px';
  img.style.left=img.style.top='auto';img.style.right=img.style.bottom='auto';
 });
}
function fit(){
 fitImages(document.querySelectorAll('.pic img'));
 if(viewer)viewer.fit();
}
window.addEventListener('resize',fit);
function bar(title,btn){return `<header class="bar"><button class="iconbtn" data-do="back" aria-label="返回">${icon('back',23)}</button><h2>${title}</h2><span class="end">${btn||''}</span></header>`;}
function option(id,ico,title,sub){
 return `<button class="option" data-do="${id}"><span class="square">${icon(ico,22)}</span><span class="sub"><b>${title}</b><small>${sub}</small></span>${icon('right',17)}</button>`;
}
let sheetOpener=null;
function blockBehind(container,blocked){
 if(!container)return;
 if(blocked){container.setAttribute('inert','');container.setAttribute('aria-hidden','true');}
 else{container.removeAttribute('inert');container.removeAttribute('aria-hidden');}
}
function activePicker(){return $('#photoPicker')||$('#pdfBrowser');}
function returnFocus(el){
 if(el&&el.isConnected&&!el.disabled&&!el.closest('[inert],[hidden]'))el.focus({preventScroll:true});
}
function sheet(title,content){
 if(overlay.hidden)sheetOpener=document.activeElement;
 overlay.innerHTML=`<section class="sheet" role="dialog" aria-modal="true" aria-label="${esc(title)}"><div class="handle"></div>
 <div class="title"><h2>${esc(title)}</h2><button class="iconbtn" data-do="dismiss" aria-label="关闭">${icon('close')}</button></div>${content}</section>`;
 overlay.hidden=false;document.body.style.overflow='hidden';
 returnFocus(overlay.querySelector('[data-do=dismiss]'));
 blockBehind(screenEl,true);blockBehind(activePicker(),true);
}
function dismiss(){
 closeExitPrompt();pdfPicker.close();closeExtra();overlay.hidden=true;overlay.innerHTML='';
 const picker=activePicker();
 blockBehind(picker,false);blockBehind(screenEl,!!picker);
 document.body.style.overflow=picker?'hidden':'';
 returnFocus(sheetOpener);sheetOpener=null;
}
document.addEventListener('keydown',e=>{
 if(e.key!=='Tab'||exitPrompt||e.defaultPrevented)return;
 const box=$('.viewer')||(!overlay.hidden?overlay:activePicker());
 if(!box)return;
 const stops=Array.from(box.querySelectorAll('button,input,textarea,select,[tabindex]')).filter(n=>n.tabIndex>=0&&!n.disabled&&n.getClientRects().length);
 const i=stops.indexOf(document.activeElement);
 if(!stops.length||i<0||(e.shiftKey?i===0:i===stops.length-1)){
  e.preventDefault();returnFocus(stops[e.shiftKey?stops.length-1:0]);
 }
});
function confirmAction(title,desc,id,ok){
 sheet(title,`<p>${desc}</p><div class="actions"><button class="secondary" data-do="dismiss">取消</button><button class="danger" data-do="${id}">${ok}</button></div>`);
}
function zoom(extra,photos){
 const source=extra||(page==='edit'?editing:current());
 const reverse=!extra&&page==='detail'&&showBack&&source.back;
 const x=reverse||source;
 const privateView=!extra&&(personal(source)||source.writing&&source.writing.kind==='id');
 const heading=privateView?(reverse?'证件背面':'证件正面'):(x.name||'档案预览');
 let slide=photos?photos.start||0:page==='edit'&&editing===x?scanPage():0,scale=1,dx=0,dy=0,tap=0,base=null;
 document.body.style.overflow='hidden';
 const wrap=document.createElement('section');wrap.className='viewer';
 const behind=!overlay.hidden?overlay:activePicker()||screenEl,opener=document.activeElement;
 wrap.setAttribute('role','dialog');wrap.setAttribute('aria-modal','true');wrap.setAttribute('aria-label','大图预览');
 wrap.innerHTML=`<div class="top"><button class="iconbtn" data-do="closeZoom" aria-label="退出大图">${icon('close',24)}</button><span>${esc(heading)}</span><button class="iconbtn" data-do="zoomStep" aria-label="放大或还原">${icon('zoom',21)}</button></div>
 <div class="viewpic"><img alt="${esc(heading)}大图"></div><div class="foot">${x.pages>1?`<button class="iconbtn" data-do="prev" aria-label="上一页">${icon('left')}</button><span id="counter"></span><button class="iconbtn" data-do="next" aria-label="下一页">${icon('right')}</button>`:'双击或双指缩放'}</div>`;
 document.body.appendChild(wrap);
 if(photos&&x.pages>1){
  const unit=photos.document?'份 PDF':'张照片';
  wrap.querySelector('[data-do=prev]').setAttribute('aria-label','上一'+unit);
  wrap.querySelector('[data-do=next]').setAttribute('aria-label','下一'+unit);
  wrap.querySelector('#counter').setAttribute('aria-live','polite');
 }
 returnFocus(wrap.querySelector('[data-do=closeZoom]'));blockBehind(behind,true);
 const area=wrap.querySelector('.viewpic'),img=area.querySelector('img');
 function draw(){
  const w=area.clientWidth,h=area.clientHeight,swap=(x.turn||0)%2;
  img.style.width=(swap?h:w)+'px';img.style.height=(swap?w:h)+'px';
  dx=Math.max(-w*(scale-1)/2,Math.min(w*(scale-1)/2,dx));
  dy=Math.max(-h*(scale-1)/2,Math.min(h*(scale-1)/2,dy));
  img.style.transform=`translate(${dx}px,${dy}px) rotate(${(x.turn||0)*90}deg) scale(${scale})`;
 }
 let viewing=0;
 function display(){
  scale=1;dx=dy=0;base=null;tap=0;draw();
  const version=++viewing;
  img.style.opacity='0';
  if(photos)photos.change(slide,wrap);
  const uri=photos?photos.url(slide):'view/'+(x.displayId||x.id)+'/'+slide+(x.fix?'?fix='+x.fix:'');
  if(viewing!==version)return; // A gallery block may have arrived synchronously.
  const desc=wrap.querySelector('.top span').textContent;
  img.alt=desc+' · '+(slide+1)+' / '+x.pages;
  img.onload=()=>{if(uri&&version===viewing&&img.getAttribute('src')===uri){img.style.opacity='1';draw();}};
  img.onerror=()=>{if(uri&&version===viewing&&wrap.isConnected)toast(photos?photos.document?'无法预览首页，请检查 PDF 是否受保护或改从本机选择':'暂时无法预览这张照片':'暂时无法预览，可以导出原件查看');};
  if(uri)img.src=uri;else img.removeAttribute('src');
  if(x.pages>1){
   $('#counter').textContent=(slide+1)+' / '+x.pages;
   wrap.querySelector('[data-do=prev]').disabled=slide===0;wrap.querySelector('[data-do=next]').disabled=slide===x.pages-1;
  }
 }
 function step(px,py){
  scale=scale===1?2.5:1;
  dx=px?1.5*(area.clientWidth/2-px):0;dy=py?1.5*(area.clientHeight/2-py):0;draw();
 }
 function pos(t){
  const bounds=area.getBoundingClientRect(),a=t[0],b=t[1]||a;
  return {x:(a.clientX+b.clientX)/2-bounds.left,y:(a.clientY+b.clientY)/2-bounds.top,d:Math.hypot(a.clientX-b.clientX,a.clientY-b.clientY)};
 }
 function start(t){
  const p=pos(t);
  base={p,dx,dy,scale,time:Date.now(),moved:t.length>1,swipe:t.length===1&&scale===1};
 }
 area.addEventListener('touchstart',e=>{e.preventDefault();start(e.touches);},{passive:false});
 area.addEventListener('touchmove',e=>{
  e.preventDefault();if(!base)return;
  const p=pos(e.touches),q=base.p;
  if(Math.hypot(p.x-q.x,p.y-q.y)>5)base.moved=true;
  if(q.d&&p.d)scale=Math.max(1,Math.min(6,base.scale*p.d/q.d));
  const k=scale/base.scale;
  dx=base.dx*k+p.x-q.x+(q.x-area.clientWidth/2)*(1-k);
  dy=base.dy*k+p.y-q.y+(q.y-area.clientHeight/2)*(1-k);
  draw();
 },{passive:false});
 area.addEventListener('touchend',e=>{
  if(e.touches.length){start(e.touches);base.moved=true;base.swipe=false;return;}
  if(base&&base.swipe&&x.pages>1&&e.changedTouches.length&&Date.now()-base.time<850){
   const end=pos(e.changedTouches),delta=end.x-base.p.x;
   if(Math.abs(delta)>Math.max(46,area.clientWidth*.14)&&Math.abs(delta)>1.45*Math.abs(end.y-base.p.y)){
    base=null;viewer.move(delta<0?1:-1);return;
   }
  }
  if(base&&!base.moved&&Date.now()-base.time<260){
   if(Date.now()-tap<320){step(base.p.x,base.p.y);tap=0;}else tap=Date.now();
  }
  base=null;
 });
  area.addEventListener('touchcancel',()=>{base=null;tap=0;});
  area.ondblclick=()=>step();
  wrap.addEventListener('keydown',e=>{
   if(!['ArrowLeft','ArrowRight'].includes(e.key)||!viewer)return;
   e.preventDefault();viewer.move(e.key==='ArrowLeft'?-1:1);
  });
  viewer={fit:draw,step,reload:display,move:n=>{
   const to=Math.max(0,Math.min(x.pages-1,slide+n));
   if(to!==slide){slide=to;display();}
  },close:()=>{
   viewing++;wrap.remove();viewer=null;blockBehind(behind,false);
   if(photos&&photos.close)photos.close(slide);
   document.body.style.overflow=!overlay.hidden||activePicker()?'hidden':'';
   returnFocus(opener);
  const picker=page==='edit'&&editing===x&&$('#whichPage');
  if(picker&&slide!==scanPage()){
   setScanPage(picker,slide);changeScanPage();
  }
 }};
 display();
}

Object.assign(paths,{
 home:'<path d="M3 10l9-7 9 7v10a1 1 0 0 1-1 1h-5v-7H9v7H4a1 1 0 0 1-1-1z"/>',
 folder:'<path d="M2 6q0-2 2-2h6l2 3h8a2 2 0 0 1 2 2v9q0 2-2 2H4q-2 0-2-2ZM3 10h18"/>',
 chart:'<path d="M3 3v18h18M8 16v-5m5 5V5m5 11V8"/>',
 settings:'<path d="M3 6h5m4 0h9M3 12h10m4 0h4M3 18h4m4 0h10"/><circle cx="10" cy="6" r="2"/><circle cx="15" cy="12" r="2"/><circle cx="9" cy="18" r="2"/>',
 id:'<rect x="2" y="5" width="20" height="14" rx="3"/><circle cx="8" cy="11" r="2"/><path d="M5 16q3-5 6 0m3-6h5m-5 4h4"/>',
 award:'<circle cx="12" cy="8" r="6"/><path d="m8 13-2 8 6-3 6 3-2-8m-7-5 2 2 4-4"/>',
 scan:'<path d="M3 9V5q0-2 2-2h4m6 0h4q2 0 2 2v4M3 15v4q0 2 2 2h4m6 0h4q2 0 2-2v-4M5 12h14M8 8h8m-8 8h8"/>',
 eye:'<path d="M2 12q10-15 20 0Q12 27 2 12Z"/><circle cx="12" cy="12" r="3"/>',
 time:'<circle cx="12" cy="12" r="9"/><path d="M12 7v5l4 2"/>',
 edit:'<path d="M4 20l1-5L17 3q1-1 2 0l2 2q1 1 0 2L9 19zM14 6l4 4"/>'
});
const typeNames={award:'荣誉奖状',school:'学历学位',career:'资格证书',course:'培训证书',id:'个人证件',other:'其他证明'};
const groups={all:'全部',award:'奖状',cert:'证书',id:'证件',star:'收藏',review:'待校对',due:'有效期',expiring:'到期提醒',archived:'已归档',trash:'回收站'};
const types={award:['比赛奖状','荣誉称号','奖学金','其他奖项'],school:['毕业证','学位证','学历证明'],career:['职业资格证','技能等级证','语言成绩单','执业证书'],course:['培训证明','结业证书','研修证明'],id:['身份证','学生证','护照','通行证','其他证件'],other:['在读证明','实习证明','其他材料']};
const labels={location:'原件位置',schoolYear:'学年',gradeYear:'年级',term:'学期',mentor:'指导老师',team:'合作成员',role:'我的角色',period:'活动时间',story:'经历与心得',stage:'成长阶段',score:'考试成绩',grade:'证书等级',holder:'持有人',number:'编号',title:'原始标题',date:'签发日期',issuer:'颁发单位',project:'获奖项目',level:'获奖级别',prize:'获奖等级',major:'专业',hours:'培训学时',category:'标签',subtype:'细分类型',expires:'有效期至'};
const levels=['国际级','国家级','省级','市级','区县级','校级','院级','班级'];
const prizes=['特等奖','一等奖','二等奖','三等奖','金奖','银奖','铜奖','优秀奖','第一名','第二名','第三名','荣誉称号'];
const presets=['学习','体育','艺术','科技','实践','荣誉','其他'];
let page='home',previous='home',items=[],editing=null,selected='',isNew=false,formOriginal='',viewer=null,toastTimer;
let filter='all',query='',order=0,extra={},homeScroll=0,stripScroll=0,choosing=false,chosen=new Set(),showBack=false,lockOn=false,notifications=false;
let scanning=new Set(),rawText='',scanFields=null,exportIds=[];
const active=()=>items.filter(x=>!x.trashed&&!x.archived);
const current=()=>byId(selected);
const ordered=rows=>rows.slice().sort((a,b)=>b.created-a.created);
const personal=x=>x.kind==='id'||x.back||x.textOnly||x.privateImport;
const rawAction=x=>x&&x.hasRaw&&!nonPublic(x)?act('raw','查看识别原文','scan'):'';
const nonPublic=x=>personal(x)||x.review||x.trashed||(x.writing&&x.writing.kind==='id');
const displayName=x=>x.review?'待校对的档案':personal(x)||x.writing&&x.writing.kind==='id'?(types.id.includes(x.subtype)?x.subtype:'个人证件'):x.name;
const kindName=x=>typeNames[x.kind]||'其他证明';
const list=(xs,sep=' · ')=>xs.filter(Boolean).join(sep);
const unique=xs=>Array.from(new Set(xs.filter(Boolean)));
const fieldValue=(id,def='')=>$('#'+id)?$('#'+id).value.trim():def;
function remaining(x){
 if(!x.expires)return Infinity;
 const now=new Date();
 return Math.round((Date.parse(x.expires)-Date.UTC(now.getFullYear(),now.getMonth(),now.getDate()))/86400000);
}
const due=x=>x.expires&&!x.review&&remaining(x)<=Math.max(x.remind||30,30);
function dueText(x){
 const n=remaining(x);
 return n<0?'已过期':n===0?'今天到期':n===Infinity?'':n+' 天后到期';
}
function titlebar(name,btn){
 return `<header class="head"><div class="brand">${name==='荣誉册'?medal(false):''}<h1>${name}</h1></div>${btn||''}</header>`;
}
function nav(on){
 return `<nav class="tabs">${[['home','home','首页'],['library','folder','档案'],['add','add','添加'],['stats','chart','统计'],['me','settings','我的']].map(([id,ico,name])=>`<button class="${on===id?'active':''}" data-do="${id}"><span>${icon(ico,id==='add'?24:21)}</span>${name}</button>`).join('')}</nav>`;
}
let collectionOrigin=null;
function reset(){filter='all';query='';extra={};order=0;stripScroll=0;choosing=false;chosen.clear();collectionOrigin=null;}
function next(which,html,scroll=0){
 if(which!=='library'){cardResults=[];rendered=0;}
 page=which;screenEl.innerHTML=html;fit();window.scrollTo(0,scroll);
}
function act(action,label,ic='',key='',cls='link'){
 return `<button data-do="${action}" data-key="${esc(key)}" class="${cls}">${ic?icon(ic,18):''}${esc(label)}</button>`;
}
function starIcon(x){
 return `<span class="${x.star?'fav':''}">${icon('star',18,x.star?'#efb454':'none')}</span>`;
}
function starBtn(x){
 return `<button class="star" data-do="star" data-key="${x.id}" aria-label="${x.star?'取消收藏':'收藏'}">${starIcon(x)}</button>`;
}
// An ordered set of IDs keeps progress stable while OCR changes titles, dates or
// types. A bookmark is a convenience, never a source of records or permissions.
const reviewFlow=(()=>{
 let ids=[],positions=new Map(),later=new Set(),at='',moving=null,lastMark='',failed=new Set();
 // Search and category constraints apply to this editor session only. Keep
 // the complete local bookmark so clearing a filter can resume the same batch.
 let scope=null;
 const filtered=()=>!!query.trim()||Object.values(extra).some(Boolean)||!['all','review'].includes(filter);
 const eligible=x=>x&&x.review&&!x.trashed&&!x.archived;
 const live=id=>eligible(byId(id));
 function install(data={}){
  scope=null;ids=unique(Array.isArray(data.ids)?data.ids:[]);
  positions=new Map(ids.map((id,i)=>[id,i]));later=new Set(data.later||[]);
  at=positions.has(data.at)?data.at:'';moving=null;lastMark='';
 }
 function load(data,records){
  failed.clear();install(data||{});
  const pendingRows=ordered((records||[]).filter(eligible));
  if(!pendingRows.some(x=>positions.has(x.id)))install({ids:pendingRows.map(x=>x.id)});
 }
 function rank(x){return positions.has(x.id)?positions.get(x.id):ids.length;}
 function begin(batch){if(batch.length)install({ids:batch,at:batch[0]});}
 function checkpoint(){
  const mark=JSON.stringify({ids,at,later:Array.from(later)});
  if(mark===lastMark)return;
  lastMark=mark;direct('reviewPosition',JSON.parse(mark));
 }
 function pending(){
  const activeIds=new Set(items.filter(eligible).map(x=>x.id));
  return ids.filter(id=>activeIds.has(id));
 }
 function resume(found){
  if(ids.length<2||!found.length)return '';
  const visible=new Set(found.filter(eligible).map(x=>x.id)),remaining=ids.filter(id=>visible.has(id));
  if(!remaining.length)return '';
  const target=remaining.includes(at)?at:remaining.find(id=>!later.has(id))||remaining[0];
  return '<div class="resumeRow"><span>'+ordinal(target)+'<small>'+(filtered()?'筛选内本组还有 ':'本组还有 ')+''+remaining.length+' 份待校对</small></span>'+
   act('detail',later.has(target)?'处理跳过项':remaining.length===ids.length&&target===ids[0]?'开始校对':'继续校对','scan',target,'secondary')+'</div>';
 }
 function ordinal(id){return '第 '+(positions.get(id)+1)+' / '+ids.length+' 份';}
 function badge(x){
  if(!eligible(x))return '';
  const known=positions.has(x.id),tag=known&&ids.length>1?ordinal(x.id):'';
  const info=list([x.ext==='pdf'?'PDF '+(x.pages||1)+' 页':x.textOnly?'登记':'图片',later.has(x.id)?'已跳过':'']);
  return '<span class="reviewBadge">'+esc(tag||info)+'</span>'+(tag?'<span class="reviewType">'+esc(info)+'</span>':'');
 }
 function inScope(id){return !scope||scope.has(id);}
 function candidates(id){
  const left=new Set(pending()),i=positions.get(id);
  return ids.slice(i+1).concat(ids.slice(0,i)).filter(key=>left.has(key)&&inScope(key)&&!later.has(key));
 }
 function enter(x,fresh){
  moving=null;
  if(page!=='edit')scope=null;
  if(fresh||!eligible(x))return '';
  if(!positions.has(x.id)){
   // Opening an older standalone draft must not replace an unfinished batch.
   if(pending().length)return '';
   const choices=ordered(active().filter(eligible)).map(row=>row.id);
   if(!choices.includes(x.id))choices.unshift(x.id);
   install({ids:choices});
  }
  if(page==='library'&&filtered())scope=new Set(cardResults.filter(eligible).map(row=>row.id));
  at=x.id;later.delete(at);checkpoint();
  if(ids.length<2)return '';
  const remaining=pending().filter(inScope).length;
  return '<div class="reviewStrip"><div><b>'+ordinal(at)+'</b><small>'+(scope?'筛选内本组待校对 ':'本组待校对 ')+remaining+' 份</small></div>'+
    act('skipReview','稍后处理')+'</div>';
 }
 function primary(id){
  return act('saveNext',candidates(id).length?'保存并校对下一份':scope?'保存并返回筛选结果':'保存并结束校对','check','','primary');
 }
 function finishMove(){
  const m=moving;moving=null;
  if(!m||page!=='edit'||selected!==m.id)return false;
  if(m.skip)later.add(m.id);else later.delete(m.id);
  // OCR may have changed another draft's title or type while this form was
  // open. Only advance through records in both the starting and current view.
  if(scope)scope=new Set(rows().filter(x=>eligible(x)&&scope.has(x.id)).map(x=>x.id));
  const todo=candidates(m.id),left=pending(),withinFilter=!!scope;
  if(todo.length){
   at=todo[0];edit(byId(at),false);
   toast(m.skip?'已保留在待校对':'已保存上一份');return true;
  }
  if(left.length){at=left.find(id=>!later.has(id))||left[0];checkpoint();}
  else{install();checkpoint();load(null,items);}
  editing=null;selected='';scope=null;clearTimeout(draftTimer);
  if(withinFilter)library(homeScroll);
  else if(items.some(eligible))group('review');else home();
  toast(left.length?'本组还有 '+left.length+' 份待校对':'本组已全部校对');return true;
 }
 function skip(){
  if(!canAdvance())return;
  clearTimeout(draftTimer);moving={id:selected,skip:true};
  const form=readForm();
  if(draftStarted||waitingDraft||JSON.stringify(form)!==formOriginal){
   send('keep',form,'先保留这一份草稿…');
  }else finishMove();
 }
 function canAdvance(){return page==='edit'&&!isNew&&editing&&editing.review&&live(selected)&&ids.length>1&&positions.has(selected)&&!moving;}
 function markAdvance(){if(!canAdvance())return false;moving={id:selected,skip:false};return true;}
 function event(name,data){
  if(name==='reviewPositionError'){lastMark='';toast('本次校对位置未记住，原件仍在待校对');return true;}
  if(name==='error'||name==='cancel')moving=null;
  if(name==='init')load(data.reviewPosition,data.items);
  if(name==='restored')load(data.reviewPosition||{ids,at,later},data.items);
  if(name==='batch')begin(data.ids||[]);
  if(name==='scanError')failed.add(data.id);
  if(name==='scan'||name==='reviewed'){if(data.raw||data.item&&data.item.scanned)failed.delete(data.id);else failed.add(data.id);}
  if((name==='saved'||name==='kept')&&moving&&moving.skip===(name==='kept')){
   busy.hidden=true;saveInFlight=false;items=data.items;
   if(name==='saved'&&live(moving.id)){moving=null;toast('未能确认保存，请重试');return true;}
   return finishMove();
  }
  if(name==='saved'&&positions.has(selected)&&editing&&editing.review){
   const next=ids.slice(positions.get(selected)+1).concat(ids).find(id=>id!==selected&&live(id)&&!later.has(id));
   at=next||'';checkpoint();
  }
  return false;
 }
 return {rank,enter,primary,resume,badge,skip,markAdvance,event,failed:id=>failed.has(id)};
})();
function reviewHint(x){
 if(x.damaged)return '文件待检查';
 return scanning.has(x.id)?'识别中':x.writing?'继续填写草稿':x.scanned?'已识别，请核对':reviewFlow.failed(x.id)&&!personal(x)?'识别未完成，可重试':'打开核对内容';
}
function card(x){
 const hidden=nonPublic(x),on=chosen.has(x.id);
 const meta=x.review?reviewHint(x):x.damaged?'文件待检查':hidden?(x.trashed?'可恢复':(due(x)?dueText(x):x.textOnly?'仅登记信息':'原件已隐藏')):list([x.level||x.category||kindName(x),(x.date||'').slice(0,7).replace('-','.')]);
 return `<article class="card ${on?'chosen':''}"><button class="open-card" data-do="${choosing?'toggle':'detail'}" data-key="${x.id}" ${choosing?'aria-pressed="'+on+'"':''} ${choosing&&hidden?'disabled':''}>
 <div class="pic">${hidden?`<div class="shield">${reviewFlow.badge(x)}${icon(x.review?'scan':x.trashed?'restore':'id',34)}${icon('lock',14)}</div>`:thumb(x,false,true)}</div>
 <h3>${esc(displayName(x))}</h3><p>${esc(meta)}</p></button>
 ${choosing?(hidden?'':`<span class="tick">${on?icon('check',17):''}</span>`):x.trashed||x.review?'':starBtn(x)}</article>`;
}
function section(name,action,label){return `<div class="subhead"><h2>${name}</h2>${action?act(action,label,'right'):''}</div>`;}
function firstBackup(){
 if(health.time||health.damaged||health.mirrorUnavailable||prefs.backupGuideAfter>Date.now())return '';
 return `<div id="firstBackup">
 <div>${icon('archive',20)}<b>在这台手机上首次备份</b></div>
 <p>换机前另存到其他设备，密码分开保管。</p>
 <div>${act('backup','导出加密备份')}${act('laterBackup','7 天后再提示')}</div></div>`;
}
function home(scroll=0){
 clearTimeout(draftTimer);editing=null;selected='';reset();
 const all=active(),count=key=>all.filter(x=>matches(x,key)).length;
 const pending=count('review'),ending=all.filter(due);
 const pendingBackup=health.dirty?'待备份 '+health.dirty:items.some(x=>!x.trashed)&&(health.removed||health.packages||health.options)?'有改动待备份':'备份';
 let body=titlebar('荣誉册',act('backupMenu',pendingBackup,'archive','','backup'));
 if(health.mirrorUnavailable)body+='<div class="home" style="padding-bottom:6px">'+act('backupMenu','本机目录副本未更新，请另存备份并检查空间','archive','','notice')+'</div>';
 if(health.damaged)body+='<div class="home" style="padding-bottom:6px">'+act('audit','有 '+health.damaged+' 个文件需要检查','restore','','notice')+'</div>';
 if(!all.length&&items.length){
  const archived=items.filter(x=>matches(x,'archived')).length,trash=items.length-archived;
  const mixed=archived>0&&trash>0;
  const label=mixed?'已归档与回收站':archived?'全部档案已归档':'档案都在回收站';
  const status=mixed?'档案':archived?'已归档':'可恢复';
  body+=`<section class="home">
  <div class="banner"><div><div class="kicker">${label}</div><div class="stats"><strong>${items.length}</strong> 份${status}</div></div>${medal(true)}</div>
  ${archived?option('archived','folder','查看已归档','共 '+archived+' 份，可搜索或取消归档'):''}
  ${trash?option('trash','trash','查看回收站','共 '+trash+' 份，可恢复，不参与备份'):''}
  ${archived?firstBackup():''}
  <div class="start">${act('add','添加新档案','add','','primary')}</div></section>`;
 }else if(!all.length){
  body+=`<section class="intro"><img class="art" src="album.svg" alt="奖状与收藏夹"><h2>收好你的每一份证明</h2><p>从第一张奖状，到毕业证和职业资格证</p>
  <div class="start">${act('gallery','从相册选择','image','','primary')}<div class="startMore pdfSources">${act('photo','拍照','camera','','secondary')}${act('pdfPick','选 PDF','file','','secondary')}${act('pick','系统文件','','','secondary')}</div></div>
  ${act('restore','从旧手机备份恢复','restore')}
  <div class="privacy">${icon('lock',14)}本机加密保存，支持离线识别</div><div class="introHint">点下方「＋」也能登记证件和到期日</div></section>`;
 }else{
 body+=`<section class="home">
 <div class="banner"><div><div class="kicker">我的档案</div><div class="stats"><span><strong>${all.length}</strong> 份记录</span><span><i class="sep"></i><strong class="mini">${count('star')}</strong> 已收藏</span></div></div>${medal(true)}</div>
 <div class="quick">${[['award','奖状','award'],['cert','证书','file'],['id','证件','id']].map(([key,name,ic])=>`<button data-do="group" data-key="${key}">${icon(ic,22)}<span>${name} <b>${count(key)}</b></span></button>`).join('')}</div>
 ${pending||ending.length?`<div class="todoRow">${pending?act('group',pending+' 份待校对','scan','review','notice'):''}${ending.length?act('group',ending.length+' 份即将到期或已过期','time','expiring','notice'):''}</div>`:''}
 ${firstBackup()}
 <div class="homeTools">
 <button class="packentry" data-do="packs" ${prefs.hidePacks?'hidden':''}><i>${icon('folder',21)}</i><span><b>我的材料包</b><small>${packs.length?'已存 '+packs.length+' 组':'组合导出'}</small></span>${icon('right',17)}</button>
 ${prefs.hideWall?'':wallButton()}</div>
 ${section('最近添加','library','全部档案')}<div class="grid">${ordered(all).slice(0,6).map(card).join('')}</div>
 </section>`;
 }
 next('home',body+nav('home'),scroll);
}
function matches(x,k){
 if(k==='trash')return !!x.trashed;
 if(x.trashed)return false;
 if(k==='archived')return !!x.archived;
 if(x.archived)return false;
 if(k==='review')return x.review;
 if(k==='star')return x.star;
 if(k==='expiring')return !!due(x);
 if(k==='due')return !!x.expires;
 if(k==='cert')return x.kind!=='id'&&x.kind!=='award';
 return k==='all'||x.kind===k;
}
// A pending draft may have a better title than the file name or OCR guess.
// Do not index the draft of a personal ID or edits to an already saved record.
function draftKeywords(x){
 const d=x.review&&!personal(x)&&x.writing;
 if(!d||d.kind==='id')return '';
 return [d.name,d.title,d.issuer,d.category,d.project,d.date,d.schoolYear,d.gradeYear,d.term,d.location].join(' ');
}
function rows(scope=filter){
 const needle=query.toLowerCase().trim();
 return items.filter(x=>matches(x,scope)&&['schoolYear','gradeYear','term','stage','location'].every(k=>!extra[k]||x[k]===extra[k])&&(!extra.kind||x.kind===extra.kind)&&(!extra.cat||x.category===extra.cat)&&(!extra.level||x.level===extra.level)&&(!extra.prize||x.prize===extra.prize)&&
 (!extra.holder||x.holder===extra.holder)&&(!extra.year||(x.date||'').slice(0,4)===extra.year)&&(!extra.from||x.date&&x.date.padEnd(10,'9')>=extra.from)&&(!extra.to||x.date&&x.date<=extra.to)&&
 (!needle||[x.name,x.title,x.holder,x.number,x.category,x.issuer,x.date,x.expires,x.note,x.location,x.schoolYear,x.term,x.gradeYear,x.role,x.team,x.mentor,x.story,x.period,x.stage,x.score,x.grade,x.level,x.prize,x.project,x.major,x.hours,x.subtype,kindName(x),draftKeywords(x)].join(' ').toLowerCase().includes(needle)))
 .sort((a,b)=>{
  if(scope==='review'&&!order)return reviewFlow.rank(a)-reviewFlow.rank(b)||b.created-a.created;
  if(scope==='due'||scope==='expiring'||order===3)return remaining(a)-remaining(b)||b.created-a.created;
  if(order===1)return (b.date||'').localeCompare(a.date||'')||b.created-a.created;
  if(order===2)return a.name.localeCompare(b.name,'zh-CN');
  if(order===4)return (levels.indexOf(a.level)+1||99)-(levels.indexOf(b.level)+1||99);
  return b.created-a.created;
 });
}
function library(scroll=0){
 const title=filter==='trash'||filter==='archived'?groups[filter]:'全部档案';
 const chips=['all','award','cert','id','star','review','due'];
 if(filter==='expiring')chips.unshift('expiring');
 const head=filter==='trash'||filter==='archived'?bar(title,''):titlebar(title,act('choose',choosing?'取消':'批量管理',choosing?'':'save'));
 let search=`<div class="searchline"><div class="search">${icon('search',18)}<input id="query" placeholder="名称、单位、原件位置或年级" value="${esc(query)}" maxlength="100" enterkeyhint="search"><button id="clearQ" data-do="clearQ" aria-label="清除搜索" ${query?'':'hidden'}>${icon('close',17)}</button></div>${act('filters',Object.values(extra).some(Boolean)?'已筛选':'筛选','settings','','year')}</div>`;
 let strip=chips.includes(filter)?`<nav class="filters">${chips.map(k=>act('filter',groups[k],k==='star'?'star':'',k,'chip '+(k===filter?'active':''))).join('')}</nav>`:'';
 next('library',head+`<section class="home lib">${search+strip}
 ${filter==='trash'?'<p class="tip">可随时恢复。回收站不计入备份，永久删除需要再次确认。</p>':''}
 ${choosing?'<p class="tip">仅可选择已校对的奖状和证书。切换筛选会保留勾选。</p><div id="selectionScope" aria-live="polite" hidden></div>':''}
  <div id="reviewResume" hidden></div>
 <div class="order"><b id="result"></b>${choosing?act('selectAll','选中当前结果'):['due','expiring'].includes(filter)?'按到期日排序':act('order',[filter==='review'?'校对顺序':'最近添加','签发日期','名称排序','到期时间','获奖级别'][order],'sort')}</div>
 <div id="archiveHint" hidden></div><div class="grid"></div><button id="moreCards" class="secondary" data-do="moreCards" hidden>显示更多档案</button></section>`+(choosing?' <div class="pickbar"></div>':nav('library')),0);
 $('#query').oninput=e=>{query=e.target.value;$('#clearQ').hidden=!query;showCards();};
 $('#query').onkeydown=e=>{if(e.key==='Enter')e.target.blur();};
 if($('.filters')){$('.filters').scrollLeft=stripScroll;const a=$('.chip.active');if(a&&a.offsetLeft+a.offsetWidth>$('.filters').clientWidth+stripScroll)$('.filters').scrollLeft=a.offsetLeft-100;}
 showCards();while(rendered<cardResults.length&&document.documentElement.scrollHeight<scroll+innerHeight)appendCards();window.scrollTo(0,scroll);
}
const chunkSize=144;
let cardResults=[],rendered=0;
function appendCards(){
 const grid=screenEl.querySelector('.grid');
 if(!grid||page!=='library'||rendered>=cardResults.length)return;
 const start=rendered;rendered+=Math.min(chunkSize,cardResults.length-rendered);
 grid.insertAdjacentHTML('beforeend',cardResults.slice(start,rendered).map(card).join(''));
 // The unrotated cards already use object-fit. Only measure new sideways images.
 const rotated=[];
 for(let i=start;i<rendered;i++){
  if(cardResults[i].turn%2){const img=grid.children[i].querySelector('.pic img');if(img)rotated.push(img);}
 }
 if(rotated.length)fitImages(rotated);
 const more=$('#moreCards');if(more)more.hidden=rendered===cardResults.length;
}
window.addEventListener('scroll',()=>{
 if(page==='library'&&rendered<cardResults.length&&window.scrollY+window.innerHeight+550>=document.documentElement.scrollHeight)appendCards();
},{passive:true});
function syncChoices(){
 const visible=new Set(cardResults.map(x=>x.id));
 const usable=new Set(items.filter(availableInPack).map(x=>x.id));
 for(const id of chosen)if(!usable.has(id))chosen.delete(id);
 const outside=Array.from(chosen).filter(id=>!visible.has(id)).length;
 const scope=$('#selectionScope');
 if(scope){
  scope.hidden=!outside;
  scope.innerHTML=outside?`<span>已选 ${chosen.size} 份，${outside} 份不在当前结果中</span>${act('visibleOnly','只保留当前勾选')}`:'';
 }
 const bar=$('.pickbar');
 if(!bar.querySelector('[data-do=material]'))bar.innerHTML=act('unselect','清空')+act('bulkTag','标签')+act('material','','save','','primary');
 bar.querySelector('[data-do=material]').innerHTML=icon('save',18)+'整理与导出（'+chosen.size+'）';
}
function toggleCard(b,k){
 if(!choosing||!availableInPack(byId(k)))return;
 const on=!chosen.has(k);
 if(on)chosen.add(k);else chosen.delete(k);
 const tile=b.closest('.card');
 tile.classList.toggle('chosen',on);b.setAttribute('aria-pressed',String(on));
 tile.querySelector('.tick').innerHTML=on?icon('check',17):'';
 const button=$('.pickbar [data-do=material]');
 button.innerHTML=icon('save',18)+'整理与导出（'+chosen.size+'）';
 const count=$('#selectionScope span');if(count)count.textContent=count.textContent.replace(/^已选 \d+ 份/,'已选 '+chosen.size+' 份');
}
function refreshStars(){
 const found=rows();
 if(found.length!==cardResults.length||found.some((x,i)=>cardResults[i].id!==x.id))return showCards(true);
 // A favorite update sends a fresh catalog. Keep the tapped button, scroll
 // position and decoded images instead of rebuilding every loaded chunk.
 const grid=screenEl.querySelector('.grid');
 for(let i=0;i<rendered;i++){
  const x=found[i];
  if(!!x.star===!!cardResults[i].star)continue;
  const button=grid.children[i].querySelector('.star');
  if(button){
   button.setAttribute('aria-label',x.star?'取消收藏':'收藏');
   button.innerHTML=starIcon(x);
  }
 }
 cardResults=found;
}
function showCards(preserve=false){
 const found=rows(),previousCount=rendered,top=window.scrollY;
 const unchanged=cardResults.length===found.length&&cardResults.length&&cardResults[0].id===found[0].id;
 cardResults=found;rendered=0;
 $('#result').textContent=groups[filter]+'  ·  '+found.length;
 const start=$('#reviewResume');if(start){start.innerHTML=filter==='review'&&!choosing?reviewFlow.resume(found):'';start.hidden=!start.innerHTML;}
 const archived=!choosing&&query.trim()&&!['trash','archived'].includes(filter)?rows('archived').length:0;
 const jump=$('#archiveHint');
 jump.hidden=!archived;
 jump.innerHTML=archived?act('archived',found.length?'已归档也有 '+archived+' 份匹配':'在已归档中搜索（'+archived+'）','search'):'';
 const grid=screenEl.querySelector('.grid');
 grid.innerHTML=found.length?'':`<div class="noresult">${icon('folder',36)}<p>这里还没有符合条件的档案</p>${act(choosing?'clearSelectionFilter':'library','查看全部档案')}</div>`;
 $('#moreCards').hidden=true;
 if(found.length){
  appendCards();
  if(unchanged||preserve)while(rendered<previousCount&&rendered<found.length)appendCards();
 }
 if(choosing)syncChoices();
 if(preserve)window.scrollTo(0,top);
}
function options(values,value,empty='全部'){
 return `<option value="">${esc(empty)}</option>`+values.map(s=>`<option value="${esc(s)}" ${value===s?'selected':''}>${esc(s)}</option>`).join('');
}
function filters(){
 const f=(key,title,values)=>`<label class="field">${title}<select id="q-${key}">${options(unique(values),extra[key])}</select></label>`;
 const a=items.filter(x=>matches(x,filter)),visible=a.filter(x=>!nonPublic(x));
 sheet('筛选档案',`<div class="twin">${f('type','类型',a.map(kindName))}${f('cat','标签',visible.map(x=>x.category))}${f('level','获奖级别',visible.map(x=>x.level))}${f('prize','获奖等级',visible.map(x=>x.prize))}${f('holder','持有人',visible.map(x=>x.holder))}${f('year','年份',visible.map(x=>(x.date||'').slice(0,4)).sort().reverse())}
 ${['stage','schoolYear','gradeYear','term','location'].map(k=>f(k,labels[k],visible.map(x=>x[k]))).join('')}
 <label class="field">起始日期<input id="q-from" type="date" value="${extra.from||''}"></label><label class="field">截止日期<input id="q-to" type="date" value="${extra.to||''}"></label></div>
 <div class="actions">${act('resetFilters','重置','','','secondary')}${act('applyFilters','应用','','','primary')}</div>`);
 const type=$('#q-type');type.value=typeNames[extra.kind]||'';
}
function group(k){reset();filter=k;library();}
function openCollection(k){
 const origin={page,query,extra,order,filter,stripScroll,scroll:window.scrollY};
 reset();collectionOrigin=origin;filter=k;
 if(origin.page==='library'){query=origin.query;extra=origin.extra;}
 library();
}
function leaveCollection(){
 const from=collectionOrigin;
 reset();
 if(from&&from.page==='home')home(from.scroll);
 else if(from&&from.page==='library'){
  filter=from.filter;stripScroll=from.stripScroll;query=from.query;extra=from.extra;order=from.order;library(from.scroll);
 }else me();
}
function refreshScanCard(id){
 if(page!=='library'&&page!=='home')return;
 const x=byId(id),onHome=page==='home';
 // Unfiltered pending cards always hide the document. Recognition only
 // changes their status. Keep the rest of the grid, scroll and focus intact.
 if(x&&matches(x,'review')&&(onHome||(!choosing&&!order&&
    (filter==='review'||filter==='all')&&!query.trim()&&!Object.values(extra).some(Boolean)))){
  if(onHome){
   const all=active();
   screenEl.querySelectorAll('.quick [data-do="group"]').forEach(btn=>{
    btn.querySelector('b').textContent=all.filter(v=>matches(v,btn.dataset.key)).length;
   });
  }
  if(!onHome){
   const i=cardResults.findIndex(row=>row.id===id);
   if(i>=0)cardResults[i]=x;
   if(i>=rendered)return;
  }
  const button=/^[a-zA-Z0-9_-]+$/.test(id)&&screenEl.querySelector('.grid .open-card[data-key="'+id+'"]');
  if(button){
   const status=button.querySelector('p');
   if(status)status.textContent=reviewHint(x);
   return;
  }
 }
 if(!onHome)showCards(true);
}
function remember(){previous=page;homeScroll=window.scrollY;stripScroll=$('.filters')?$('.filters').scrollLeft:0;}
function returnTo(){
 selected='';editing=null;
 if(previous==='wall')wall(homeScroll);else if(previous==='library')library(homeScroll);
 else if(previous==='stats')stats(homeScroll);
 else home(homeScroll);
}

function detail(id,stay=false){
 if(!['detail','edit'].includes(page))remember();
 selected=id;editing=null;const x=current();
 if(!x)return returnTo();
 if(x.review&&!x.trashed)return edit(x,false);
 if(!stay||!x.back)showBack=false;
 const side=showBack&&x.back?x.back:x,priv=personal(x),sensitive=priv||x.writing&&x.writing.kind==='id';
 const row=(name,v)=>v?`<div class="row"><span class="row-label">${name}</span><span class="value">${esc(v)}</span></div>`:'';
 const full=`<button class="pic preview" data-do="zoom">${thumb(side,true)}<span class="zoomtag">${icon('zoom',14)}查看大图</span></button>`;
 const picture=x.textOnly?'<div class="noPhoto">'+icon('lock',23)+'已登记信息，未保存照片</div>':sensitive?`<button class="pic preview shield" data-do="reveal">${icon('lock',28)}点按查看${showBack?'背面':'正面'}</button>`:full;
 const number=x.number?`<div class="row"><span class="row-label">编号</span><span class="value" id="serial">•••• ${esc(x.number.length>6?x.number.slice(-4):'')}</span><button data-do="number" aria-label="显示或隐藏编号">${icon('eye',18)}</button></div>`:'';
 const btn=x.trashed?'':act('edit',x.writing?'继续编辑':'编辑');
 next('detail',bar('档案详情',btn)+`<section class="content">
 ${priv&&!x.trashed&&!x.textOnly?`<div class="sides">${act('front','正面','','','chip '+(!showBack?'active':''))}${x.back?act('backSide','背面','','','chip '+(showBack?'active':'')):act('addBack','添加背面','add','','chip')}</div>`:''}
 <div id="viewslot">${picture}</div>
 ${x.trashed?`<h2 style="margin:18px 0">${esc(displayName(x))}</h2>${act('undo','恢复档案','restore','','primary')}${act('purge','永久删除','trash','','remove')}`:`
 <div class="info-title"><div><h2>${esc(x.name)}</h2><span class="tag">${esc(list([kindName(x),x.subtype,x.category]))}</span></div>${starBtn(x)}</div>
 <div class="group">
 ${row('原件位置',x.location)+row('当前版本',x.versionLabel)+row('成长阶段',list([x.stage,x.gradeYear]))+row('学年学期',list([x.schoolYear,x.term]))+row('考试成绩',x.score)+row('证书等级',x.grade)+row('获奖项目',x.project)+row('获奖级别',x.level)+row('获奖等级',x.prize)+row('专业',x.major)+row('培训学时',x.hours)}
 ${row('持有人',x.holder)+number+row(x.kind==='award'?'获奖日期':'签发日期',x.date)+row('颁发单位',x.issuer)}
 ${row('有效期至',x.indefinite?'长期':x.expires?list([x.expires,dueText(x)]):'')+row('提醒',x.remind?'提前 '+x.remind+' 天':'')+row('原始标题',x.title)}
 ${x.textOnly?'':row('原件',side.ext.toUpperCase()+' · '+(side.bytes>=1048576?(side.bytes/1048576).toFixed(1)+' MB':Math.max(1,Math.round(side.bytes/1024))+' KB'))}</div>
 ${x.kind==='award'?act('pin',x.pinned?'取消荣誉墙置顶':'置顶到荣誉墙','award',x.id):''}
 ${(x.mentor||x.team||x.role||x.period||x.story)?'<div class="group">'+row('活动时间',x.period)+row('指导老师',x.mentor)+row('合作成员',x.team)+row('我的角色',x.role)+(x.story?'<p class="memo">'+esc(x.story)+'</p>':'')+'</div>':''}
 ${x.note?`<div class="group"><div class="row" style="border:0"><b>备注</b></div><p class="memo">${esc(x.note)}</p></div>`:''}
 <div id="rawSlot">${rawAction(x)}</div>
 ${x.damaged?'<div class="warning">有文件缺失或未通过校验。请从「我的」检查本机文件。</div>':''}
 ${x.textOnly?'':filesBlock(x)}
 ${x.textOnly?'':'<div class="start">'+(!sensitive?act('single','导出材料','file','','primary'):priv?act('privateCopy','制作'+(x.back?(showBack?'背面':'正面'):'')+'副本','lock','','primary'):'<p class="tip">草稿已改为个人证件，请先核对并保存，再制作副本。</p>')+act('export','导出'+(x.back?(showBack?'背面':'正面'):'')+'原件','save','','secondary')+'</div>'}
 <div class="actions">${act('archive',x.archived?'取消归档':'归档','archive')}${act('remove','移入回收站','trash')}</div>
 ${showBack?act('detach','单独移除背面','','','remove'):''}`}</section>`,stay?window.scrollY:0);
}
function textField(k,label,value='',placeholder='',hint=''){
 return `<label class="field">${label}${hint?`<small>${hint}</small>`:''}<input id="${k}" maxlength="${k==='category'?32:120}" placeholder="${esc(placeholder)}" value="${esc(value)}" autocomplete="off"></label>`;
}
function selectField(k,label,choices,value='',empty='请选择'){
 return `<label class="field">${label}<select id="${k}">${options(choices,value,empty)}</select></label>`;
}
function combo(k,label,choices,value){
 return textField(k,label,value,'可选或自填').replace('<input ',`<input list="${k}List" `)+`<datalist id="${k}List">${unique(choices).map(c=>`<option value="${esc(c)}"></option>`).join('')}</datalist>`;
}
function edit(x,fresh){
 if(!['detail','edit'].includes(page))remember();
 clearTimeout(draftTimer);draftStarted=false;lastDraft='';waitingDraft=0;saveInFlight=false;
 editing=Object.assign({turn:0,kind:'award'},x,x.writing||{});
 if(editing.textOnly||editing.back||editing.privateImport)editing.kind='id';
 selected=x.id;isNew=fresh;rawText='';scanFields=null;
 const r=editing;
 const expires=r.expires||'';
 const reviewStrip=reviewFlow.enter(x,fresh);
 const pageChoice=r.pages>300?`<label class="jumpPage">第<input id="whichPage" type="number" inputmode="numeric" min="1" max="${r.pages}" value="1" aria-label="输入识别页码">页</label>`:
  r.pages>1?`<select id="whichPage" aria-label="选择识别页">${Array.from({length:r.pages},(_,i)=>`<option value="${i}">第 ${i+1} 页</option>`).join('')}</select>`:'';
 next('edit',bar(fresh?'添加档案':x.review?'校对档案':'编辑档案',act('save','保存'))+`<div class="content">${reviewStrip}
 ${r.textOnly?'<div class="noPhoto">'+icon('id',26)+'只登记信息，无需上传照片</div>':`<div class="editpic"><button class="pic preview" data-do="zoom">${thumb(r,true)}</button><button class="turn" data-do="rotate">${icon('turn',16)}旋转</button></div>
 <div class="scanline">${r.ext!=='pdf'?act('crop','校正','zoom'):icon('scan',17)}<span id="scanStatus"></span>${pageChoice}${act('scan','识别')}</div>`}
 <div id="suggestions" hidden></div>
 <div class="draftline">${icon('lock',14)}<span id="draftState">${x.writing?'已找回上次编辑的内容':'编辑时自动保存到本机'}</span></div>
 ${x.duplicate?'<div class="warning">已存在相同原件，保存将保留两份。</div>':x.similar?'<div class="warning">有一张照片的版面很相似，请检查是否重复。</div>':''}
 ${r.quality?'<div class="warning">'+esc(r.quality)+'</div>':''}
 ${selectField('type','档案类型',Object.values(typeNames),typeNames[r.kind],'选择类型')}
 ${textField('name','档案名称',r.name,'例如，校园运动会接力赛冠军','必填')}
 <div class="naming">${act('suggestName','按日期和类型生成名称','edit')}</div>
 <div id="kfields"></div>
 ${textField('holder','持有人',r.holder,'可留空')}
 ${textField('issuer','颁发单位',r.issuer,'学校、机构或主办方')}
 <label class="field">日期<small>可只填年或年月</small><div class="datewrap"><input id="date" maxlength="10" value="${esc(r.date)}" placeholder="2026 或 2026-05-16"><span>${icon('date',20)}<input type="date" id="picker" aria-label="从日历选择日期" value="${r.date&&r.date.length===10?esc(r.date):''}"></span></div></label>
 ${textField('number','编号',r.number,'可留空，保留开头的零')}
 <div id="validity"><label class="field">有效期至<input type="date" id="expires" value="${esc(expires)}"></label>
 <label class="check"><input type="checkbox" id="long" ${r.indefinite?'checked':''}>长期有效</label>
 <div id="alertBox">${selectField('remind','到期提醒',['提前 30 天','提前 60 天','提前 90 天'],r.remind?'提前 '+r.remind+' 天':'','不提醒')}<p class="tip">通知只提示有档案即将到期，具体时间由手机系统安排。</p></div></div>
 ${combo('stage','成长阶段',['小学','初中','高中','中职','大学','研究生','工作'],r.stage)}
 ${lifeFields(r)}
 ${combo('category','标签',presets.concat(items.filter(a=>!nonPublic(a)).map(a=>a.category)),r.category)}
 ${textField('title','原始标题',r.title,'证书上的原文标题')}
 <label class="field">备注<textarea id="note" maxlength="2000" placeholder="记下重要细节">${esc(r.note)}</textarea></label>
 <label class="check"><input type="checkbox" id="fav" ${r.star?'checked':''}>加入收藏</label>
  ${reviewStrip?'<div class="followReview">'+reviewFlow.primary(selected)+'</div>':'<button class="primary" data-do="save">'+icon('check',20)+(x.review&&!fresh?'校对完成，保存档案':'保存档案')+'</button>'}${!fresh&&x.review?act('remove','移入回收站','trash','','remove'):''}</div>`);
 $('#picker').onchange=e=>{$('#date').value=e.target.value;};
 $('.content').addEventListener('input',scheduleDraft);$('.content').addEventListener('change',scheduleDraft);
 $('.content').addEventListener('input',e=>{
  if(e.target.classList.contains('suggested')){e.target.classList.remove('suggested');suggestionStatus();}
 });
 const subtypes={};
 $('#type').onchange=()=>{
  rememberSpecific();subtypes[r.kind]=r.subtype;
  r.kind=typeKey();r.subtype=subtypes[r.kind]||'';kindFields();
  const box=$('#suggestions');
  if(r.kind==='id'&&box.dataset.history)invalidateScan();
  else if(box.hidden)offerReviewEvidence();
 };
 $('#type option').disabled=true;
 if(x.back||x.privateImport||x.textOnly)$('#type').disabled=true;
 if(x.activeFile)for(const option of $('#type').options)if(option.value===typeNames.id)option.disabled=true;
 $('#expires').onchange=()=>{$('#long').checked=false;validity();};
 $('#long').onchange=()=>{if($('#long').checked)$('#expires').value='';validity();};
 $('#remind').onchange=()=>{if($('#remind').value&&!notifications)send('notices');};
 const picker=$('#whichPage');
 if(picker){
  setScanPage(picker,Number.isInteger(r.scanPage)&&r.scanPage>=0&&r.scanPage<r.pages?r.scanPage:0);
  picker.onchange=changeScanPage;renderScanPage();
 }
 kindFields();scanStatus();setupTerm();formOriginal=JSON.stringify(readForm());
 offerReviewEvidence();
}
function typeKey(){return Object.keys(typeNames).find(k=>typeNames[k]===$('#type').value)||'other';}
function rememberSpecific(){
 for(const k of ['project','level','prize','major','hours','score','grade','subtype'])if($('#'+k))editing[k]=fieldValue(k);
}
function validity(){
 const box=$('#validity');
 if($('#expires').value||$('#long').checked)box.dataset.used='1';
 const avail=typeKey()!=='award'||!!box.dataset.used;
 box.hidden=!avail;$('#expires').disabled=$('#long').checked;
 $('#alertBox').hidden=!avail||!$('#expires').value;
}
function kindFields(extra=[]){
 const k=typeKey(),r=editing;
 // A certificate can contain fields from several types. Never turn an
 // unrendered value into an implicit deletion on save or auto-draft.
 const show=(kind,...keys)=>k===kind||keys.some(key=>r[key]||extra.includes(key));
 const sub=types[k].concat(items.filter(x=>x.kind===k&&!nonPublic(x)).map(x=>x.subtype));
 let out=combo('subtype','细分类型',sub,r.subtype);
 if(show('award','project','level','prize'))out+=textField('project','获奖项目',r.project,'比赛或活动名称')+'<div class="twin">'+combo('level','获奖级别',levels,r.level)+combo('prize','获奖等级',prizes,r.prize)+'</div>';
 if(show('career','score','grade'))out+='<div class="twin">'+textField('score','考试成绩',r.score,'如 528')+textField('grade','证书等级',r.grade,'如 二级')+'</div>';
 if(show('course','hours'))out+=textField('hours','培训学时',r.hours);
 if(show('school','major'))out+=textField('major','专业',r.major);
 if($('#academics'))$('#academics').hidden=k==='id';
 if(k==='id'&&!r.textOnly)out+='<p class="warning">列表会隐藏证件原图和编号，保存后可添加背面。建议在「我的」开启应用锁。</p>';
 $('#kfields').innerHTML=out;validity();
}
function revealFields(keys){
 if(keys.some(k=>['project','level','prize','major','hours','score','grade'].includes(k)&&!$('#'+k))){
  rememberSpecific();kindFields(keys);
 }
}
function readForm(){
 const data={id:editing.id,kind:typeKey(),fix:editing.fix||'',turn:editing.turn,hasBack:!!editing.back,star:$('#fav').checked,review:false,note:fieldValue('note')};
 for(const k of Object.keys(labels).concat(['name']))data[k]=fieldValue(k);
 data.indefinite=$('#long').checked;
 data.remind=data.expires?Number((fieldValue('remind').match(/\d+/)||['0'])[0]):0;
 return data;
}
function validDates(data){
 const valid=(value,full)=>{
  if(!value)return true;
  if(!/^\d{4}(-\d{2}(-\d{2})?)?$/.test(value)||full&&value.length!==10)return false;
  const [y,m=1,d=1]=value.split('-').map(Number);
  const leap=y%4===0&&(y%100!==0||y%400===0);
  return y>0&&m>0&&m<=12&&d>0&&d<=[31,leap?29:28,31,30,31,30,31,31,30,31,30,31][m-1];
 };
 if(!valid(data.date,false)){toast('请检查日期，可填年、年月或完整日期，例如 2026-05-16');return false;}
 if(!valid(data.expires,true)){toast('请填写完整有效的到期日');return false;}
 if(data.expires&&data.date>data.expires){toast('到期日不能早于签发日期');return false;}
 return true;
}
function save(advance=false){
 const x=readForm();
 if(!x.name){syncDraft(false);$('#name').focus();return toast('请填写名称');}
 if(!validDates(x)){syncDraft(false);return;}
 if(advance&&!reviewFlow.markAdvance())return;
 clearTimeout(draftTimer);saveInFlight=true;send('save',x,'正在加密保存…');
}
function setScanPage(picker,number){
 picker.dataset.page=String(number);
 picker.value=String(number+(picker.tagName==='INPUT'?1:0));
}
function scanPage(){
 const picker=$('#whichPage');
 return !picker?0:Number(picker.tagName==='INPUT'?picker.dataset.page:picker.value);
}
function renderScanPage(){
 const x=editing,n=scanPage(),img=$('.editpic .pic img');
 if(!img)return;
 const key=x.displayId||x.id;
 const src=(n===0?'thumb/'+key:'view/'+key+'/'+n)+(x.fix?'?fix='+x.fix:'');
 img.alt='第 '+(n+1)+' 页';
 const label=$('.editpic .filepdf');
 if(label)label.textContent='PDF · '+(n+1)+' / '+x.pages;
 img.onerror=()=>{if(img.getAttribute('src')===src)toast('本页预览失败，请重新选择页码');};
 if(img.getAttribute('src')!==src)img.src=src;
}
function invalidateScan(){
 if(scanning.delete(editing.id))direct('cancelScan',{id:editing.id});
 rawText='';scanFields=null;
 $('#suggestions').hidden=true;$('#suggestions').innerHTML='';delete $('#suggestions').dataset.history;
 for(const el of document.querySelectorAll('.content .suggested'))el.classList.remove('suggested');
 scanStatus('可重新识别，保留已填内容');
}
function changeScanPage(){
 const picker=$('#whichPage');
 if(picker.tagName==='INPUT'){
  const n=Number(picker.value);
  if(!Number.isInteger(n)||n<1||n>editing.pages){
   setScanPage(picker,scanPage());
   toast('请输入 1 至 '+editing.pages+' 之间的页码');return;
  }
  setScanPage(picker,n-1);
 }
 invalidateScan();renderScanPage();offerReviewEvidence();
}
function scanStatus(msg){
 if(page!=='edit'||!$('#scanStatus'))return;
 const on=scanning.has(editing.id);
 $('#scanStatus').setAttribute('role','status');$('#scanStatus').textContent=on?'本机识别中，可先填写':msg||(editing.scanned?'已识别，请核对':'离线识别');
 $('[data-do=scan]').disabled=on;
}
function suggestionStatus(){
 const n=document.querySelectorAll('.content .suggested').length;
 const compare=!!$('#suggestions [data-do=suggest]');
 if(!$('#suggestions').hidden)scanStatus(n?'请核对 '+n+' 个标色项':compare?'已保留手填，建议可对照':'已识别，可查看原文');
}
function canReadEvidence(){
 if(page!=='edit'||isNew||!editing||!editing.review||personal(editing)||typeKey()==='id'||scanning.has(selected))return false;
 const x=current();
 return x&&x.review&&x.hasReviewText&&!x.trashed&&!x.archived&&!personal(x)&&
  !(x.writing&&x.writing.kind==='id')&&scanPage()===(x.scanPage||0)&&
  (editing.turn||0)===(x.turn||0)&&(editing.fix||'')===(x.fix||'')&&(editing.displayId||editing.id)===(x.displayId||x.id);
}
function offerReviewEvidence(){
 if(!canReadEvidence())return;
 const box=$('#suggestions');
 box.dataset.history='1';box.hidden=false;
 box.innerHTML='<div class="suggest">'+act('reviewEvidence','查看识别依据','file')+'</div>';
 scanStatus('已识别，请核对');
}
function reviewEvidence(data){
 if(!canReadEvidence()||selected!==data.id||scanPage()!==data.page||current().scanned!==data.scanned||!data.raw)return;
 $('#suggestions').dataset.history='1';
 rawText=data.raw;scanFields=Object.assign({},data.fields);
  if($('#type').disabled||(editing.activeFile&&scanFields.kind==='id'))delete scanFields.kind;
 $('#suggestions').hidden=false;
 $('#suggestions').innerHTML=`<div class="suggest">${act('seeRaw','查看原文','file')}${Object.keys(scanFields).length?act('suggest','对照建议','scan'):''}</div>`;
 // Never re-apply a result to a saved draft. Only flag values already present.
 for(const key of Object.keys(scanFields)){
  const el=document.getElementById(key);
  if(el&&el.value&&el.value===scanFields[key]&&el.closest('.content'))el.classList.add('suggested');
 }
 suggestionStatus();showRaw(rawText,editing.pages>1?scanPage():-1);
}
function suggestResult(data){
 if((data.page!=null&&data.page!==scanPage())||(data.source&&data.source!==(editing.displayId||editing.id))||
    (data.turn!=null&&data.turn!==(editing.turn||0))||(data.fix!=null&&data.fix!==(editing.fix||''))){
  scanStatus('预览已切换，请重新识别');return;
 }
 if(!data.raw){scanStatus('未读到文字，可手填');return;}
 delete $('#suggestions').dataset.history;
 rawText=data.raw;scanFields=Object.assign({},data.fields);
 for(const el of document.querySelectorAll('.content .suggested'))el.classList.remove('suggested');
 // Show the same category choices as the visible form. A disabled type
 // cannot be applied, even if the scan suggested an otherwise valid type.
 if($('#type').disabled||(editing.activeFile&&scanFields.kind==='id'))delete scanFields.kind;
 const f=scanFields;
 const pristine=!editing.writing&&(isNew||editing.review)&&JSON.stringify(readForm())===formOriginal;
 if(f.kind&&pristine&&typeKey()!==f.kind){
  $('#type').value=typeNames[f.kind];$('#type').onchange();
 }
 if(pristine)revealFields(Object.keys(f));
 let differences=false;
 for(const k of Object.keys(f)){
  if(k==='indefinite'){
   if(pristine&&!$('#expires').value)$('#long').checked=true;
   else if(!$('#long').checked)differences=true;
   continue;
  }
  if(k==='kind'){if(typeKey()!==f.kind)differences=true;continue;}
  let el=$('#'+k);
  if(!el||k==='expires'&&$('#long').checked){differences=true;continue;}
  if(pristine&&(!el.value||k==='name')){el.value=f[k];el.classList.add('suggested');}
  else if(el.value!==f[k])differences=true;
 }
 suggestTerm();validity();if(pristine)scheduleDraft();
 $('#suggestions').hidden=false;
 $('#suggestions').innerHTML=`<div class="suggest">${act('seeRaw','查看原文','file')}${differences?act('suggest','查看建议','scan'):''}</div>`;
 suggestionStatus();
}
function offer(){
 const f=scanFields;
 const rows=Object.keys(f).map(k=>`<label class="check"><input type="checkbox" data-field="${k}"><span>${k==='kind'?'类型':k==='name'?'档案名称':k==='indefinite'?'长期有效':labels[k]}　${esc(k==='kind'?typeNames[f[k]]:k==='indefinite'?'是':f[k])}</span></label>`).join('');
 sheet('选择要采用的建议',rows+act('useFields','应用选中内容','','','primary'));
}
function useFields(){
 const fields=scanFields;
 if(!fields){dismiss();return;}
 const list=Array.from(overlay.querySelectorAll('input:checked')).map(x=>x.dataset.field);
 if(list.includes('kind')&&editing.activeFile&&fields.kind==='id')return toast('请先切换到初始原件，再改为个人证件');
 if(list.includes('kind')&&!editing.back&&!editing.privateImport&&!editing.textOnly){
  if(typeKey()!==fields.kind){$('#type').value=typeNames[fields.kind];$('#type').onchange();}
 }
 revealFields(list);
 let missing=0;
 for(const k of list)if(k!=='kind'){
  if(k==='indefinite'){$('#long').checked=true;$('#expires').value='';continue;}
  const el=$('#'+k);
  if(el){el.value=fields[k];if(k==='expires')$('#long').checked=false;el.classList.add('suggested');}
  else missing++;
 }
 suggestTerm();validity();dismiss();scheduleDraft();suggestionStatus();if(missing)toast('部分字段与当前类型不符，未填入');
}


function correction(){
 const original=[[0,0],[1,0],[1,1],[0,1]];
 const stored=editing.fix?editing.fix.split(',').map(Number):null;
 let p=stored?original.map((pt,i)=>[stored[2*i]/1000,stored[2*i+1]/1000]):original.slice();
 sheet('裁剪与校正',`<p>将四角拖到纸张边缘。校正用于预览、识别和材料导出，原件保持不变。</p>
 <div class="canvasbox"><canvas id="cropView" width="500" height="300"></canvas></div><div class="tools">${act('detect','自动找边','scan')}${act('resetCrop','还原','restore')}<label class="check"><input type="checkbox" id="contrast" ${stored&&stored[8]?'checked':''}>增强</label></div>${act('useCrop','应用校正','check','','primary')}`);
 const canvas=$('#cropView'),ctx=canvas.getContext('2d'),img=new Image();
 const clamp=v=>Math.min(1,Math.max(0,v));
 let w,h,edge=24,drag=-1,loaded=false;
 const valid=pts=>pts.every((a,i)=>{
  const b=pts[(i+1)%4],c=pts[(i+2)%4];
  return (b[0]-a[0])*(c[1]-b[1])-(b[1]-a[1])*(c[0]-b[0])>.018;
 });
 function paint(){
  if(!loaded)return;
  ctx.fillStyle='#3f3433';ctx.fillRect(0,0,canvas.width,canvas.height);
  ctx.drawImage(img,edge,edge,w,h);
  ctx.beginPath();p.forEach(([x,y],i)=>ctx[i?'lineTo':'moveTo'](edge+x*w,edge+y*h));ctx.closePath();
  ctx.strokeStyle='#ffd36f';ctx.lineWidth=4;ctx.stroke();ctx.fillStyle='#ffefad24';ctx.fill();
  const radius=11*canvas.width/Math.max(120,canvas.getBoundingClientRect().width);
  p.forEach(([x,y])=>{ctx.beginPath();ctx.arc(edge+x*w,edge+y*h,radius,0,Math.PI*2);ctx.fillStyle='#962a40';ctx.fill();ctx.strokeStyle='#fff8e6';ctx.lineWidth=3;ctx.stroke();});
 }
 function detect(){
  if(!loaded)return;
  try{
   ctx.drawImage(img,edge,edge,w,h);
   const data=ctx.getImageData(edge,edge,w,h).data;
   const lum=(x,y)=>{const j=4*(y*w+x);return .299*data[j]+.587*data[j+1]+.114*data[j+2];};
   let bg=[];
   for(let i=0;i<30;i++){const x=Math.floor(i*(w-1)/30),y=Math.floor(i*(h-1)/30);bg.push(lum(x,1),lum(x,h-2),lum(1,y),lum(w-2,y));}
   const threshold=Math.max(120,bg.sort((a,b)=>a-b)[60]+29);
   let scores=[-9,-9,-9,-9],pts=original.slice();
   for(let y=2;y<h-2;y+=2)for(let x=2;x<w-2;x+=2){
    if(lum(x,y)<threshold||lum(x-2,y)<threshold||lum(x+2,y)<threshold||lum(x,y-2)<threshold||lum(x,y+2)<threshold)continue;
    const u=x/w,v=y/h;
    [-u-v,u-v,u+v,v-u].forEach((d,i)=>{if(d>scores[i]){scores[i]=d;pts[i]=[clamp(u+(original[i][0]===0?-4:4)/w),clamp(v+(original[i][1]===0?-4:4)/h)];}});
   }
   if(scores.every(n=>n>-9)&&valid(pts))p=pts;
   else toast('边缘不清晰，请手动调整');
  }catch(err){toast('请手动调整四角');}
  paint();
 }
 function pointer(e){
  const b=canvas.getBoundingClientRect();
  return [((e.clientX-b.left)/b.width*canvas.width-edge)/w,((e.clientY-b.top)/b.height*canvas.height-edge)/h];
 }
 canvas.onpointerdown=e=>{
  if(!loaded)return;
  const [x,y]=pointer(e);const ds=p.map(([u,v])=>Math.hypot((u-x)*w,(v-y)*h));
  drag=ds.indexOf(Math.min(...ds));canvas.setPointerCapture(e.pointerId);
 };
 canvas.onpointermove=e=>{if(drag<0)return;const next=p.slice();next[drag]=pointer(e).map(clamp);if(valid(next)){p=next;paint();}};
 canvas.onpointerup=canvas.onpointercancel=()=>drag=-1;
 img.onload=()=>{
  const scale=Math.min(750/img.width,800/img.height);
  w=Math.max(6,Math.round(img.width*scale));h=Math.max(6,Math.round(img.height*scale));
  edge=Math.max(20,Math.round(Math.max(w,h)/21));
  canvas.width=w+2*edge;canvas.height=h+2*edge;loaded=true;paint();
 };
 img.onerror=()=>toast('无法读取原图');
 img.src='view/'+(editing.displayId||editing.id)+'/0';
 $('[data-do="detect"]').onclick=detect;
 $('[data-do="resetCrop"]').onclick=()=>{p=original.slice();$('#contrast').checked=false;paint();};
 $('[data-do="useCrop"]').onclick=()=>{
  if(!loaded)return;
  let fix=p.map(pt=>pt.map(v=>Math.round(v*1000)).join(',')).join(',')+','+Number($('#contrast').checked);
  editing.fix=fix==='0,0,1000,0,1000,1000,0,1000,0'?'':fix;
  $('.editpic .pic').innerHTML=thumb(editing,true);invalidateScan();offerReviewEvidence();dismiss();fit();scheduleDraft();toast('已更新预览，保存后生效');
 };
}

function add(back=false){
 sheet(back?'收录证件背面':'添加档案',option(back?'backGallery':'gallery','image','从相册选择',back?'选择一张背面照片':'每行 3–6 张，可按相册和月份查找')+
 option(back?'backPdf':'pdfPick','file','选择 PDF',back?'选一份背面文件，导入前可预览首页':'在应用内浏览常用文件夹，搜索和多选')+
 `<div class="pdfPair">${act(back?'backPhoto':'photo','拍照收录','camera','','secondary')}${act(back?'backPick':'pick','系统文件','folder','','secondary')}</div>`+(back?'':option('privateMenu','id','收录证件','正反面分开保存，列表隐藏原图')+option('register','date','只登记证件','仅记信息和到期提醒，无需照片'))+
 `<div class="hint">${icon('lock',16)}${back?'背面与正面保存在同一份档案里。':'单份导入会打开校对页。多份导入会先保存到待校对列表，自动跳过重复原件。'}</div>`);
}
function me(){
 const line=(action,ic,name,hint)=>option(action,ic,name,hint);
 next('me',titlebar('我的')+`<section class="home">
 <div class="private">${icon('lock',26)}<div><b>本机加密保存</b><p>无需登录，应用不申请联网权限</p></div></div>
 ${line('lock','lock','应用锁',lockOn?'已开启，返回应用时需要验证':'未开启，点按使用手机锁屏验证')}
 ${line('notices','time','有效期提醒',notifications?'通知已允许，在每份档案中设置提前天数':'通知未开启，首页仍会显示到期信息')}
 ${line('backupMenu','archive','备份与恢复',healthText())}
 ${line('packs','folder','我的材料包','常用材料组合、排序与导出')}
 ${line('appearance','settings','主题与荣誉墙','配色、相框、首页入口与常用水印')}
 ${line('enrollment','institute','入学年份与学期','按阶段设置，自动建议学年与学期')}
 ${line('audit','check','检查本机文件','验证加密原件、背面、附件和缩略图')}
 ${line('archived','folder','已归档','共 '+items.filter(x=>matches(x,'archived')).length+' 份，不在首页展示')}
 ${line('trash','trash','回收站','共 '+items.filter(x=>x.trashed).length+' 份，可恢复或永久删除')}
 ${line('about','file','关于荣誉册','ZeMedalBook 4.4.0 · 隐私与许可')}</section>`+nav('me'));
}
const noticeNames={project:'MITNC-1.0',components:'组件和模型来源',paddle:'PaddleOCR',rapid:'RapidOCR',runtime:'ONNX Runtime',notices:'第三方版权声明'};
function about(){
 sheet('关于荣誉册',`<div class="zeMark"><span aria-hidden="true">Ze</span><div><b>ZeMedalBook</b><small>荣誉册 4.4.0 · © 2026 Ze</small></div></div>
 <p>在手机上收好每一份荣誉。无需注册，文字识别在本机完成。</p>
 ${option('privacyInfo','lock','隐私政策','权限、文件存储、删除与反馈')}
 ${option('usageInfo','check','使用须知','换机、备份、识别与导出风险')}
 ${option('licenseMenu','file','软件许可与致谢','MITNC-1.0 和第三方组件')}
 <p class="hint">问题反馈请使用虚构样本，不要发送真实证件、备份或密码。</p>`);
}
function infoPage(privacy){
 sheet(privacy?'隐私政策':'使用须知',`<div class="zeInfo">${privacy?`
 <small>荣誉册 4.4.0 · 2026 年 12 月</small>
 <h3>谁能看到档案</h3><p>应用不申请联网权限，不设账号、广告或分析服务。导入的原件、预览、识别文字、字段和草稿在本机加密保存。解锁手机的人可能看到档案，建议在「我的」开启应用锁。</p>
 <h3>相册、相机和文件夹</h3><p>相册权限用于显示可访问照片、缩略图和月份。也可点「系统文件」单独选取。拍照调用系统相机。PDF 文件夹只在你授权后读取，包括子文件夹。仅确认导入的文件会收录。</p>
 <p>可在系统设置撤销相册权限，或在「选择 PDF → 管理」移除文件夹授权。撤销不会删除已导入副本。所选云盘、输入法和系统相机按各自设置处理数据。</p>
 <h3>本机记录与提醒</h3><p>预览、拍照、识别和恢复时可能产生临时文件。用完后尝试清理，中断可能导致短暂残留。应用锁开关、提醒日期和部分显示偏好另存在本机。加密备份可携带外观、入学年份、学期与常用水印，恢复时由你勾选。应用锁、系统授权和备份提醒需在新设备单独设置。通知不显示姓名或证件号，可在系统设置关闭。开机权限用于保留提醒任务。</p>
 <h3>删除和分享</h3><p>移入回收站后仍可恢复，需在回收站永久删除。删除本机档案不会清除相册、原始 PDF、外部备份或已导出的文件。未加密的导出副本由你自行管理。</p>
 <h3>问题反馈</h3><p>请在项目 GitHub 的 Issues 使用虚构资料说明步骤。不要附原件、备份、密码、个人信息或未脱敏的截图。安全问题请按仓库 SECURITY.md 私下报告。</p>`:`
 <h3>换机或升级前</h3><p>到「我的 → 备份与恢复」导出加密备份，复制到另一台设备，用「校验或恢复备份」检查后选「只校验」。确认新机能恢复前，保留旧机数据和旧备份。不要依赖系统换机工具。</p>
 <h3>备份与密码</h3><p>回收站不参与备份。请单独保管 HBK 密码，遗忘后无法找回。卸载或清除应用数据可能导致本机资料永久丢失。旧版 ZIP 备份没有加密。</p>
 <h3>识别与提醒</h3><p>识别结果可能有误，应用不鉴定证书真伪。请对照原件核实姓名、编号和日期。通知可能受手机省电和权限设置影响，重要期限请另行记录。</p>
 <h3>导出前请核对</h3><p>原件、Word、Excel、PDF、长图和材料 ZIP 都不受备份密码保护。请逐页检查标题、二维码、编号和附图。图片版 PDF 不保留原文件的电子签名和文本层。</p>`}</div>
 ${act('about','返回关于荣誉册','back','','secondary')}`);
}
function licenseMenu(){
 sheet('软件许可与致谢',`<p>原创部分采用 MIT + NO CLAUDE 1.0。第三方库、模型和相关文件保留各自的上游许可。下列文本随应用提供，离线可读。</p>
 <div class="zeNotices">${Object.keys(noticeNames).map(k=>act('noticePage',noticeNames[k],'file',k,'secondary')).join('')}</div>
 ${act('about','返回关于荣誉册','back','','secondary')}`);
}
function noticePage(name){
 if(!Object.prototype.hasOwnProperty.call(noticeNames,name))return;
 sheet(noticeNames[name],`<pre id="noticeText" data-name="${name}" aria-live="polite">正在读取…</pre>${act('licenseMenu','返回许可列表','back','','secondary')}`);
 send('licenseText',{name});
}
function stats(scroll=0){
 const source=active().filter(x=>!nonPublic(x));
 const stages=unique(source.map(x=>x.stage));if(!stages.includes(growthStage))growthStage='';
 const good=source.filter(x=>!growthStage||x.stage===growthStage);
 const honors=good.filter(x=>x.kind==='award');
 const by=(arr,get)=>{const c=new Map();for(let x of arr){const k=get(x)||'未填写';c.set(k,(c.get(k)||0)+1);}return Array.from(c).sort((a,b)=>b[1]-a[1]);};
 const metrics=(arr,get)=>by(arr,get).map(([k,n])=>`<div class="metric"><span>${esc(k)}</span><i><i style="width:${100*n/arr.length}%"></i></i><b>${n}</b></div>`).join('');
 let years=by(good,x=>x.date&&x.date.slice(0,4)).sort((a,b)=>b[0].localeCompare(a[0]));
 years=years.filter(a=>a[0]!=='未填写').concat(years.filter(a=>a[0]==='未填写'));
 next('stats',titlebar('成长记录')+`<section class="home"><div class="banner"><div><div class="kicker">已校对的荣誉与证书</div><div class="stats"><strong>${honors.length}</strong> 张奖状<i class="sep"></i><strong class="mini">${good.length-honors.length}</strong> 份证书</div></div>${medal(true)}</div>
 ${wallButton()}
 ${stages.length?`<nav class="filters stagechips">${[''].concat(stages).map(st=>act('growth',st||'全部阶段','',st,'chip '+(st===growthStage?'active':''))).join('')}</nav>`:''}
 ${good.length?section('档案统计')+'<div class="group metrics">'+metrics(good,kindName)+'</div>':''}
 ${honors.length?section('获奖级别')+'<div class="group metrics">'+metrics(honors,x=>x.level)+'</div>':''}
 ${good.length?section('时间轴'):'<div class="noresult">添加并校对奖状或证书后，这里会显示统计和时间轴。</div>'}
 ${years.map(([y,n])=>`<h3 class="yr">${y==='未填写'?'日期未填':y+' 年'}<small>${n} 份</small></h3><div class="timeline">${good.filter(x=>(x.date&&x.date.slice(0,4)||'未填写')===y).sort((a,b)=>(b.date||'').localeCompare(a.date||'')).map(x=>`<button data-do="detail" data-key="${x.id}"><i></i><span>${esc(x.name)}<small>${esc(list([x.date,x.stage,x.level,x.prize||kindName(x)]))}</small></span>${icon('right',15)}</button>`).join('')}</div>`).join('')}</section>`+nav('stats'),scroll);
}
function showRaw(text,n=-1){
 sheet('识别原文'+(n>=0?' · 第 '+(n+1)+' 页':''),`<p>请和原图核对，可长按选中复制。</p><div class="raw">${esc(text||'暂无识别文字')}</div>${act('dismiss','关闭','','','secondary')}`);
}
function readingSize(scale){
 const root=document.documentElement;
 root.classList.toggle('largeType',scale>=1.25);
 root.classList.toggle('extraType',scale>=1.5);
}
window.receive=function(event,data){
 if(event==='fontScale'){
  if(cancelMask)cancelMask();
  readingSize(data);
  requestAnimationFrame(()=>{
   fit();
   if(packet&&packet.precise&&$('#rendered'))paintPrecision();
  });return;
 }
 if(data&&data.fontScale)readingSize(data.fontScale);
 if(event==='storageProgress'){if(!busy.hidden)wait(data);return;}
 if(event==='licenseText'){
  const box=$('#noticeText');
  if(box&&box.dataset.name===data.name)box.textContent=data.text;
  return;
 }
 if(pdfBrowser.receive(event,data)||pdfPicker.receive(event,data)||albumPicker.receive(event,data))return;
 if(data&&data.preferences){if(typeof data.systemDark==='boolean')nativeDark=data.systemDark;prefs=data.preferences;applyTheme();}
 if(lifeEvent(event,data))return;
 if(data&&data.health)health=data.health;
 if(data&&data.packs)packs=data.packs;
 if(reviewFlow.event(event,data))return;
 if(event==='reviewEvidence'){busy.hidden=true;reviewEvidence(data);return;}
 if(extraEvent(event,data))return;
 if(event==='notices'||event==='lock'){
  if(event==='notices')notifications=data;else lockOn=data;
  if(page==='me')me();return;
 }
 if(event==='reviewed'||event==='scan'||event==='scanError'){
  if(data.items)items=data.items;
  if(data.item&&data.item.id===data.id){
   const i=items.findIndex(x=>x.id===data.id);
   if(i>=0)items[i]=data.item;
  }
  if(page==='detail'&&selected===data.id&&$('#rawSlot'))$('#rawSlot').innerHTML=rawAction(current());
  scanning.delete(data.id);
  if(page==='edit'&&data.id===selected){
   if(event==='scanError')scanStatus('可手填或重试');else suggestResult(data);
  }else refreshScanCard(data.id);
  return;
 }
 busy.hidden=true;
 if(event==='fatal'){next('fatal',`<div class="intro"><h2>档案暂时无法打开</h2><p>${esc(data)}</p>${act('reload','重试','restore')}</div>`);return;}
 if(event==='busy'){wait(data);return;}
 if(event==='error'||event==='done'){toast(data);return;}
 if(event==='cancel')return;
 if(event==='raw'){if(page==='detail'&&selected===data.id&&current()&&!nonPublic(current()))showRaw(data.raw,data.page);return;}
 if(event==='draft'){scanning.add(data.id);edit(data,true);return;}
 items=data.items;
 if('locked'in data)lockOn=data.locked;
 if('notices'in data)notifications=data.notices;
 if(event==='batch'){
  data.ids.forEach(id=>scanning.add(id));if(data.ids.length)group('review');else if(page==='home')home();else library();
 }else if(event==='init'||event==='restored')home();
 else if(event==='star'){
  if(page==='library')refreshStars();else if(page==='detail')detail(selected,true);else if(page==='home')home(window.scrollY);
 }else if(event==='saved'){
  if(isNew)home();else detail(selected);
 }else if(event==='side')detail(selected);
 else returnTo();
 toast(data.message||({trash:'已移入回收站',archive:'已更新归档状态',undo:'已恢复档案'}[event]));
};
function discard(){
 dismiss();
 if(current().review)returnTo();else detail(selected);
}
window.goBack=function(){
 if(!busy.hidden)return true;
 if(exitPrompt)closeExitPrompt();
 else if(viewer)viewer.close();
 else if(!overlay.hidden)requestDismiss();
 else if(pdfBrowser.active())pdfBrowser.back();
 else if(albumPicker.active())albumPicker.back();
 else if(page==='edit'){
  if(isNew||editing.writing||formOriginal!==JSON.stringify(readForm()))leaveEditor();
  else if(draftStarted){clearTimeout(draftTimer);send('abandon',{id:selected,drop:false},'正在退出编辑…');}
  else discard();
 }else if(page==='detail')returnTo();
 else if(page==='wall')leaveWall();
 else if(page==='library'&&choosing){chosen.clear();choosing=false;library(window.scrollY);}
 else if(page==='library'&&['trash','archived'].includes(filter))leaveCollection();
 else if(page==='library'&&(query||filter!=='all'||Object.values(extra).some(Boolean))){reset();library();}
 else if(['stats','library','me'].includes(page))home();
 else return false;
 return true;
};

document.addEventListener('click',e=>{
 if(!busy.hidden)return;
 const b=e.target.closest('[data-do]');
 if(exitPrompt){
  if(e.target===exitPrompt.el||b&&exitPrompt.el.contains(b))closeExitPrompt(!!b&&b.dataset.do==='confirmExit');
  return;
 }
 if(!b){if(e.target===overlay)requestDismiss();return;}
 const a=b.dataset.do,k=b.dataset.key,id=selected;
 if(a.startsWith('shelf')){pdfBrowser.action(a,k);return;}
 switch(a){
 case 'home':home();break;
 case 'library':reset();library();break;
 case 'me':me();break;
 case 'stats':growthStage='';stats();break;
 case 'back':window.goBack();break;
 case 'dismiss':requestDismiss();break;
 case 'reload':case 'lock':case 'notices':send(a);break;
 case 'about':about();break;
 case 'privacyInfo':case 'usageInfo':infoPage(a==='privacyInfo');break;
 case 'licenseMenu':licenseMenu();break;
 case 'noticePage':noticePage(k);break;
 case 'add':add();break;
 case 'addBack':add(true);break;
 case 'pdfPick':case 'privatePdf':case 'backPdf':pdfBrowser.open(a==='privatePdf'?{privateImport:true}:a==='backPdf'?{back:id}:{});break;
 case 'pdfSubmit':case 'pdfMore':case 'pdfAll':case 'pdfZoom':pdfPicker.action(a,k);break;
 case 'gallery':albumPicker.open({});break;
 case 'privateGallery':albumPicker.open({privateImport:true});break;
 case 'backGallery':albumPicker.open({back:id});break;
 case 'galleryPdf':dismiss();albumPicker.switchPdf();break;
 case 'galleryDiscard':case 'galleryFiles':dismiss();albumPicker.exit(a==='galleryFiles');break;
 case 'privateMenu':sheet('收录个人证件',option('privateGallery','image','从相册选择','选择一张正面照片，不参与批量材料导出')+option('privatePhoto','camera','拍摄正面','保存后可继续添加背面')+option('privatePdf','file','选择 PDF','选择一份正面文件，可预览首页')+option('privatePick','folder','系统文件','用系统文件管理器选择正面原件'));break;
 case 'privatePhoto':case 'privatePick':dismiss();send(a==='privatePhoto'?'photo':'pick',{privateImport:true});break;
 case 'pick':case 'photo':case 'backup':case 'restore':dismiss();send(a);break;
 case 'backPick':case 'backPhoto':dismiss();send(a==='backPick'?'pick':'photo',{back:id});break;
 case 'backupMenu':backupMenu();break;
 case 'laterBackup':savePrefs({backupGuideAfter:Date.now()+7*86400000});home(window.scrollY);break;
 case 'detail':detail(k);break;
 case 'star':send('star',{id:k},'正在更新收藏…');break;
 case 'choose':chosen.clear();choosing=!choosing;library(window.scrollY);break;
 case 'toggle':toggleCard(b,k);break;
 case 'moreCards':appendCards();break;
 case 'selectAll':rows().filter(availableInPack).forEach(x=>chosen.add(x.id));showCards();break;
 case 'clearSelectionFilter':filter='all';query='';extra={};stripScroll=0;library();break;
 case 'visibleOnly':{
  const keys=new Set(rows().map(x=>x.id));for(const key of chosen)if(!keys.has(key))chosen.delete(key);
  showCards();break;
 }
 case 'unselect':chosen.clear();showCards();break;
 case 'single':material([id]);break;
 case 'material':material(Array.from(chosen));break;
 case 'saveDoc':saveDoc();break;
 case 'filters':filters();break;
 case 'resetFilters':extra={};dismiss();library();break;
 case 'applyFilters':
  if(fieldValue('q-from')>fieldValue('q-to')&&fieldValue('q-to'))return toast('截止日期不能早于起始日期');
  extra={kind:Object.keys(typeNames).find(t=>typeNames[t]===fieldValue('q-type'))||''};
  for(const name of ['cat','year','level','prize','holder','from','to','stage','schoolYear','gradeYear','term','location'])extra[name]=fieldValue('q-'+name);
  dismiss();library();break;
 case 'filter':stripScroll=$('.filters').scrollLeft;filter=k;library();break;
 case 'clearQ':query=$('#query').value='';b.hidden=true;showCards();break;
 case 'order':sheet('排序方式',[filter==='review'?'校对顺序':'最近添加','签发日期','名称排序','到期时间','获奖级别'].map((s,i)=>act('sort',s,order===i?'check':'',String(i),'option')).join(''));break;
 case 'sort':order=Number(k);dismiss();library();break;
 case 'group':group(k);break;
 case 'archived':case 'trash':openCollection(a);break;
 case 'reveal':zoom();break;
 case 'number':{
   const x=current(),n=$('#serial');n.textContent=n.textContent===x.number?'•••• '+(x.number.length>6?x.number.slice(-4):''):x.number;
   break;
 }
 case 'front':showBack=false;detail(id,true);break;
 case 'backSide':showBack=true;detail(id,true);break;
 case 'edit':edit(current(),false);break;
 case 'rotate':invalidateScan();editing.turn=(editing.turn+1)%4;$('.editpic img').style.transform='rotate('+editing.turn*90+'deg)';fit();offerReviewEvidence();scheduleDraft();break;
 case 'crop':correction();break;
 case 'scan':invalidateScan();scanning.add(id);scanStatus();send('scan',{id,fix:editing.fix||'',turn:editing.turn,page:scanPage()});break;
 case 'suggest':offer();break;
 case 'useFields':useFields();break;
 case 'seeRaw':showRaw(rawText,editing.pages>1?scanPage():-1);break;
 case 'raw':send('raw',{id},'正在读取识别原文…');break;
 case 'reviewEvidence':
  if(canReadEvidence()){
   // Flush before the read sets busy, otherwise a slow response can swallow
   // the debounce timer without sending anything to the native draft store.
   syncDraft(false);
   send('reviewEvidence',{id,page:scanPage(),scanned:current().scanned},'正在读取本页识别结果…');
  }
  break;
 case 'skipReview':reviewFlow.skip();break;
 case 'saveNext':save(true);break;
 case 'save':save();break;
 case 'discard':{
   if(isNew&&editing.fromCamera){leaveEditor();break;}
   clearTimeout(draftTimer);dismiss();
   send('abandon',{id,drop:isNew},'正在清理草稿…');
   break;
 }
 case 'remove':confirmAction('移入回收站？','可在「我的」里恢复，手机中的原文件不受影响。','doTrash','移入');break;
 case 'doTrash':clearTimeout(draftTimer);if(page==='edit')flushDraft();dismiss();send('trash',{id},'正在移入回收站…');break;
 case 'archive':case 'undo':send(a,{id},'正在更新档案…');break;
 case 'detach':confirmAction('永久移除背面？','背面不会进入回收站，正面和档案信息会保留。','doDetach','移除');break;
 case 'doDetach':dismiss();showBack=false;send('detach',{id},'正在移除背面…');break;
 case 'purge':confirmAction('永久删除这份档案？','删除后，原件副本及背面只能通过已有备份找回。','doPurge','永久删除');break;
 case 'doPurge':dismiss();send('purge',{id},'正在删除档案…');break;
 case 'export':confirmAction('导出完整原件？','导出文件不会加密或遮挡姓名和编号，请确认保存位置。','doExport','导出');break;
 case 'doExport':dismiss();send('export',{id,back:showBack});break;
 case 'zoom':zoom();break;
 case 'zoomStep':viewer.step();break;
 case 'closeZoom':viewer.close();break;
 case 'prev':viewer.move(-1);break;
 case 'next':viewer.move(1);break;
 default:extraAction(a,k,id);
 }
});
document.addEventListener('keydown',e=>{if(e.key==='Escape')window.goBack();});
