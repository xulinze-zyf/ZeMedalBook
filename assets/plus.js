'use strict';
let packs=[],health={},growthStage='',draftTimer,checking=false,packEdit=null,packet=null;
let drawing=false,pageReady=false,opening=false,cancelMask=null;
window.addEventListener('blur',()=>{if(cancelMask)cancelMask();});
// The native bridge supplies a new array for catalog changes, and may replace
// one row after OCR. Index positions so lookups see the newest version of a row.
let indexedRows=null,itemPositions=new Map();
function byId(id){
 if(indexedRows!==items||itemPositions.size!==items.length){
  indexedRows=items;itemPositions=new Map(items.map((x,i)=>[x.id,i]));
 }
 const i=itemPositions.get(id);
 return i===undefined?undefined:items[i];
}
const direct=(a,data={})=>window.MedalBook&&window.MedalBook.post(a,JSON.stringify(data));
let draftStarted=false,lastDraft='',draftSeq=0,waitingDraft=0,saveInFlight=false;
function draftHint(text){
 const el=$('#draftState');if(el)el.textContent=text;
}
function flushDraft(){
 if(page!=='edit'||!editing||!busy.hidden)return;
 const form=readForm(),state=JSON.stringify(form);
 if(state===lastDraft||(!draftStarted&&state===formOriginal))return;
 draftStarted=true;lastDraft=state;waitingDraft=++draftSeq;
 draftHint('正在保存草稿…');
 direct('typing',Object.assign({},form,{seq:waitingDraft}));
}
function scheduleDraft(){
 clearTimeout(draftTimer);
 if(page!=='edit'||!editing)return;
 const state=JSON.stringify(readForm());
 if(!draftStarted&&state===formOriginal)draftHint(editing.writing?'已找回上次编辑的内容':'编辑时自动保存到本机');
 else if(!waitingDraft&&state===lastDraft)draftHint('草稿已保存到本机');
 else draftHint('正在保存草稿…');
 draftTimer=setTimeout(flushDraft,360);
}
function syncDraft(resuming){
 if(page!=='edit'||!editing||!busy.hidden)return;
 clearTimeout(draftTimer);
 // A locked bridge may have dropped the previous request. Retry only if unconfirmed.
 if(resuming&&waitingDraft)lastDraft='';
 flushDraft();
}
document.addEventListener('visibilitychange',()=>syncDraft(!document.hidden));
function leaveEditor(){
 if(isNew&&editing.fromCamera){
  sheet('保留这张照片？',`<p>系统相册可能没有这张照片。保留草稿后可在「待校对」继续填写。移入回收站后可从「我的」恢复，回收站内容不参与备份。</p>
  ${act('keep','保留草稿','save','','primary')}<div class="actions">${act('dismiss','继续填写')}${act('doTrash','移入回收站','trash')}</div>`);
  return;
 }
 sheet('稍后继续填写？',`<p>${isNew||editing.review?'保留后，可以在「待校对」继续填写。':'草稿可在档案详情中继续编辑。正式保存前，原档案保持不变。'}</p>
 ${act('keep','保留草稿','save','','primary')}<div class="actions">${act('dismiss','继续填写')}${act('discard',isNew?'放弃本次导入':'放弃本次修改')}</div>`);
}
function healthText(){
 let h=health;
 return list([h.time?'上次 '+new Date(h.time).toLocaleDateString('zh-CN'):'本机尚未备份',h.dirty?h.dirty+' 份待备份':'',h.removed?h.removed+' 份已移出':'',h.packages?'材料包有更新':'',h.options?'偏好有更新':'']);
}
function backupMenu(){
 const count=items.filter(x=>!x.trashed).length;
 sheet('备份与恢复',`<div class="healthbox">${icon('archive',23)}<span>${esc(healthText())}<small>本版写入后回读校验，仍请保留旧备份</small></span></div>
 ${count?option('backup','save','导出加密备份','共 '+count+' 份，含草稿、正反面、附件、材料包和个人偏好') : ''}
 ${option('restore','restore','校验或恢复备份','先查看差异，支持 HBK 和旧版奖状册 ZIP')}
 <label class="field">有变化时提醒备份<select id="interval">${[0,7,30,90].map(n=>`<option value="${n}" ${n===(health.interval||0)?'selected':''}>${n?'每 '+n+' 天提醒':'不提醒'}</option>`).join('')}</select></label>
 <div class="hint">${icon('lock',15)}换机前，请另存 HBK 到其他设备并单独保管密码。点「校验或恢复备份」选「只校验」。确认新机可用后再清理旧机。恢复外观、学期和常用水印需另勾选。回收站不参与备份，旧版 ZIP 没有加密。</div>`);
 $('#interval').onchange=e=>{let days=Number(e.target.value);dismiss();send('backupInterval',{days},'更新提醒…');};
}
// Keep the original sheet mounted, including scroll, unsaved inputs and pending image handlers.
let exitPrompt=null;
function askExit(title,description,finish,label='放弃并退出'){
 if(exitPrompt)return;
 const el=document.createElement('div');
 el.id='exitPrompt';
 el.innerHTML=`<section role="alertdialog" aria-modal="true" aria-labelledby="exitTitle" aria-describedby="exitInfo">
 <h2 id="exitTitle">${esc(title)}</h2><p id="exitInfo">${esc(description)}</p>
 <div class="actions">${act('stayHere','继续编辑','','','primary')}${act('confirmExit',label,'','','secondary')}</div></section>`;
 exitPrompt={el,finish,focus:document.activeElement};
 document.body.appendChild(el);
 const stay=el.querySelector('[data-do=stayHere]'),leave=el.querySelector('[data-do=confirmExit]');
 el.onkeydown=e=>{
  if(e.key==='Tab'){e.preventDefault();(document.activeElement===stay?leave:stay).focus();}
 };
 stay.focus();
 for(const area of [screenEl,overlay]){area.setAttribute('aria-hidden','true');area.setAttribute('inert','');}
}
function closeExitPrompt(confirmed=false){
 if(!exitPrompt)return;
 const {el,finish,focus}=exitPrompt;
 exitPrompt=null;el.remove();
  overlay.removeAttribute('aria-hidden');overlay.removeAttribute('inert');
  if(overlay.hidden&&!albumPicker.active()&&!pdfBrowser.active()){screenEl.removeAttribute('aria-hidden');screenEl.removeAttribute('inert');}
 if(confirmed)finish();
 else if(focus&&focus.isConnected)focus.focus({preventScroll:true});
}
function packChanged(){
 return packEdit&&(packEdit.name!==packEdit.initialName||packEdit.ids.join()!==packEdit.initialOrder);
}
function proofChanged(){
 return packet&&(drawing||packet.precise||Object.values(packet.marks).some(m=>m.length)||packet.recheck.size||
   packet.seen&&packet.seen.size>1);
}
function finishExport(){
 const draft=packChanged()?packEdit:null;
 dismiss();
 if(draft){packEdit=draft;editBundle();}
}
function requestDismiss(){
 if(packet){
  const progress=proofChanged();
  if(cancelMask)cancelMask();
  if(progress||packet.ids.join()!==packet.initialOrder){
   const message=progress?'本次预览进度和遮挡不会保留，原件不会改变。':'临时调整的导出顺序不会保留。';
   askExit('退出这次导出？',message+(packChanged()?'退出后将返回材料包编辑。':''),finishExport);
  }else finishExport();
 }else if(packEdit&&!$('#packName')){
  // Back/cancel from a save or delete confirmation returns to the editor.
  editBundle();
 }else if(packChanged()){
  askExit('放弃材料包的更改？','名称、选择和排序中未保存的更改将丢失。原档案不会改变。',dismiss);
 }else dismiss();
}
function closeExtra(){
 posterJpg='';packEdit=null;
 if(checking){checking=false;direct('cancelRestore');}
 if(packet){requestId++;packet=null;opening=false;pageReady=false;drawing=false;cancelMask=null;direct('releaseProof');}
}
function filesBlock(x){
 const more=x.extras||[],canRenew=!nonPublic(x);
 const title=canRenew||more.some(f=>f.revision)?'附件与版本':'附件';
 const hint=canRenew?'可附上证明、获奖通知或续证版本。附件单独保存，不参与材料包导出。':'可添加普通附件，附件与证件正反面分开保存。';
 const button=(a,label,ic,key)=>act(a,label,ic,key,'fileact');
 return versionPanel(x)+`<div class="subhead"><h2>${title}${more.length?' · '+more.length:''}</h2>${act('moreFile','添加','add')}</div>`+
 (more.length?`<div class="group files">${more.map(f=>`<div><button data-do="openFile" data-key="${f.id}">${icon(f.revision?'time':'file',20)}<span>${esc(f.label)}<small>${f.revision?'版本记录':'附件'} · ${esc(f.ext.toUpperCase())} · ${new Date(f.created).toLocaleDateString('zh-CN')}</small></span></button>${button('fileMenu','管理','',f.id)}</div>`).join('')}</div>`:`<p class="tip">${hint}</p>`);
}
function newFile(){
 const canRenew=!nonPublic(current());
 sheet('添加关联文件',`<label class="field">文件用途<select id="fileRole"><option value="">附件</option>${canRenew?'<option value="revision">续证或历史版本</option>':''}</select></label>
 <label class="field">文件名称<input id="fileLabel" maxlength="60" placeholder="${canRenew?'如 获奖通知、2028 年续证':'如 补充说明'}"></label>
 <p class="tip">${canRenew?'添加后可在「当前版本」选择续证文件，核对日期与编号。初始原件会保留。':'个人证件支持普通附件。附件与证件正反面分开保存。'}</p>
 <div class="start">${act('attachGallery','从相册选择','image','','primary')}<div class="startMore pdfSources">${act('attachPhoto','拍照','camera','','secondary')}${act('attachPdf','选 PDF','file','','secondary')}${act('attachPick','系统文件','','','secondary')}</div></div>`);
}
function availableInPack(x){return !!x&&!x.archived&&!nonPublic(x);}
function packCount(p){
 const n=p.ids.filter(id=>availableInPack(byId(id))).length;
 return n===p.ids.length?n+' 份档案':n+' 份可用，共 '+p.ids.length+' 份';
}
function packMenu(){
 sheet('我的材料包',`<p>把常用的奖状、学历和资格证书组成一组。导出时可以重新排序和遮挡信息。</p>
 ${packs.length?packs.map(p=>`<button class="option" data-do="openPack" data-key="${p.id}"><span class="square">${icon('folder')}</span><span class="sub"><b>${esc(p.name)}</b><small>${packCount(p)}</small></span>${icon('right',17)}</button>`).join(''):'<div class="emptybag">'+icon('folder',32)+'<b>准备第一份材料包</b><small>例如毕业求职、升学申请或个人荣誉集</small></div>'}
 <div class="spaced">${act('newPack','新建材料包','add','','primary')}</div>`);
}
function bundleEditor(p,ids){
 packEdit={query:'',kind:'',offset:0,panel:0,line:0,unavailable:0,id:p?p.id:'',name:p?p.name:'',ids:ids?ids.slice():p?p.ids.slice():[]};
 editBundle();
 packEdit.initialName=packEdit.name;
 packEdit.initialOrder=p?packEdit.ids.join():'';
}
function editBundle(){
 let p=packEdit;
 const usable=ordered(items.filter(availableInPack)),valid=new Set(usable.map(x=>x.id));
 p.unavailable+=p.ids.filter(id=>!valid.has(id)).length;
 const notFound=p.unavailable;
 p.ids=p.ids.filter(id=>valid.has(id));
 sheet(p.id?'编辑材料包':'新建材料包',`<label class="field">名称<input id="packName" maxlength="40" value="${esc(p.name)}" placeholder="如 毕业求职材料"></label>
 ${notFound?`<div class="warning">有 ${notFound} 份档案暂不可用，导出时会跳过。保存前可确认是否移除这些关联。</div>`:''}
  <div class="subhead"><h2 id="packTotal" aria-live="polite">已选 ${p.ids.length} 份</h2><small>按此顺序导出</small></div>
  <div class="lineup" aria-label="已选档案"></div>
  <div class="subhead"><h2>可添加的档案</h2><small id="packFound" role="status"></small></div>
  <div class="packSearch"><div class="search">${icon('search',18)}<input id="packQuery" type="search" maxlength="100" placeholder="名称、单位、标签或年份" aria-label="搜索可添加档案" value="${esc(p.query)}"></div>
  <select id="packKind" aria-label="筛选档案类型"><option value="">全部类型</option>${Object.keys(typeNames).filter(k=>k!=='id').map(k=>'<option value="'+k+'">'+typeNames[k]+'</option>').join('')}</select></div>
  <div class="available" aria-label="可添加档案"></div>
  <div class="actions packFoot">${act('packSave','保存组合','check','','secondary')}${act('packUse','导出材料','save','','primary')}</div>
  ${p.id?act('packDelete','删除这个组合','','','remove'):''}`);
  $('#packName').oninput=e=>p.name=e.target.value;
  $('#packKind').value=p.kind;
  const search=()=>{p.query=$('#packQuery').value;p.kind=$('#packKind').value;p.offset=p.limit=0;packChoices();};
  $('#packKind').onchange=$('#packQuery').oninput=search;
  p.usable=usable;
  packSelection();packChoices();
  $('.sheet').scrollTop=p.panel;
  $('.available').onscroll=e=>{
   const pane=e.target;p.offset=pane.scrollTop;
   if(pane.scrollTop+pane.clientHeight>=pane.scrollHeight-190)morePackChoices();
  };
  $('.lineup').onscroll=e=>p.line=e.target.scrollTop;
  $('.sheet').onscroll=e=>p.panel=e.target.scrollTop;
}
function packChoices(){
 const p=packEdit,seen=new Set(p.ids),needle=p.query.trim().toLowerCase(),listEl=$('.available');
 p.possible=p.usable.filter(x=>!seen.has(x.id)&&(!p.kind||p.kind===x.kind)&&
  (!needle||[x.name,x.issuer,x.category,x.title,x.project,x.date,x.level,x.prize,x.schoolYear,x.subtype].join(' ').toLowerCase().includes(needle)));
 p.matches=p.possible.length;
 $('#packFound').textContent=p.matches+' 份';
 listEl.innerHTML=p.matches?'':'<small>'+(needle||p.kind?'没有匹配项，换个关键词或类型':'暂无其他已校对的奖状和证书')+'</small>';
 const size=Math.max(120,p.limit||0);p.limit=0;
 morePackChoices(size);listEl.scrollTop=p.offset;
}
function morePackChoices(size=120){
 const p=packEdit,pane=$('.available');
 if(!pane||!p||!p.possible||p.limit>=p.possible.length)return;
 const more=pane.querySelector('[data-do=packMore]'),focus=more&&document.activeElement===more;
 const add=p.possible.slice(p.limit,p.limit+size);
 if(more)more.remove();
 p.limit+=add.length;
 const index=pane.childElementCount;
 pane.insertAdjacentHTML('beforeend',add.map(x=>`<button type="button" class="choice" data-do="packAdd" data-key="${esc(x.id)}">${icon('add',19)}<span>${esc(x.name)}<small>${esc(list([kindName(x),x.date,x.issuer]))}</small></span></button>`).join('')+
  (p.limit<p.possible.length?act('packMore','显示更多档案','down','','link'):''));
 if(focus)returnFocus(pane.children[index]);
}
function packSelection(){
 const p=packEdit;
 $('#packTotal').textContent='已选 '+p.ids.length+' 份';
 $('.lineup').innerHTML=orderList(p.ids,true)||'<small>从下方选择档案</small>';
 $('.lineup').scrollTop=p.line;
}
function changePackChoice(adding,key){
 const p=packEdit,pane=$('.available'),line=$('.lineup'),outer=$('.sheet');
 if(!p||!pane||!line)return;
 p.offset=pane.scrollTop;p.panel=outer.scrollTop;p.line=line.scrollTop;
 const focus=document.activeElement,keys=Array.from(pane.querySelectorAll('.choice')),index=keys.indexOf(focus);
 if(adding){
  if(!availableInPack(byId(key))||p.ids.includes(key))return;
  p.ids.push(key);
 }else{
  if(!Number.isInteger(Number(key))||!p.ids[Number(key)])return;
  p.ids.splice(Number(key),1);
 }
 packSelection();
 if(adding){
  const added=keys.find(el=>el.dataset.key===key);
  if(added){added.remove();p.matches--;}
  if(!added||!p.matches)packChoices();
  else{
   $('#packFound').textContent=p.matches+' 份';
   if(pane.scrollHeight-pane.clientHeight-p.offset<190)morePackChoices();
  }
  line.scrollTop=line.scrollHeight;
 }else packChoices();
 pane.scrollTop=p.offset;outer.scrollTop=p.panel;
 const buttons=adding?pane.querySelectorAll('.choice'):line.querySelectorAll('[data-do=packRemove]');
 const next=buttons[Math.min(adding?index:Number(key),buttons.length-1)];
 if(index>=0||!adding&&focus&&focus.dataset.do==='packRemove'){
  (next||$('#packKind')).focus({preventScroll:true});
 }
}
function orderList(ids,remove){
 return ids.map((id,j)=>`<div class="orderrow"><i>${j+1}</i><span>${esc(byId(id).name)}</span>
 <button data-do="moveUp" data-key="${j}" ${j===0?'disabled':''} aria-label="上移">${icon('down',17)}</button>
 <button data-do="moveDown" data-key="${j}" ${j===ids.length-1?'disabled':''} aria-label="下移">${icon('down',17)}</button>
 ${remove?`<button data-do="packRemove" data-key="${j}" aria-label="从组合移除">${icon('close',17)}</button>`:''}</div>`).join('');
}
// A directory mask belongs to a specific layout, unlike a body's stable file + page key.
// Include the starting page, as moving a long document can change other page numbers.
const tocSize=16; // Packet.withIndex and Media.contents
function syncDirectory(p){
 const rows=new Map(items.map(x=>[x.id,x]));
 const layout=[];
 let first=Math.ceil(p.ids.length/tocSize)+1,changed=false;
 for(let i=0;i<p.ids.length;i+=tocSize){
  const key='toc-'+layout.length;
  const lines=p.ids.slice(i,i+tocSize).map(id=>{
   const row=rows.get(id),entry=[id,row.name,first];
   first+=row.pages||1;
   return entry;
  });
  const signature=JSON.stringify(lines);
  if(p.directory&&p.directory[layout.length]!==signature){
   changed=true;
   if(p.marks[key]&&p.marks[key].length)p.recheck.add(key);
   delete p.marks[key];
   if(p.seen)p.seen.delete(key);
  }
  layout.push(signature);
 }
 p.directory=layout;
 return changed;
}
function directoryNotice(p){
 const notice=$('#directoryNotice');
 if(!notice)return;
 const pages=Array.from(p.recheck,key=>Number(key.slice(4))+1).sort((a,b)=>a-b);
 notice.hidden=!pages.length||$('#mode').value!=='pdf'||!$('#addIndex').checked;
 notice.textContent=notice.hidden?'':'目录第 '+pages.join('、')+' 页有变化，旧遮挡已清除。请在预览中重新框选并核对。';
}
function reorder(index,offset){
 let target=index+offset,ids=packet?packet.ids:packEdit.ids;
 if(target<0||target>=ids.length)return;
 [ids[index],ids[target]]=[ids[target],ids[index]];
 if(packet){
  if(packet.directory)syncDirectory(packet);
  $('.lineup').innerHTML=orderList(ids,false);
  directoryNotice(packet);
  return;
 }
  packEdit.line=$('.lineup').scrollTop;packSelection();
  const row=$('.lineup').children[target];
  if(row){
   const nav=row.querySelector('[data-do='+(offset>0?'moveDown':'moveUp')+']');
   (nav.disabled?row.querySelector('button:not(:disabled)'):nav).focus({preventScroll:true});
   row.scrollIntoView({block:'nearest'});
  }
}
function material(ids,privateCopy=false){
 if(!ids.length)return toast('请先勾选奖状或证书');
 if(!privateCopy&&ids.some(k=>!byId(k)||nonPublic(byId(k))))return toast('请只选择已校对的奖状或证书');
 packet={ids:ids.slice(),initialOrder:ids.join(),privateCopy,back:privateCopy&&showBack,marks:{},recheck:new Set(),mode:privateCopy?'pdf':'table',watermark:prefs.watermark||'',limit:0};
 exportSetup();
}
function exportSetup(){
 const p=packet;
 const personal=p.privateCopy;
 const opt=(key,text)=>`<option value="${key}" ${p.mode===key?'selected':''}>${text}</option>`;
 sheet(personal?'制作证件副本':'整理与导出',`
 ${personal?`<p>仅处理当前${p.back?'背面':'正面'}。可加水印、遮挡信息后导出图片版 PDF。</p>`:
 `<div class="subhead"><h2>已选 ${p.ids.length} 份</h2>${packChanged()?act('returnPack','返回编辑组合','folder'):p.ids.every(id=>availableInPack(byId(id)))?act('saveCombination','另存为材料包','folder'):'<small>取消归档后可加入材料包</small>'}</div><div class="lineup">${orderList(p.ids,false)}</div>`}
 <div id="directoryNotice" class="warning" role="status" hidden></div>
 ${personal?'':preflight(p.ids)}
 <label class="field" ${personal?'hidden':''}>文件格式<select id="mode">
 ${opt('table','Word · 汇总表')+opt('xlsx','Excel · 证书台账')+opt('proof','Word · 逐份证明材料')+opt('text','Word · 简历文字')+opt('pdf','PDF · 合并全部页面')+opt('zip','ZIP · 按档案分组的 JPG 图片')}</select></label>
 <div id="opt">
 <label class="check"><input id="includeHolder" type="checkbox" ${p.holder?'checked':''}>包含持有人姓名</label>
 <label class="check"><input id="includeNumber" type="checkbox" ${p.number?'checked':''}>包含编号</label>
 <label class="check" id="placeBox" hidden><input type="checkbox" id="includePlace" ${p.location?'checked':''}>包含纸质原件位置</label>
 <label class="check" id="includeImageBox" hidden><input id="includeImage" type="checkbox" ${p.image?'checked':''}>附上图片（PDF 取首页）</label></div>
 <label class="check" id="indexBox" hidden><input type="checkbox" id="addIndex" ${p.index?'checked':''}>生成材料目录和页码</label>
 <section id="imageOptions" hidden>
 <label class="field" id="sizeField">文件大小上限<select id="limit">${[0,2,5].map(n=>`<option value="${n}" ${n===p.limit?'selected':''}>${n?n+' MB · 自动压缩':'不限 · 优先清晰度'}</option>`).join('')}</select></label>
 <label class="field">用途水印<small>选填，应用于每张图片</small><input maxlength="40" autocomplete="off" id="watermark" placeholder="如 仅供本次申请使用" value="${esc(p.watermark)}"></label>
 <div class="warning" id="imageWarning">取消勾选姓名和编号只影响 Word 文字。请在下步逐页框选图片中需要遮挡的信息。</div></section>
 <p id="formatNote"></p>
  <div class="exportNext">${act('saveDoc','选择保存位置','save','','primary')}</div>`);
 function update(){
  const mode=$('#mode').value,pages=mode==='pdf'||mode==='zip',withPic=pages||(mode==='proof'&&$('#includeImage').checked);
  $('#placeBox').hidden=mode!=='xlsx';$('#indexBox').hidden=personal||mode!=='pdf';
  $('#opt').hidden=pages;$('#includeImageBox').hidden=mode!=='proof';$('#imageOptions').hidden=$('#imageWarning').hidden=!withPic;$('#sizeField').hidden=!pages;
  if(pages)$('#imageWarning').textContent='副本会保留所有可见信息。下一步可在图片上拖动框选需要遮挡的区域。';
  else $('#imageWarning').textContent='取消勾选姓名和编号只影响 Word 文字。请在下步单独遮挡图片内容。';
  $('#formatNote').textContent=pages?'导出副本未加密，不含源文件的电子签名。原件保持不变。':'导出文件未加密，默认不含备注和识别原文。请核对名称、单位等文字。';
  $('[data-do=saveDoc]').textContent=withPic?'逐页预览与遮挡':'选择保存位置';
  directoryNotice(p);
 }
 $('#mode').onchange=$('#includeImage').onchange=$('#addIndex').onchange=update;update();
}
let waitingForDocument=false;
function writeDocument(p){
 if(p.precise||waitingForDocument||!busy.hidden||drawing)return;
 if((p.image||p.mode==='pdf'||p.mode==='zip')&&(!p.seen||p.seen.size!==p.pages.length||!pageReady||opening))return toast('请核对所有待预览页面');
 if(p.index&&syncDirectory(p)){
  direct('releaseProof');exportSetup();toast('目录有变化，请重新预览');return;
 }
 if(p.index&&p.recheck.size)return toast('请先重新核对有变化的目录页');
 const options=exportData(p);
 waitingForDocument=true;
 send('doc',options,'正在选择保存位置…');
}
function saveDoc(){
 const p=packet;
 if($('#acknowledge')&&!$('#acknowledge').checked){$('#acknowledge').scrollIntoView({block:'center'});return toast('请先核对材料检查中的重要提示');}
 p.mode=$('#mode').value;
 p.sources=p.ids.map(id=>p.back?byId(id).back.id:byId(id).displayId||id);
 p.index=p.mode==='pdf'&&!p.privateCopy&&$('#addIndex').checked;
 p.location=p.mode==='xlsx'&&$('#includePlace').checked;
 p.holder=$('#includeHolder').checked;p.number=$('#includeNumber').checked;
 p.image=p.mode==='proof'&&$('#includeImage').checked;
 p.watermark=fieldValue('watermark');p.limit=p.mode==='pdf'||p.mode==='zip'?Number(fieldValue('limit')):0;
 if(!p.image&&!['pdf','zip'].includes(p.mode)){
  writeDocument(p);return;
 }
 p.pages=[];
 if(p.index){
  syncDirectory(p);
  for(let j=0;j<p.directory.length;j++)p.pages.push({key:'toc-'+j,item:0,page:j});
 }
 for(const [item,id] of p.ids.entries()){
  const row=byId(id),side=p.back?row.back:row;
  const count=p.image?1:side.pages||1;
  if(p.pages.length+count>2000){p.pages=[];return toast('请分批导出，每批最多 2000 页');}
  for(let i=0;i<count;i++)p.pages.push({key:(side.displayId||side.id)+'-'+i,item:item+(p.index?1:0),page:i});
 }
 p.seen=new Set();p.current=0;previewSheet();
}
function exportData(p){
 const {ids,mode,number,holder,image,privateCopy,back,limit,watermark,marks}=p;
 return {ids,mode,number,holder,image,privateCopy,back,limit,watermark,marks,index:p.index,location:p.location,sources:p.sources,checked:!!p.seen&&p.seen.size===p.pages.length};
}
// The local overlay is a working copy. It can never satisfy the final check.
// Only the next native, burned-in proof is eligible for the "seen" set.
function proofOption(p,i){
 const row=p.pages[i],mark=p.marks[row.key]||[];
 return (i+1)+' · '+(p.recheck.has(row.key)?'请重核':p.seen.has(row.key)?'已预览':'待预览')+(mark.length?' · 遮挡 '+mark.length+' 处':'');
}
function precisionStart(){
 const p=packet;
 if(!p||p.precise||!pageReady||opening||drawing||waitingForDocument)return;
 const key=p.pages[p.current].key,marks=(p.marks[key]||[]).map(x=>x.slice());
 p.precise={key,marks,chosen:marks.length-1,scale:2,pan:false};
 p.seen.delete(key);
 // With existing masks, obtain a clean background once so a moved box
 // never leaves an obsolete black patch behind on the working canvas.
 if(marks.length)requestPage(p.current);
 else{paintPrecision(true);refreshProof();}
}
function paintPrecision(reset=false){
 const p=packet,z=p&&p.precise;if(!z||!pageReady)return;
 const pane=$('.proofbox'),surface=$('#surface'),layer=$('#maskLayer'),image=$('#rendered');
 pane.classList.add('magnified');surface.classList.toggle('panning',z.pan);
 const width=Math.max(1,pane.clientWidth-16),height=Math.max(1,pane.clientHeight-16);
 const aspect=image.naturalWidth/image.naturalHeight;
 surface.style.width=Math.floor(Math.min(width,height*aspect)*z.scale)+'px';
 layer.innerHTML=z.marks.map(([l,t,r,b],i)=>
  `<i class="localBox ${i===z.chosen?'selected':''}" data-rect="${i}" style="left:${l/100}%;top:${t/100}%;width:${(r-l)/100}%;height:${(b-t)/100}%"></i>`).join('');
 if(reset){pane.scrollTop=0;pane.scrollLeft=0;}
 const btn=$('[data-do=panProof]');
 btn.setAttribute('aria-pressed',String(z.pan));btn.textContent=z.pan?'切换到画框':'移动画面';
 $('[data-do=scaleProof]').textContent=z.scale===2?'放大至 3 倍':'改为 2 倍';
 $('#nudgeRow').hidden=!z.marks.length;
 $('#pickBox').innerHTML=z.marks.map((m,i)=>`<option value="${i}">框 ${i+1}</option>`).join('');
 $('#pickBox').value=String(z.chosen);
 $('[data-do=dropBox]').disabled=!z.marks.length;
}
function finishPrecision(commit){
 const p=packet,z=p&&p.precise;
 if(!z||drawing||opening||p.pages[p.current].key!==z.key)return;
 const close=()=>{
  if(p!==packet||z!==p.precise)return;
  if(commit)p.marks[z.key]=z.marks.map(m=>m.slice());
  p.precise=null;$('#maskLayer').innerHTML='';
  $('.proofbox').classList.remove('magnified');$('#surface').classList.remove('panning');
  $('#surface').style.width='';requestPage(p.current);
 };
 if(!commit&&JSON.stringify(p.marks[z.key]||[])!==JSON.stringify(z.marks))
  askExit('取消本页精调？','将恢复到进入精调前的遮挡，不会影响其他页面。',close,'放弃精调');
 else close();
}
function adjustPrecision(action,key){
 const z=packet&&packet.precise;if(!z||drawing||opening||!pageReady)return;
 const m=z.marks[z.chosen],step=30;
 if(action==='scaleProof')z.scale=z.scale===2?3:2;
 else if(action==='panProof')z.pan=!z.pan;
 else if(!m)return;
 else if(action==='dropBox'){
  z.marks.splice(z.chosen,1);z.chosen=Math.min(z.chosen,z.marks.length-1);
 }else if(action==='nudgeBox'){
  if(key==='grow'||key==='shrink'){
   const gap=key==='grow'?step:-step;
   if(gap<0&&(m[2]-m[0]<step*3||m[3]-m[1]<step*3))return toast('遮挡框已经很小');
   m[0]=Math.max(0,m[0]-gap);m[1]=Math.max(0,m[1]-gap);
   m[2]=Math.min(10000,m[2]+gap);m[3]=Math.min(10000,m[3]+gap);
  }else{
   const i=key==='up'||key==='down'?1:0;
   const delta=Math.min(10000-m[i+2],Math.max(-m[i],key==='left'||key==='up'?-step:step));
   m[i]+=delta;m[i+2]+=delta;
  }
 }
 paintPrecision();refreshProof();
}
window.addEventListener('resize',()=>{
 if(!packet||!packet.precise||!$('#rendered'))return;
 if(cancelMask)cancelMask();paintPrecision();
});
function previewSheet(){
 sheet('预览与遮挡',`<div class="turnpage"><button class="iconbtn" data-do="pagePrev" aria-label="上一页">${icon('left')}</button>
 <label class="pageJump"><span id="proofTitle"></span>${packet.pages.length>1?icon('down',15):''}<select id="jumpProof" aria-label="跳转到指定页">${packet.pages.map((x,i)=>`<option value="${i}">${proofOption(packet,i)}</option>`).join('')}</select></label>
 <button class="iconbtn" data-do="pageNext" aria-label="下一页">${icon('right')}</button></div>
 <progress class="proofProgress" max="${packet.pages.length}" value="0" aria-label="已预览页数"></progress>
 <div class="proofbox"><div id="surface"><img id="rendered" alt="本页导出效果" draggable="false"><div id="maskLayer"></div><i id="rubber" hidden></i></div><em id="renderStatus">正在生成预览…</em></div>
 <div class="tools" id="proofTools">${act('editMasks','放大精调','zoom')}${act('undoBox','撤销','restore')}${act('clearBoxes','清空本页','trash')}<span id="pageBytes"></span></div>
 <div id="precisionTools" hidden>
  <div class="fineTools">${act('panProof','移动画面')}${act('scaleProof','放大至 3 倍')}${act('dropBox','删选中框')}</div>
  <div id="nudgeRow"><select id="pickBox" aria-label="选择遮挡框"></select>
   ${[['left','←','向左移动'],['up','↑','向上移动'],['down','↓','向下移动'],['right','→','向右移动'],['shrink','−','缩小遮挡框'],['grow','＋','扩大遮挡框']].map(([k,t,title])=>`<button data-do="nudgeBox" data-key="${k}" aria-label="${title}">${t}</button>`).join('')}
  </div>
 </div>
 <p id="verified" role="status"></p>
 <div class="actions proofActions">${act('changeOpts','调整设置','','','secondary')}${act('confirmPage','下一页','check','','primary')}</div>`);
 $('.sheet').style.animation='none';$('.sheet').classList.add('proofSheet');
 $('#jumpProof').onchange=e=>requestPage(Number(e.target.value));
 $('#pickBox').onchange=e=>{
  if(!packet.precise||drawing)return;
  packet.precise.chosen=Number(e.target.value);paintPrecision();
  const selectedBox=$('.localBox.selected');if(selectedBox)selectedBox.scrollIntoView({block:'nearest',inline:'nearest'});
 };
 const el=$('#surface'),img=$('#rendered'),box=$('#rubber'),owner=packet;
 let start=null,pointer,key,bounds;
 const active=e=>!!start&&pointer===e.pointerId&&packet===owner&&el===$('#surface');
 function stop(){
  box.hidden=true;start=null;drawing=false;cancelMask=null;
  if(packet===owner&&el===$('#surface'))refreshProof();
 }
 function pt(e){
  let r=img.getBoundingClientRect();
  let norm=a=>Math.max(0,Math.min(10000,Math.round(a*10000)));
  return [norm((e.clientX-r.left)/r.width),norm((e.clientY-r.top)/r.height)];
 }
 function rect(e){
  const [x,y]=pt(e),[a,b]=start;return [Math.min(a,x),Math.min(b,y),Math.max(a,x),Math.max(b,y)];
 }
 el.onpointerdown=e=>{
  if(!pageReady||drawing||waitingForDocument||owner!==packet||el!==$('#surface'))return;
  if(owner.precise){
   if(owner.precise.pan)return;
   const hit=e.target.closest('.localBox');
   if(hit){owner.precise.chosen=Number(hit.dataset.rect);paintPrecision();return;}
  }
  bounds=img.getBoundingClientRect();
  if(!bounds.width||!bounds.height)return;
  try{el.setPointerCapture(e.pointerId);}catch(_){return toast('请重新拖动遮挡框');}
  pointer=e.pointerId;key=owner.pages[owner.current].key;
  start=pt(e);drawing=true;cancelMask=stop;box.hidden=true;refreshProof();
 };
 el.onpointermove=e=>{
  if(!active(e))return;
  const [x,y,u,v]=rect(e);
  box.style.cssText=`left:${x/100}%;top:${y/100}%;width:${(u-x)/100}%;height:${(v-y)/100}%`;box.hidden=false;
 };
 el.onpointercancel=el.onlostpointercapture=e=>{if(active(e))stop();};
 el.onpointerup=e=>{
  if(!active(e))return;
  const r=img.getBoundingClientRect();
  if(!pageReady||owner.pages[owner.current].key!==key||
     ['width','height','top','left'].some(k=>Math.abs(bounds[k]-r[k])>1)){
   stop();return toast('页面位置有变化，请重新框选');
  }
  let m=rect(e);stop();
  if(m[2]-m[0]<30||m[3]-m[1]<30)return toast('请拖出一个稍大的框');
  if(owner.precise){
   const z=owner.precise;z.chosen=z.marks.push(m)-1;paintPrecision();refreshProof();return;
  }
  (owner.marks[key]||(owner.marks[key]=[])).push(m);
  requestPage(owner.current);
 };
 requestPage(0);
}
function requestPage(i){
 const p=packet;
 if(!p||!Number.isInteger(i)||i<0||i>=p.pages.length||opening||drawing||waitingForDocument||(p.precise&&i!==p.current))return;
 p.current=i;pageReady=false;opening=true;const active=p.pages[i];
 p.seen.delete(active.key);
 $('#proofTitle').textContent='第 '+(i+1)+' / '+p.pages.length+' 页';
 $('#rendered').style.visibility='hidden';$('#surface').hidden=true;$('#renderStatus').hidden=false;$('#renderStatus').textContent='正在生成预览…';
 $('#pageBytes').textContent='';refreshProof();
 const payload=exportData(p);
 if(p.precise)payload.marks=Object.assign({},payload.marks,{[active.key]:[]});
 send('previewPage',Object.assign(payload,{request:++requestId,item:active.item,page:active.page}));
}
function refreshProof(){
 const p=packet;
 const key=p.pages[p.current].key,z=p.precise,marks=p.marks[key]||[];
 const jump=$('#jumpProof');
 jump.value=String(p.current);jump.disabled=!!z||opening||drawing||p.pages.length<2;
 jump.options[p.current].textContent=proofOption(p,p.current);
 $('.proofProgress').value=p.seen.size;
 $('#proofTools').hidden=!!z;$('#precisionTools').hidden=!z||!pageReady;
 const adjust=$('[data-do=changeOpts]'),confirm=$('[data-do=confirmPage]');
 adjust.textContent=z?'取消精调':'调整设置';
 adjust.disabled=confirm.disabled=opening||drawing;
 if(z){
  $('[data-do=pagePrev]').disabled=$('[data-do=pageNext]').disabled=true;
  $('#verified').classList.remove('warning');
  $('#verified').textContent=z.pan?'拖动画面查看其他位置，切回画框后可继续编辑。':
   '拖动画框，点黑块可选中。箭头移动，− 和 ＋ 调大小。完成后再核对导出效果。';
  confirm.textContent=pageReady?'完成精调':'重新加载';
  return;
 }
 $('[data-do=editMasks]').disabled=drawing||!pageReady;
 $('[data-do=undoBox]').disabled=$('[data-do=clearBoxes]').disabled=drawing||!pageReady||marks.length===0;
 $('[data-do=pagePrev]').disabled=opening||drawing||p.current===0;
 $('[data-do=pageNext]').disabled=opening||drawing||p.current===p.pages.length-1;
 $('[data-do=changeOpts]').disabled=opening||drawing;
 const all=p.seen.size===p.pages.length,again=p.recheck.has(p.pages[p.current].key);
 $('#verified').classList.toggle('warning',again);
 $('#verified').textContent=again?'本页目录已变化，旧遮挡已清除。'+
  (marks.length?`已重新框选 ${marks.length} 处，请核对遮挡位置后确认。`:'请重新框选需要隐藏的信息，再确认本页。'):
  `已预览 ${p.seen.size}/${p.pages.length} 页${marks.length?' · 本页遮挡 '+marks.length+' 处':''}。拖框遮挡，黑块写入副本。${p.pages.length>1?'点页码查看进度。':''}`;
 const next=$('[data-do=confirmPage]');
 next.textContent=!pageReady?'重新加载':again?'已重新核对本页':all?'确认导出':'继续预览';
 next.disabled=opening||drawing;
}
function showPreview(data){
 if(data.request!==requestId)return;
 if(!packet||!$('#rendered')){opening=false;return;}
 const img=$('#rendered');
 img.onload=()=>{
  if(!packet||!$('#rendered')||img!==$('#rendered')||data.request!==requestId)return;
  opening=false;pageReady=true;
  const key=packet.pages[packet.current].key;
  if(!packet.precise&&!packet.recheck.has(key))packet.seen.add(key);
  $('#renderStatus').hidden=true;$('#surface').hidden=false;
  $('#surface').style.width=(41*img.naturalWidth/img.naturalHeight)+'vh';
  img.style.width='100%';img.hidden=false;
  if(packet.precise)paintPrecision(true);
  img.style.visibility='visible';
  $('#pageBytes').textContent=Math.ceil(data.bytes/1024)+' KB';refreshProof();
 };
 img.onerror=()=>{if(data.request===requestId&&packet&&img===$('#rendered'))failedPreview('未能显示本页，请重试');};
 img.src='proof/'+data.token;
}
function failedPreview(msg){
 opening=false;pageReady=false;if(!$('#renderStatus'))return;
 $('#renderStatus').textContent=msg;refreshProof();
}
function extraEvent(event,d){
 if(waitingForDocument&&['done','cancel','error'].includes(event)){
  waitingForDocument=false;
  busy.hidden=true;
  if(event==='done')finishExport();
  if(event==='cancel'){toast('已取消保存，当前设置仍保留');return true;}
 }
 if(event==='pauseDraft'||event==='resumeDraft'){
  if(event==='pauseDraft'&&cancelMask)cancelMask();
  syncDraft(event==='resumeDraft');return true;
 }
 if(event==='drafted'||event==='draftError'){
  if(page!=='edit'||!editing||editing.id!==d.id||!waitingDraft||waitingDraft!==d.seq)return true;
  waitingDraft=0;
  const matches=JSON.stringify(readForm())===lastDraft;
  if(event==='draftError')lastDraft='';
  if(matches)draftHint(event==='drafted'?'草稿已保存到本机':'草稿未保存，请检查存储空间后重试');
  return true;
 }
 if(event==='saved')saveInFlight=false;
 if(event==='error'&&page==='edit'&&saveInFlight){
  saveInFlight=false;busy.hidden=true;syncDraft(true);
 }
 if(event==='pageReady'||event==='pageFailed'){
  if(packet&&opening&&$('#rendered')&&d.request===requestId){
   if(event==='pageReady')showPreview(d);
   else failedPreview(d.message||'预览未完成，请重试');
  }
  return true;
 }
 if(event==='recovery'){busy.hidden=true;recoverySheet(d);return true;}
 if(event==='register'){busy.hidden=true;edit(d,true);return true;}
 if(!['packs','health','abandoned','kept'].includes(event))return false;
 busy.hidden=true;items=d.items;
 if(event==='kept'||event==='abandoned'){
  if(isNew)home();else if(current()&&!current().review)detail(selected);else returnTo();
 }else{
  if(page==='me')me();else if(page==='home')home(window.scrollY);
  if(event==='packs'){dismiss();packMenu();}
 }
 toast(d.message);return true;
}
function extraAction(a,k,id){
 if(lifeAction(a,k,id))return;
 switch(a){
 case 'keep':clearTimeout(draftTimer);dismiss();send('keep',readForm(),'正在保存草稿…');break;
 case 'suggestName':{
  const x=readForm(),topic=x.project||x.title||x.subtype||typeNames[x.kind];
  const suffix=[x.level,x.prize,x.grade].filter(f=>f&&!topic.includes(f)).join('');
  const value=list([x.date,topic,suffix],'_').slice(0,120);
  if(value!==x.name){
   sheet('使用建议名称？','<p>'+esc(value)+'</p><div class="actions">'+act('dismiss','保留原名','','','secondary')+act('useName','使用此名称','check',value,'primary')+'</div>');
  }else toast('当前已是建议名称');
  break;
 }
 case 'useName':dismiss();$('#name').value=k;scheduleDraft();break;
 case 'register':dismiss();send('register',{},'正在新建…');break;
 case 'growth':growthStage=k;stats();break;
 case 'applyRestore':{
  const accept=selectedChanges();
  const repair=!!$('#repairFiles:checked'),restorePreferences=!!$('#restorePreferences:checked');
  checking=false;dismiss();send('applyRestore',{accept,repair,restorePreferences},'正在恢复所选内容…');break;
 }
 case 'moreFile':newFile();break;
 case 'attachPdf':case 'attachGallery':case 'attachPick':case 'attachPhoto':{
  let attach=fieldValue('fileLabel'),revision=fieldValue('fileRole')==='revision';
  if(!attach)return toast('请填写文件名称');
  if(a==='attachPdf'){pdfBrowser.open({back:id,attach,revision});break;}
  if(a==='attachGallery'){albumPicker.open({back:id,attach,revision});break;}
  dismiss();send(a==='attachPhoto'?'photo':'pick',{back:id,attach,revision});break;
 }
 case 'openFile':{
  const file=current().extras.find(f=>f.id===k);
  zoom(Object.assign({name:file.label},file));break;
 }
 case 'fileMenu':sheet('附件管理',`<p>导出的原文件不加密，可能含有个人信息。</p>${act('saveFile','导出完整附件','save',k,'secondary')}${act('deleteFile','移除这个文件','trash',k,'remove')}`);break;
 case 'saveFile':dismiss();send('export',{id,file:k});break;
 case 'deleteFile':sheet('永久移除附件？',`<p>该附件不会进入回收站。原档案和其他文件保留。</p><div class="actions">${act('dismiss','取消','','','secondary')}${act('confirmDeleteFile','移除','trash',k,'danger')}</div>`);break;
 case 'confirmDeleteFile':dismiss();send('removeFile',{id,file:k},'正在移除附件…');break;
 case 'packs':packMenu();break;
 case 'newPack':bundleEditor(null);break;
 case 'openPack':bundleEditor(packs.find(x=>x.id===k));break;
 case 'returnPack':requestDismiss();break;
 case 'saveCombination':{
  const ids=packet.ids;
  const start=()=>{dismiss();bundleEditor(null,ids);};
  if(proofChanged())askExit('改为新建材料包？','只会带入档案和顺序。本次遮挡和预览进度不会保留。',start,'继续新建');
  else start();
  break;
 }
 case 'packMore':morePackChoices();break;
 case 'packAdd':case 'packRemove':changePackChoice(a==='packAdd',k);break;
 case 'moveUp':case 'moveDown':reorder(Number(k),a==='moveUp'?-1:1);break;
 case 'editPackAgain':editBundle();break;
 case 'packSave':case 'confirmPackSave':{
  if(!packEdit.name.trim())return toast('给材料包起个名字');
  if(!packEdit.ids.length)return toast('请至少添加一份档案');
  if(a==='packSave'&&packEdit.unavailable){
   sheet('确认更新材料包？',`<p>保存后，将从这个组合移除 ${packEdit.unavailable} 份暂不可用的档案，只保留当前列出的 ${packEdit.ids.length} 份。原档案不会被删除。只想导出可用材料时，可返回编辑并点「导出材料」。</p><div class="actions">${act('editPackAgain','返回编辑','','','secondary')}${act('confirmPackSave','移除并保存','','','primary')}</div>`);
   break;
  }
  const {id:packId,name,ids}=packEdit;
  send('pack',{id:packId,name,ids},'正在保存材料包…');break;
 }
 case 'packUse':material(packEdit.ids);break;
 case 'packDelete':confirmAction('删除材料包？','只删除组合，所有档案仍会保留。','deletePack','删除');break;
 case 'deletePack':send('dropPack',{id:packEdit.id},'正在移除材料包…');break;
 case 'privateCopy':material([id],true);break;
 case 'editMasks':precisionStart();break;
 case 'panProof':case 'scaleProof':case 'dropBox':case 'nudgeBox':adjustPrecision(a,k);break;
 case 'pagePrev':case 'pageNext':requestPage(packet.current+(a==='pageNext'?1:-1));break;
 case 'undoBox':case 'clearBoxes':{
  let key=packet.pages[packet.current].key;
  if(a==='undoBox')packet.marks[key].pop();else packet.marks[key]=[];
  requestPage(packet.current);break;
 }
 case 'changeOpts':if(packet.precise){finishPrecision(false);break;}direct('releaseProof');exportSetup();break;
 case 'confirmPage':{
  if(!pageReady)return requestPage(packet.current);
  if(packet.precise){finishPrecision(true);break;}
  const key=packet.pages[packet.current].key;
  if(packet.recheck.delete(key)){
   packet.seen.add(key);refreshProof();
   if(packet.seen.size===packet.pages.length)return;
  }
  const i=packet.pages.findIndex(x=>!packet.seen.has(x.key));
  if(i!==-1)return requestPage(i);
  writeDocument(packet);break;
 }
 }
}


