'use strict';
const albumPicker=(()=>{
 let g=null,seq=0,serial=0;
 const el=id=>document.getElementById(id);
 const label=m=>Math.floor(m/100)+'年'+(m%100)+'月';
 const request=(action,more={})=>direct(action,Object.assign({seq:g.seq,session:g.session,serial:g.serial},more));
 function open(context){
  if(g)return;
  dismiss();
  const root=document.createElement('section');
  root.id='photoPicker';root.setAttribute('role','dialog');root.setAttribute('aria-modal','true');
  const title=context.attach?'选择附件照片':context.back?'选择证件背面':context.privateImport?'选择证件正面':'选择照片';
  root.setAttribute('aria-label',title);
  g={root,context,single:!!(context.back||context.privateImport),selected:new Map(),seq:0,album:'',month:0,
    columns:4,offset:0,blocks:new Map(),pending:new Set(),rows:new Map(),serial:0,scroll:0,session:''};
  root.innerHTML=`<div class="photoTop">
    <button class="iconbtn" data-ga="back" aria-label="返回">${icon('back',22)}</button>
    <h2>${title}</h2><button data-ga="pdf">选 PDF</button><button data-ga="files">系统文件</button>
   </div>
   <div class="photoLimited" id="photoLimited" hidden><span>仅显示已授权的照片</span><button data-ga="ask">更改范围 ${icon('right',14)}</button></div>
   <div id="photoTools" hidden>
    <div class="photoFilters">${filter('photoDir','相册','folder')}${filter('photoMonth','添加月份','date')}${filter('photoCols','每行张数')}</div>
    <div class="photoMeta"><span id="photoCount" role="status"></span><span>长按看大图</span></div>
   </div>
   <div id="photoEmpty" hidden></div>
   <div id="photoList" aria-label="照片列表" hidden><div id="photoCanvas"></div></div>
   <div class="photoFoot" id="photoFoot" hidden>
    <button data-ga="preview" disabled>${icon('eye',20)}预览</button>
    <button data-ga="import" class="primary" disabled>导入照片</button>
   </div>`;
  document.body.appendChild(root);document.body.style.overflow='hidden';
  screenEl.setAttribute('inert','');screenEl.setAttribute('aria-hidden','true');
  root.addEventListener('click',onClick);
  root.addEventListener('change',e=>{
   const t=e.target;
   if(t.id==='photoDir'){g.album=t.value;g.month=0;list();}
   if(t.id==='photoMonth'){g.month=Number(t.value);list();}
   if(t.id==='photoCols'){
    const first=firstVisible();
    g.columns=Number(t.value);request('galleryColumns',{columns:g.columns});columns();resize(first);
   }
  });
  const scroller=el('photoList');
  scroller.onscroll=()=>{stopHold();queueDraw();};
  scroller.addEventListener('pointerdown',hold);
  scroller.addEventListener('pointermove',e=>{if(g&&g.hold&&Math.hypot(e.clientX-g.hold.x,e.clientY-g.hold.y)>8)stopHold();});
  ['pointerup','pointercancel','pointerleave'].forEach(k=>scroller.addEventListener(k,stopHold));
  scroller.oncontextmenu=e=>{e.preventDefault();};
  scroller.addEventListener('error',e=>{
   if(e.target.tagName!=='IMG')return;
   const tile=e.target.closest('.photoCell');
   if(tile){tile.classList.add('failed');e.target.hidden=true;}
  },true);
  root.querySelector('[data-ga=back]').focus();
  refresh();
 }
 function filter(id,name,ico){
  return `<label>${ico?icon(ico,16):''}<span></span>${icon('down',14)}<select id="${id}" aria-label="${name}"></select></label>`;
 }
 function choices(id,items,selected){
  const s=el(id);s.innerHTML='';
  for(const [value,name,short] of items){
   const o=document.createElement('option');o.value=value;o.textContent=name;o.dataset.short=short||name;s.appendChild(o);
  }
  s.value=String(selected);if(s.selectedIndex<0)s.selectedIndex=0;
  s.parentNode.querySelector('span').textContent=s.options[s.selectedIndex].dataset.short;
 }
 function columns(){
  choices('photoCols',[3,4,5,6].map(n=>[n,'每行 '+n+' 张',n+' 列']),g.columns);
 }
 function switchPdf(){
  if(!g)return;
  const context=g.context;
  exit();pdfBrowser.open(context);
 }
 function back(files=false){
  if(!g)return;
  if(!g.selected.size)return exit(files);
  confirmAction(files?'改用文件管理器？':'退出选图？','已选的 '+g.selected.size+' 张照片尚未导入，退出后会取消勾选。',files?'galleryFiles':'galleryDiscard',files?'切换':'退出');
 }
 function exit(files=false,submit=false){
  if(!g)return;
  const {context,root}=g;
  if(submit)send('galleryImport',Object.assign({},context,{session:g.session,ids:Array.from(g.selected.keys())}),'正在读取照片…');
  else request('galleryClose');
  stopHold();if(g.frame)cancelAnimationFrame(g.frame);
  root.remove();g=null;document.body.style.overflow='';
  screenEl.removeAttribute('inert');screenEl.removeAttribute('aria-hidden');
  if(files)send('pick',context);
  else if(!submit&&context.attach){
   newFile();el('fileLabel').value=context.attach;el('fileRole').value=context.revision?'revision':'';
  }
 }
 function callout(title,body,buttons='',ic='image'){
  const box=el('photoEmpty');
  box.innerHTML=`<div><div class="photoEmblem">${icon(ic,31)}</div><h2>${title}</h2><p>${body}</p>${buttons}</div>`;
  box.hidden=false;el('photoList').hidden=true;
 }
 function access(state,partialSupported){
  el('photoTools').hidden=el('photoFoot').hidden=el('photoLimited').hidden=true;
  const file='<button class="secondary" data-ga="files">改用系统文件管理器</button>';
  if(state==='error')return callout('暂时无法读取相册','可以重新加载，或从系统文件管理器导入照片。','<button class="primary" data-ga="reload">重新加载</button>'+file);
  const denied=state==='denied';
  callout(denied?'未获得照片访问权限':'在相册中快速找照片',
    (denied?'可在系统设置中允许访问照片，也可以直接用文件管理器。':'每行可显示 3–6 张，按相册和添加月份筛选。'+(partialSupported?'你可以只授权部分照片。':'需要允许读取手机里的照片。'))+
    '<br>照片在本机浏览，只收录你确认导入的原件。',
    (denied?'<button class="primary" data-ga="settings">前往应用设置</button>':'<button class="primary" data-ga="ask">选择照片访问范围</button>')+
    file+(denied?'<button class="photoText" data-ga="ask">重新请求权限</button>':''), 'image');
  if(!partialSupported&&!denied)el('photoEmpty').querySelector('[data-ga=ask]').textContent='允许访问照片';
 }
 function refresh(){
  if(!g)return;
  if(viewer)viewer.close();
  stopHold();
  if(g.session&&!el('photoList').hidden)g.offset=firstVisible();
  g.seq=++seq;g.session='';g.ready=false;g.asleep=false;g.asking=false;
  g.rows.clear();g.blocks.clear();g.pending.clear();
  el('photoCanvas').innerHTML='';
  el('photoTools').hidden=el('photoFoot').hidden=el('photoLimited').hidden=true;
  callout('正在读取相册…','照片按添加时间从新到旧排列。');
  request('galleryOpen',{keep:Array.from(g.selected.keys())});
 }
 function index(d){
  g.asking=false;
  if(d.state!=='ready'){
   if(d.state!=='error')g.selected.clear();
   return access(d.state==='need'&&g.denied?'denied':d.state,d.partialSupported);
  }
  g.denied=false;g.session=d.session;g.columns=d.columns;g.block=d.block;
  const lost=g.selected.size-d.kept.length;
  g.selected=new Map(d.kept.map((id,i)=>[id,i+1]));
  if(lost>0)toast(lost+' 张已选照片不再可用');
  el('photoLimited').hidden=!d.limited;
  if(!d.size)return callout(d.limited?'还没有可见的照片':'相册中没有照片',
   d.limited?'点「更改范围」选择更多照片，或用文件管理器导入。':'可以改用文件管理器查找原件或 PDF。',
   '<button class="secondary" data-ga="files">系统选文件</button>');
  g.dirs=[['','全部相册（'+d.size+'）','全部相册'],...d.albums.map(a=>[a.key,a.name+'（'+a.count+'）',a.name])];
  if(!d.albums.some(a=>a.key===g.album)){g.album='';}
  el('photoTools').hidden=el('photoFoot').hidden=false;
  columns();footer();list(g.offset);
 }
 function list(first=0){
  stopHold();g.serial=++serial;g.offset=first;g.total=0;g.ready=false;
  g.blocks.clear();g.rows.clear();g.pending.clear();
  el('photoCanvas').innerHTML='';el('photoCount').textContent='正在加载…';
  choices('photoDir',g.dirs,g.album);
  el('photoMonth').disabled=true;
  el('photoEmpty').hidden=true;el('photoList').hidden=false;
  request('galleryList',{album:g.album,month:g.month});
 }
 function data(d){
  if(d.session!==g.session||d.serial!==g.serial)return;
  g.pending.delete(d.offset);g.blocks.set(d.offset,d.ids);
  if(viewer&&g.previewOffset===d.offset){g.previewOffset=-1;viewer.reload();}
 // Block zero also carries month metadata when it is loaded again after
 // eviction. Only the first response to a new list should restore position.
 if(!g.ready&&d.months){
   if(g.month&&!d.months.includes(g.month)){g.month=0;return list();}
   choices('photoMonth',[[0,'全部月份'],...d.months.map(m=>[m,label(m)])],g.month);
   el('photoMonth').disabled=false;
   g.total=d.total;g.ready=true;
   el('photoCount').textContent='最近添加 · '+d.total+' 张';
   if(!d.total)return callout('没有符合条件的照片','换个相册或月份试试。');
   resize(g.offset);
  }else queueDraw();
 }
 function firstVisible(){
  const area=el('photoList');
  if(area.scrollTop>1&&area.scrollHeight-area.clientHeight-area.scrollTop<2)return g.total-1;
  return g.pitch?Math.max(0,Math.floor(area.scrollTop/g.pitch)*g.layoutCols):0;
 }
 function resize(first){
  if(!g||!g.ready||!g.total||el('photoList').hidden)return;
  const list=el('photoList'),canvas=el('photoCanvas');
  if(!list.clientWidth)return;
  g.layoutCols=g.columns;g.pitch=list.clientWidth/g.columns;
  canvas.style.height=Math.ceil(g.total/g.columns)*g.pitch+'px';
  canvas.innerHTML='';g.rows.clear();
  list.scrollTop=Math.floor(Math.min(first,g.total-1)/g.columns)*g.pitch;
  draw();
 }
 window.addEventListener('resize',()=>{if(g&&g.ready)resize(firstVisible());});
 function queueDraw(){
  if(!g||!g.ready||g.frame)return;
  const state=g;
  g.frame=requestAnimationFrame(()=>{if(g===state){g.frame=0;draw();}});
 }
 function url(id,big=false){return 'pict/'+g.session+'/'+id+(big?'/large':'/small');}
 function tile(id,i){
  const n=g.selected.get(id);
  return `<button class="photoCell" data-index="${i}" data-id="${id}" aria-label="照片 ${i+1}" aria-pressed="${!!n}"><img src="${url(id)}" alt="" draggable="false"><span>${n||''}</span></button>`;
 }
 function draw(){
  if(!g.ready||!g.total||!g.pitch)return;
  const list=el('photoList'),canvas=el('photoCanvas'),n=g.columns;
  const start=Math.max(0,Math.floor(list.scrollTop/g.pitch)-2);
  const end=Math.min(Math.ceil(g.total/n),Math.ceil((list.scrollTop+list.clientHeight)/g.pitch)+2);
  for(const [i,row] of g.rows)if(i<start||i>=end){row.remove();g.rows.delete(i);}
  for(const k of g.blocks.keys())if(k!==g.largeBlock&&(k+2*g.block<start*n||k>end*n+g.block))g.blocks.delete(k);
  for(let row=start;row<end;row++){
   if(g.rows.has(row))continue;
   const from=row*n,off=Math.floor(from/g.block)*g.block,ids=g.blocks.get(off);
   if(!ids){
    if(!g.pending.has(off)){g.pending.add(off);request('galleryRows',{offset:off});}
    continue;
   }
   let html='';
   for(let i=from;i<Math.min(from+n,g.total);i++)html+=tile(ids[i-off],i);
   const div=document.createElement('div');div.className='photoRow';
   div.style.cssText='top:'+(row*g.pitch)+'px;height:'+g.pitch+'px;grid-template-columns:repeat('+n+',minmax(0,1fr))';
   div.innerHTML=html;canvas.appendChild(div);g.rows.set(row,div);
  }
 }
 function footer(){
  const n=g.selected.size,foot=el('photoFoot');
  const button=foot.querySelector('[data-ga=import]');
  button.disabled=foot.querySelector('[data-ga=preview]').disabled=!n;
  button.textContent=n?(g.single?'导入这张照片':'导入 '+n+' 张照片'):(g.single?'请选择一张照片':'导入照片');
 }
 function select(id){
  if(g.selected.has(id)){
   g.selected.delete(id);let i=0;for(const k of g.selected.keys())g.selected.set(k,++i);
  }else{
   if(g.single)g.selected.clear();
   g.selected.set(id,g.selected.size+1);
  }
  g.root.querySelectorAll('.photoCell').forEach(t=>{
   const n=g.selected.get(t.dataset.id);
   t.setAttribute('aria-pressed',String(!!n));t.querySelector('span').textContent=n||'';
  });
  footer();
 }
 function preview(ids,start=0){
  const pages=ids?ids.length:g.total;
  if(!pages||viewer||!Number.isInteger(start)||start<0||start>=pages)return;
  const state=g;
  function getId(i){
   if(ids)return ids[i];
   const offset=Math.floor(i/g.block)*g.block;
   const block=g.blocks.get(offset);
   return block&&block[i-offset];
  }
  zoom({name:ids?'已选照片':'浏览照片',pages},{
   start,
   url:i=>{
    const id=getId(i);
    if(id)return url(id,true);
    const off=state.largeBlock;
    state.previewOffset=off;
    if(!state.pending.has(off)){state.pending.add(off);request('galleryRows',{offset:off});}
    return '';
   },
   change(i,wrap){
    const foot=wrap.querySelector('.foot');
    foot.classList.add('photoZoom');
    if(pages===1)foot.innerHTML='';
    if(!ids)state.largeBlock=Math.floor(i/state.block)*state.block;
    state.previewOffset=-1;
    let button=foot.querySelector('.photoChoose');
    if(!button){
     button=document.createElement('button');button.className='photoChoose';foot.appendChild(button);
    }
    const id=getId(i);
    button.disabled=!id;
    const update=()=>{const n=g.selected.get(id);button.textContent=!id?'正在载入':n?'已选 '+n:'选中照片';button.setAttribute('aria-pressed',String(!!n));};
    button.onclick=()=>{if(id&&g===state){select(id);update();}};update();
   },
   close(i){
    state.previewOffset=state.largeBlock=-1;state.skip=null;
    if(g!==state||ids||i===start||!g.pitch)return;
    const panel=el('photoList'),top=Math.floor(i/g.columns)*g.pitch;
    if(top<panel.scrollTop||top+g.pitch>panel.scrollTop+panel.clientHeight)panel.scrollTop=Math.max(0,top-(panel.clientHeight-g.pitch)/2);
    queueDraw();
   }
  });
 }
 function stopHold(){if(g&&g.hold){clearTimeout(g.hold.timer);g.hold=null;}}
 function hold(e){
  stopHold();
  const tile=e.target.closest('.photoCell');if(!tile||!e.isPrimary)return;
  g.skip=null;
  g.hold={x:e.clientX,y:e.clientY,timer:setTimeout(()=>{
   if(!g||!tile.isConnected)return;
   g.skip=tile;preview(null,Number(tile.dataset.index));stopHold();
  },430)};
 }
 function onClick(e){
  e.stopPropagation();
  if(!g||!busy.hidden)return;
  const b=e.target.closest('button');
  if(!b||b.disabled)return;
  if(b.dataset.id){
   if(g.skip===b){g.skip=null;return;}
   select(b.dataset.id);return;
  }
  switch(b.dataset.ga){
   case 'back':back();break;
   case 'files':back(true);break;
   case 'pdf':
    if(g.selected.size)confirmAction('切换到 PDF？','本次已选的照片会取消勾选。','galleryPdf','切换');
    else switchPdf();
    break;
   case 'preview':preview([...g.selected.keys()]);break;
   case 'import':if(g.selected.size)exit(false,true);break;
   case 'reload':refresh();break;
   case 'ask':if(!g.asking){g.asking=true;request('galleryAsk');}break;
   case 'settings':request('gallerySettings');break;
  }
 }
 function receive(event,d){
  if(event==='pauseDraft'&&g)g.asleep=true;
  if(event==='resumeDraft'&&g&&g.asleep&&!g.asking)refresh();
  if(!event.startsWith('gallery'))return false;
  if(!g)return true;
  if(event==='galleryRows'){data(d);return true;}
  if(d.seq!==g.seq)return true;
  if(event==='galleryIndex')index(d);
  if(event==='galleryPermission'){
   g.asking=false;g.asleep=false;g.denied=d.state==='denied';
   refresh();
  }
  return true;
 }
 return {open,receive,back,exit,switchPdf,active:()=>!!g};
})();