const pdfPicker=(()=>{
 let state=null;
 function close(){
  if(!state)return;
  const token=state.token;state=null;
  direct('pdfClose',{token});
 }
 function update(){
  const n=state.selected.size;
  const submit=$('[data-do="pdfSubmit"]');
  submit.disabled=n===0;submit.textContent=n?'导入 '+n+' 份 PDF':'请选择 PDF';
  const count=state.visible.filter(x=>state.selected.has(x.id)).length;
  const shown=state.visible.filter(x=>!x.blocked).length;
  $('#pdfSummary').textContent=(state.query?'找到 '+state.visible.length+' 份':'共 '+state.files.length+' 份')+' · 已选 '+n+' 份';
  const toggle=$('[data-do="pdfAll"]');
  toggle.hidden=state.files.length<2||shown===0;
  toggle.textContent=(count===shown?'取消全选':'全选')+(state.query?'当前结果':'');
  for(const c of document.querySelectorAll('#pdfList input'))c.checked=state.selected.has(Number(c.value));
 }
 const fileSize=n=>n<0?'大小未知':n<1048576?Math.max(1,Math.ceil(n/1024))+' KB':(n/1048576).toFixed(1)+' MB';
 function render(){
  const s=state;
  const q=s.query.trim().toLowerCase();
  s.visible=s.files.filter(x=>x.name.toLowerCase().includes(q));
  const list=elList();
  list.innerHTML=s.visible.map(x=>{
   const hint=x.blocked?(x.size===0?'空文件':'超过 80 MB'):fileSize(x.size);
   const image=x.blocked?`<span class="pdfUnavailable">${icon('file',28)}</span>`:
     `<button class="pdfCover" data-do="pdfZoom" data-key="${x.id}" aria-label="查看 ${esc(x.name)} 首页">
       <img src="pdfview/${s.token}/${x.id}/small" alt="PDF 首页" loading="lazy">
       <i>${icon('zoom',13)}</i></button>`;
   return `<div class="pdfRow${x.blocked?' unavailable':''}">${image}
    <label><span><b>${esc(x.name)}</b><small>${hint}</small></span>
    <input type="checkbox" value="${x.id}" ${x.blocked?'disabled':''}></label></div>`;
  }).join('')||'<p class="pdfNone">未找到匹配的文件。试试其他文件名。</p>';
  list.scrollTop=0;update();
 }
 function elList(){return $('#pdfList');}
 function show(d){
  const prev=state&&state.token===d.token?state:null;
  const selected=prev?prev.selected:new Set();
  for(const x of d.files)if(!x.blocked&&(!prev||x.id>=prev.files.length))selected.add(x.id);
  state=Object.assign({},d,{selected,query:'',pending:false});
  const one=d.files.length===1;
  sheet('核对 PDF',`<div class="pdfCheck${one?' onePdf':''}">
   ${d.files.length>3?`<label class="pdfFind">${icon('search',18)}<input id="pdfSearch" type="search" placeholder="在已选文件中搜索名称" aria-label="搜索 PDF 文件名"></label>`:''}
   <div class="pdfInfo"><span id="pdfSummary" role="status"></span>${act('pdfAll','全选')}</div>
   <div id="pdfList"></div>
   <div class="pdfHelp">${icon('lock',14)}点缩略图预览首页，确认导入后才会收录</div>
   <div class="pdfActions">${d.single?'':act('pdfMore','系统补选','add','','secondary')}${act('pdfSubmit','导入','','','primary')}</div>
  </div>`);
  $('.sheet').classList.add('pdfPanel');
  elList().addEventListener('error',e=>{
   if(e.target.tagName!=='IMG')return;
   const btn=e.target.parentElement;
   btn.innerHTML='<small>无预览</small>';
   btn.title='文件来源不支持预览或 PDF 受保护，可尝试直接导入';
   btn.setAttribute('aria-label',btn.title);
  },true);
  elList().onchange=e=>{
   if(e.target.type!=='checkbox')return;
   const id=Number(e.target.value);
   if(e.target.checked)selected.add(id);else selected.delete(id);
   update();
  };
  const search=$('#pdfSearch');
  if(search)search.oninput=()=>{state.query=search.value;render();};
  render();
  if(prev){
   if(prev.files.length===d.files.length)toast('这些 PDF 已在列表中');
   else{elList().scrollTop=elList().scrollHeight;toast('新增 '+(d.files.length-prev.files.length)+' 份 PDF');}
  }
 }
 function receive(event,d){
  if(event==='pdfReview'){busy.hidden=true;show(d);return true;}
  if(state&&state.pending){
   if(['draft','batch','side'].includes(event))dismiss();
   else if(event==='error'||event==='cancel')state.pending=false;
  }
  return false;
 }
 function action(a,key){
  if(!state||state.pending)return;
  if(a==='pdfZoom'){
   const pages=state.visible.filter(f=>!f.blocked),start=pages.findIndex(f=>f.id===Number(key));
   if(start<0||viewer)return;
   previewDocuments(pages,start,x=>'pdfview/'+state.token+'/'+x.id+'/large',
    x=>state.selected.has(x.id),x=>{
     if(state.selected.has(x.id))state.selected.delete(x.id);
     else{if(state.single)state.selected.clear();state.selected.add(x.id);}
     update();
    });
  }else if(a==='pdfMore'){
   send('pdfMore',{token:state.token},'正在打开文件选择器…');
  }else if(a==='pdfAll'){
   const visible=state.visible.filter(x=>!x.blocked);
   const clear=visible.every(x=>state.selected.has(x.id));
   visible.forEach(x=>clear?state.selected.delete(x.id):state.selected.add(x.id));
   update();
  }else if(a==='pdfSubmit'&&state.selected.size){
   state.pending=true;
   send('pdfImport',{token:state.token,ids:state.files.filter(x=>state.selected.has(x.id)).map(x=>x.id)},'正在收录 PDF…');
  }
 }
 return {action,receive,close};
})();

function previewDocuments(files,start,src,active,choose){
 if(viewer||start<0||!files.length)return;
 zoom({name:files[start].name,pages:files.length},{document:true,start,url:i=>src(files[i]),change:(i,wrap)=>{
  const file=files[i],foot=wrap.querySelector('.foot');
  wrap.querySelector('.top span').textContent=file.name+' · 首页';
  foot.classList.add('photoZoom');
  if(files.length===1)foot.innerHTML='<span>双击放大</span>';
  let btn=foot.querySelector('.photoChoose');
  if(!btn){btn=document.createElement('button');btn.className='photoChoose';foot.appendChild(btn);}
  const paint=()=>{const on=active(file);btn.textContent=on?'已选中':'选中这份';btn.setAttribute('aria-pressed',String(on));};
  btn.onclick=()=>{choose(file);paint();};paint();
 }});
}
const pdfBrowser=(()=>{
 let s=null,seq=0;
 const el=id=>document.getElementById(id);
 const actions=(a,title,ic,cls='link')=>act('shelf'+a,title,ic,'',cls);
 const control=(id,label)=>`<label class="shelfSelect"><span></span>${icon('down',14)}<select id="${id}" aria-label="${label}"></select></label>`;
 const systems=()=>actions('System','系统选文件','file','secondary');
 const add=()=>actions('Add','添加文件夹','add','primary');
 function open(context){
  if(s)return;
  dismiss();
  const root=document.createElement('section');
  root.id='pdfBrowser';root.setAttribute('role','dialog');root.setAttribute('aria-modal','true');root.setAttribute('aria-label','选择 PDF');
  s={root,context,single:!!(context.back||context.privateImport),group:'',order:'new',query:'',cols:'3',only:false,
    selected:new Set(),folders:[],files:[],byRef:new Map(),visible:[],loaded:0,token:'',ready:false,seq:0};
  root.innerHTML=`<div class="shelfTop"><button data-do="shelfBack" class="iconbtn" aria-label="返回">${icon('back',22)}</button>
   <h2>选择 PDF</h2><button data-do="shelfReload" class="iconbtn" aria-label="刷新文件夹">${icon('restore',19)}</button>
   <button data-do="shelfManage" id="shelfManage" hidden>${icon('folder',17)}管理</button></div>
   <div id="shelfTools" hidden>
    <div class="shelfBar"><label class="pdfFind">${icon('search',18)}<input type="search" placeholder="搜索文件名或文件夹" id="shelfQuery" aria-label="搜索文件名或文件夹"></label>${control('shelfLayout','显示方式')}</div>
    <div class="shelfFilters">${control('shelfGroup','文件夹')}${control('shelfOrder','排序方式')}<button id="shelfChosen" data-do="shelfSelected">已选 0</button></div>
    <div class="shelfNotice" id="shelfWarning" hidden>部分位置读取不完整，请刷新或在「管理」中检查授权。</div>
   </div>
   <div id="shelfEmpty"></div>
   <div id="shelfWindow" hidden><div id="shelfTiles"></div></div>
   <div id="shelfBottom" hidden><div class="shelfCaption"><span id="shelfTotal"></span><span>点按勾选 · 长按看首页</span></div>
    <div class="shelfActions">${systems()}${actions('Import','导入 PDF','','primary')}</div></div>`;
  document.body.appendChild(root);document.body.style.overflow='hidden';
  screenEl.setAttribute('inert','');screenEl.setAttribute('aria-hidden','true');
  layout();
  select('shelfOrder',[['new','最近修改'],['name','文件名称'],['old','最早修改']],s.order);
  el('shelfQuery').oninput=e=>{s.query=e.target.value;render();};
  root.onchange=e=>{
   const k=e.target.id;if(!['shelfLayout','shelfOrder','shelfGroup'].includes(k))return;
   const value=e.target.value;
   e.target.parentNode.querySelector('span').textContent=e.target.options[e.target.selectedIndex].textContent;
   if(k==='shelfLayout'){s.cols=value;direct('pdfLayout',{columns:Number(value)});}
   if(k==='shelfOrder')s.order=value;
   if(k==='shelfGroup'){s.group=value;s.only=false;}
   render();
  };
  const area=el('shelfWindow');
  area.onscroll=()=>{stopHold();if(area.scrollHeight-area.scrollTop<area.clientHeight+550)more();};
  area.addEventListener('error',e=>{
   if(e.target.tagName!=='IMG')return;
   e.target.hidden=true;e.target.parentNode.classList.add('noCover');
  },true);
  area.oncontextmenu=e=>e.preventDefault();
  area.onpointerdown=e=>{
   stopHold();s.skip=null;
   const tile=e.target.closest('.shelfTile');if(!tile||!e.isPrimary)return;
   s.hold={x:e.clientX,y:e.clientY,timer:setTimeout(()=>{
    if(!s||!tile.isConnected)return;
    s.skip=tile.dataset.ref;preview(s.skip);stopHold();
   },440)};
  };
  area.onpointermove=e=>{if(s&&s.hold&&Math.hypot(e.clientX-s.hold.x,e.clientY-s.hold.y)>8)stopHold();};
  area.onpointerup=area.onpointercancel=area.onpointerleave=stopHold;
  load();
 }
 function layout(){select('shelfLayout',[['3','3 列'],['4','4 列'],['5','5 列'],['1','列表']],s.cols);}
 function stopHold(){if(s&&s.hold){clearTimeout(s.hold.timer);s.hold=null;}}
 function select(id,options,value){
  const elem=el(id);
  elem.innerHTML=options.map(([v,k])=>`<option value="${esc(v)}">${esc(k)}</option>`).join('');
  elem.value=value;
  elem.parentNode.querySelector('span').textContent=elem.options[elem.selectedIndex<0?0:elem.selectedIndex].textContent;
 }
 function note(title,text,buttons='',ic='folder'){
  el('shelfEmpty').innerHTML=`<div><div class="shelfIcon">${icon(ic,37)}</div><h2>${title}</h2><p>${text}</p>${buttons}</div>`;
  el('shelfEmpty').hidden=false;el('shelfWindow').hidden=true;
 }
 function load(){
  if(!s)return;
  if(viewer)viewer.close();
  stopHold();
  s.seq=++seq;s.token='';s.files=[];s.byRef.clear();s.ready=false;s.asleep=false;
  s.before=el('shelfWindow').scrollTop;
  el('shelfTiles').innerHTML='';el('shelfBottom').hidden=el('shelfTools').hidden=el('shelfManage').hidden=true;
  note('正在查找 PDF…','只查看你授权的文件夹及其子文件夹。',systems());
  direct('pdfBrowse',{seq:s.seq});
 }
 function index(d){
  if(d.seq!==s.seq)return;
  if(d.folders){
   s.token=d.token;s.folders=d.folders;
   if(!s.initialized&&[1,3,4,5].includes(d.columns)){s.cols=String(d.columns);layout();}
   s.initialized=true;
  }
  if(s.token!==d.token)return;
  for(const item of d.files){s.files.push(item);s.byRef.set(item.ref,item);}
  if(!d.last)return;
  const dirs=s.folders;
  s.ready=true;
  let lost=0;
  for(const k of s.selected)if(!s.byRef.has(k)||s.byRef.get(k).blocked){s.selected.delete(k);lost++;}
  if(lost)toast(lost+' 份已选文件已不可用');
  if(!s.selected.size)s.only=false;
  if(!dirs.length){
   s.group='';s.query='';el('shelfQuery').value='';
   note('从常用文件夹选择 PDF','首次添加文件夹时，在系统窗口确认读取权限。以后点「选择 PDF」，就能直接在这里看首页、搜索和多选。',
    add()+systems()+'<small>如果无法选择整个「下载」目录，可添加里面的子文件夹，或用「系统选文件」临时导入。</small>');
   return;
  }
  s.names=new Map(dirs.map(x=>[x.key,x.name]));
  if(!s.names.has(s.group))s.group='';
  select('shelfGroup',[['','全部文件夹'],...dirs.map(d=>[d.key,d.name])],s.group);
  el('shelfWarning').hidden=!dirs.some(d=>d.incomplete);
  el('shelfBottom').hidden=el('shelfTools').hidden=el('shelfManage').hidden=false;
  render(s.before);
 }
 function render(y=0){
  if(!s.ready||!s.folders.length)return;
  stopHold();
  const q=s.query.toLowerCase().trim();
  const rows=s.files.filter(f=>{
   if(s.only)return s.selected.has(f.ref);
   if(s.group&&!f.groups.includes(s.group))return false;
   return !q||[f.name,f.folder,...f.groups.map(k=>s.names.get(k))].join(' ').toLowerCase().includes(q);
  });
  rows.sort((a,b)=>(s.order==='new'?b.modified-a.modified:s.order==='old'?a.modified-b.modified:0)||a.name.localeCompare(b.name,'zh-CN',{numeric:true}));
  s.visible=rows;s.loaded=0;
  const list=el('shelfTiles');
  list.innerHTML='';list.dataset.cols=s.cols;
  el('shelfGroup').disabled=el('shelfQuery').disabled=s.only;
  el('shelfChosen').setAttribute('aria-pressed',String(s.only));
  el('shelfWindow').hidden=!rows.length;el('shelfEmpty').hidden=!!rows.length;
  if(!rows.length){
   if(s.group||q)note('没找到匹配的 PDF','可以清除筛选条件，查看其他文件夹。',actions('Reset','查看全部','','secondary'),'search');
   else note('还没找到 PDF','请确认已连接的文件夹里有 PDF，或在「管理」中检查读取权限。',add());
  }
  more(Math.max(60,Math.ceil(y/52)*5+60));el('shelfWindow').scrollTop=y;
  update();
 }
 const size=n=>n<0?'大小未知':n<1048576?Math.max(1,Math.round(n/1024))+' KB':(n/1048576).toFixed(1)+' MB';
 function more(limit=60){
  if(!s||!s.ready||s.loaded>=s.visible.length)return;
  const batch=s.visible.slice(s.loaded,s.loaded+limit);s.loaded+=batch.length;
  const list=el('shelfTiles');
  list.insertAdjacentHTML('beforeend',batch.map(x=>{
   const mark=s.selected.has(x.ref);
   const folder=[s.names.get(x.groups[0]),x.folder].filter(Boolean).join(' / ');
   const info=x.blocked?(x.size===0?'空文件':'超过 80 MB'):size(x.size);
   const meta=x.modified?new Date(x.modified).toLocaleDateString('zh-CN'):'';
   const title=s.cols==='1'?x.name:(x.name.replace(/[.]pdf$/i,'')||x.name);
   return `<div class="shelfTile${x.blocked?' unavailable':''}" data-ref="${x.ref}">
    <button class="shelfFile" data-do="shelfToggle" data-key="${x.ref}" aria-label="${esc(x.name)}" aria-pressed="${mark}" ${x.blocked?'disabled':''}>
     <span class="shelfCover">${x.blocked?icon('file',24):`<img alt="" src="pdffile/${s.token}/${x.id}/small" loading="lazy">`}<i>${icon('check',14)}</i></span>
     <span class="shelfLabel"><b>${esc(title)}</b><small>${info}<em>${esc(meta)}</em></small><em>${esc(folder)}</em></span>
    </button>
    ${x.blocked?'':`<button class="shelfZoom" data-do="shelfZoom" data-key="${x.ref}" aria-label="预览 ${esc(x.name)} 首页">${icon('zoom',14)}</button>`}
   </div>`;
  }).join(''));
 }
 function update(){
  const n=s.selected.size,submit=el('shelfBottom').querySelector('[data-do=shelfImport]');
  submit.disabled=!n;submit.textContent=n?'导入 '+n+' 份':'导入 PDF';
  el('shelfTotal').textContent=(s.only?'已选 ':'共 ')+s.visible.length+' 份';
  el('shelfChosen').textContent=s.only?'返回全部':'已选 '+n;
 }
 function toggle(key){
  const x=s.byRef.get(key);if(!x||x.blocked)return;
  if(s.selected.has(key))s.selected.delete(key);
  else{if(s.single)s.selected.clear();s.selected.add(key);}
  if(s.only){if(!s.selected.size)s.only=false;render(el('shelfWindow').scrollTop);return;}
  for(const b of el('shelfTiles').querySelectorAll('.shelfFile'))b.setAttribute('aria-pressed',String(s.selected.has(b.dataset.key)));
  update();
 }
 function preview(key){
  const files=s.visible.filter(f=>!f.blocked);
  previewDocuments(files,files.findIndex(f=>f.ref===key),f=>'pdffile/'+s.token+'/'+f.id+'/large',
   f=>s.selected.has(f.ref),f=>toggle(f.ref));
 }
 function manage(){
  sheet('管理 PDF 文件夹','<p>只读取已授权的文件夹及其子文件夹。移除授权不会删除原件或已收录的档案。</p>'+
   s.folders.map(d=>`<div class="shelfDir">${icon('folder',19)}<span>${esc(d.name)}<small>${d.incomplete?'读取不完整，可移除后重新添加':s.files.filter(f=>f.groups.includes(d.key)).length+' 份 PDF'}</small></span>${act('shelfForget','移除','',d.key)}</div>`).join('')+
   '<div class="shelfAdd">'+add()+'</div><div class="hint">首次添加需要到系统窗口确认。若无法添加整个「下载」目录，请选择子文件夹。</div>');
 }
 function close(restore=false){
  if(!s)return;
  const {root,context}=s;stopHold();root.remove();s=null;direct('pdfLeave');
  screenEl.removeAttribute('inert');screenEl.removeAttribute('aria-hidden');document.body.style.overflow='';
  if(restore&&context.attach){newFile();el('fileLabel').value=context.attach;el('fileRole').value=context.revision?'revision':'';}
 }
 function back(){
  if(s.selected.size)confirmAction('退出 PDF 选择？','还有 '+s.selected.size+' 份未导入，退出会取消这次勾选。','shelfQuit','退出');
  else close(true);
 }
 function system(){
  s.external=true;send('pdfSystem',s.context,'正在打开系统选文件窗口…');
 }
 function action(a,k){
  if(!s)return;
  switch(a){
   case 'shelfBack':back();break;
   case 'shelfQuit':dismiss();close(true);break;
   case 'shelfReload':load();break;
   case 'shelfManage':manage();break;
   case 'shelfAdd':
    if(!overlay.hidden)dismiss();
    s.external=true;send('pdfConnect',{},'正在打开系统授权窗口…');break;
   case 'shelfForget':{
    const folder=s.folders.find(f=>f.key===k);if(!folder)return;
    sheet('移除文件夹授权？','<p>荣誉册将不再通过「'+esc(folder.name)+'」读取文件。手机里的文件和已收录档案都会保留。</p><div class="actions">'+act('dismiss','取消','','','secondary')+act('shelfRemove','移除授权','',k,'danger')+'</div>');break;
   }
   case 'shelfRemove':dismiss();send('pdfDisconnect',{key:k},'正在移除授权…');break;
   case 'shelfSelected':if(!s.selected.size)return toast('还没有勾选 PDF');s.only=!s.only;render();break;
   case 'shelfReset':s.query=s.group='';el('shelfQuery').value='';select('shelfGroup',[['','全部文件夹'],...s.folders.map(d=>[d.key,d.name])],'');render();break;
   case 'shelfToggle':case 'shelfZoom':
    if(s.skip===k){s.skip=null;return;}
    if(a==='shelfZoom')preview(k);else toggle(k);break;
   case 'shelfSystem':
    if(s.selected.size)confirmAction('改用系统窗口？','选取其他文件后，本页的勾选会被替换。取消系统选取仍会保留勾选。','shelfSwitch','继续');
    else system();break;
   case 'shelfSwitch':dismiss();system();break;
   case 'shelfImport':
    if(!s.selected.size||!s.ready)return;
    s.pending=true;send('pdfFolderImport',Object.assign({},s.context,{token:s.token,ids:[...s.selected].map(r=>s.byRef.get(r).id)}),'正在收录 PDF…');break;
  }
 }
 function receive(event,d){
  if(event==='pdfFolderChange'){
   busy.hidden=true;
   if(s){s.external=false;s.asleep=false;if(d)load();}
   if(d)toast(d);return true;
  }
  if(event==='pdfCatalog'){if(s)index(d);return true;}
  if(event==='pdfFolderError'){
   if(s&&s.seq===d)note('暂时无法读取文件夹','可以刷新重试，或用系统窗口单独选择文件。',actions('Reload','重新加载','','primary')+systems());
   return true;
  }
  if(!s)return false;
  if(event==='pdfReview'||(s.pending&&['draft','batch','side'].includes(event))){close();return false;}
  if(event==='error'||event==='cancel'){s.pending=false;s.external=false;s.asleep=false;}
  if(event==='pauseDraft')s.asleep=true;
  if(event==='resumeDraft'&&s.asleep&&!s.external&&!s.pending&&busy.hidden){if(!overlay.hidden)dismiss();load();}
  return false;
 }
 return {open,active:()=>!!s,action,back,receive};
})();
