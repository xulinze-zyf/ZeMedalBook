'use strict';
let nativeDark=null,prefs={},requestId=0,posterJpg='',posterIds=[],wallFrom='home',wallYear='',wallView='wall',wallPage=0;
const stagesList=['小学','初中','高中','中职','大学','研究生'];
const appNames=Object.assign({},labels,{name:'名称',kind:'类别',note:'备注',star:'收藏',pinned:'荣誉墙置顶',review:'校对状态',archived:'归档',trashed:'回收站',writing:'编辑草稿',scan:'识别信息与校正',valid:'有效期与提醒',history:'版本历史',checkedVersion:'版本确认',version:'当前版本、日期、编号与相关文件',back:'证件背面',extras:'附件',indefinite:'长期有效'});
function lifeFields(r){
 return `${combo('location','纸质原件位置',['仅电子版','家中书柜','学校保管','暂借他人','原件遗失'].concat(items.filter(x=>!nonPublic(x)).map(x=>x.location)),r.location)}
 <div id="academics">
 <details class="expand" id="education" ${r.schoolYear||r.gradeYear||r.term?'open':''}><summary>学年与学期<span id="termHint"></span></summary>
 <div class="twin">${textField('schoolYear','学年',r.schoolYear,'2025-2026')}${textField('gradeYear','年级',r.gradeYear,'如 高一')}</div>
 ${combo('term','学期',['上学期','下学期','暑假','寒假'],r.term)}
 ${act('enrollment','设置入学年份','institute')}${act('recompute','重新建议','restore')}</details>
 <details class="expand"><summary>成长经历<span>选填</span></summary>
 ${textField('period','活动时间',r.period,'比赛或项目周期')}
 <div class="twin">${textField('mentor','指导老师',r.mentor)}${textField('role','我的角色',r.role)}</div>
 ${textField('team','合作成员',r.team)}
 <label class="field">经历与心得<textarea id="story" maxlength="2000" placeholder="当时做了什么，哪件事最让你难忘？">${esc(r.story)}</textarea></label>
 <p class="tip">成长经历不会自动写入求职材料。</p></details></div>`;
}
let autoTerm={};
function setupTerm(){
 autoTerm={};
 for(let k of ['stage','date','picker']){
  const el=$('#'+k);if(!el)continue;
  el.addEventListener('change',()=>suggestTerm());
  if(k!=='picker')el.addEventListener('input',()=>suggestTerm());
 }
 suggestTerm();
}
function periodAt(d,stage,settings=prefs){
 if(!/^\d{4}-\d{2}(-\d{2})?$/.test(d))return {};
 const m=Number(d.slice(5,7)),y=Number(d.slice(0,4));
 if(m<1||m>12)return {};
 const start=settings.autumn||9,spring=settings.spring||2;
 const year=m>=start?y:y-1;
 const result={schoolYear:year+'-'+(year+1),term:m>=start||m<spring?'上学期':'下学期'};
 const names={小学:['一年级','二年级','三年级','四年级','五年级','六年级'],初中:['初一','初二','初三'],高中:['高一','高二','高三'],中职:['中职一年级','中职二年级','中职三年级'],大学:['大一','大二','大三','大四','大五','大六'],研究生:['研一','研二','研三','研四','研五']};
 const i=year-Number((settings.starts||{})[stage]);
 if(names[stage]&&names[stage][i])result.gradeYear=names[stage][i];
 return result;
}
function suggestTerm(force=false){
 if(!$('#education'))return;
 const stage=fieldValue('stage'),v=stagesList.includes(stage)?periodAt(fieldValue('date'),stage):{};
 for(let k of ['schoolYear','term','gradeYear']){
  const el=$('#'+k);
  if((force&&v[k])||!el.value||autoTerm[k]===el.value){
   el.value=v[k]||'';autoTerm[k]=el.value;
  }
 }
 $('#termHint').textContent=list([fieldValue('gradeYear'),fieldValue('term')])||'可手填';
 if(force){
  if(v.schoolYear){$('#education').open=true;scheduleDraft();}
  else toast('请先填写成长阶段和至少到月份的日期');
 }
}
function enrollment(){
 const times=prefs.starts||{};
 const month=(id,name,def)=>`<label class="field">${name}<select id="${id}">${Array.from({length:12},(_,i)=>`<option value="${i+1}" ${i+1===def?'selected':''}>${i+1} 月</option>`).join('')}</select></label>`;
 sheet('入学年份与学期',`<p>只需填用到的阶段。根据获奖或签发年月建议年级和学期，可在每份档案中手动更正。</p>
 <div class="twin">${stagesList.map((a,i)=>`<label class="field">${a}入学年份<input id="enter${i}" type="text" inputmode="numeric" maxlength="4" placeholder="选填" value="${esc(times[a]||'')}"></label>`).join('')}${month('autumn','上学期开始',prefs.autumn||9)}${month('spring','下学期开始',prefs.spring||2)}</div>
 <p class="tip">按跨年的学年计算。寒暑假可手动选择。入学年份和学期随加密备份保存，恢复时可选。</p>${act('saveYears','保存设置','check','','primary')}`);
}
function saveYears(){
 const starts={};
 for(let i=0;i<stagesList.length;i++){
  const y=fieldValue('enter'+i);
  if(y&&!/^(19|20|21)\d{2}$/.test(y))return toast('请输入四位入学年份');
  if(y)starts[stagesList[i]]=Number(y);
 }
 const autumn=Number(fieldValue('autumn')),spring=Number(fieldValue('spring'));
 if(autumn<=spring)return toast('上学期的开始月份应晚于下学期');
 savePrefs({starts,autumn,spring});
 if(page==='edit')suggestTerm(true);
}
function versionPanel(x){
 if(nonPublic(x))return '';
 const versions=(x.extras||[]).filter(f=>f.revision);
 if(!versions.length)return '';
 return `<div class="edition"><div>${icon('time',19)}<span>当前版本<b>${esc(x.versionLabel||'初始原件')}</b></span>${act('versions','切换版本','right')}</div>
 <small>${x.checkedVersion?'预览和材料包都使用此版本':'有新存入的版本，请核对导出哪一份'}</small></div>`;
}
function versions(){
 const x=current(),r=[{id:x.id,label:'初始原件'}].concat((x.extras||[]).filter(f=>f.revision));
 if(x.writing)return toast('请先保存或放弃编辑草稿');
 sheet('选择当前版本',`<p>切换后，预览、原件导出和材料包会一起更新。旧版文件及其日期与编号保留。</p>`+r.map(f=>{
  const on=f.id===(x.activeFile||x.id),known=on?x:(x.history||{})[f.id]||{};
  return `<button class="option" data-do="version" data-key="${f.id}"><span class="square">${icon(on?'check':'file')}</span><span class="sub"><b>${esc(f.label)}</b><small>${esc(list([on?'当前使用':'',known.indefinite?'长期':known.expires?'有效期至 '+known.expires:known.date?'签发日期 '+known.date:'日期待核对']))}</small></span>${icon('right',16)}</button>`;
 }).join(''));
}
function versionEditor(file){
 const r=current(),v=(r.history||{})[file]||{},f=(r.extras||[]).find(a=>a.id===file);
 if(file===(r.activeFile||r.id)){
  dismiss();send('activate',{id:r.id,file},'确认当前版本…');return;
 }
 sheet('核对版本信息',`<p>切换到「${esc(f?f.label:'初始原件')}」。请以该文件为准填写。未填写的日期、编号和提醒将留空，其他档案信息沿用。</p>
 ${textField('vNumber','编号',v.number||'','可留空')}
 ${textField('vDate','签发日期',v.date||'','年、年月或完整日期')}
 <label class="field">有效期至<input type="date" id="vExpires" value="${esc(v.expires||'')}"></label>
 <label class="check"><input type="checkbox" id="vLong" ${v.indefinite?'checked':''}>长期有效</label>
 ${selectField('vRemind','提前提醒',['30 天','60 天','90 天'],v.remind?v.remind+' 天':'','不提醒')}
 <div class="spaced">${act('activate','设为当前版本','check',file,'primary')}</div>`);
 const long=$('#vLong'),expires=$('#vExpires'),remind=$('#vRemind');
 function syncValidity(){
  expires.disabled=long.checked;
  remind.disabled=long.checked||!expires.value;
  if(remind.disabled)remind.value='';
 }
 long.onchange=()=>{if(long.checked)expires.value='';syncValidity();};
 expires.onchange=()=>{long.checked=false;syncValidity();};
 remind.onchange=()=>{if(remind.value&&!notifications)send('notices');};
 syncValidity();
}
function recoverySheet(d){
 checking=true;
 const groups=d.changes.map((x,i)=>{
  let values=x.values||{};
  return `<section class="conflict" data-id="${esc(x.id)}">
  <label class="check"><input type="checkbox" class="every"><b>${i+1}. ${esc(x.name)}</b></label>
  <div>${x.fields.map(k=>{
   const pair=values[k]||(k==='expires'?[x.from,x.to]:['','']);
   const view=v=>k==='kind'?typeNames[v]||v:v;
   return `<label class="check"><input type="checkbox" value="${esc(k)}" class="one"><span>${esc(appNames[k]||k)}
   ${pair[0]||pair[1]?`<small>${esc(view(pair[0])||'空')} → ${esc(view(pair[1])||'空')}</small>`:''}</span></label>`;
  }).join('')}</div></section>`;
 }).join('');
 sheet('备份校验通过',`<div class="counts">${[[d.added,'新增'],[d.changes.length,'有变化'],[d.same,d.retained?'无需更新':'字段相同']].map(([num,txt])=>`<span><strong>${num}</strong>${txt}</span>`).join('')}</div>
 ${d.retained?`<p class="hint">${d.retained} 份档案有仅本机保存的内容或证件限制。恢复会保留这些内容和限制，附件数量按合并后显示。</p>`:''}
 <p>${d.packs?'将添加 '+d.packs+' 个材料包。':''}${groups?'本机 → 备份。勾选要采用的备份字段，其余保留本机值。切换版本时同步日期、编号、提醒、校正与草稿，原版本保留本机修改。换背面时，原背面转为附件。':'尚未写入本机。'}</p>
 ${d.repairs?`<div class="warning">核对本机文件时发现 ${d.repairs} 份原件或缩略图缺失、损坏。备份中有校验通过的同一份文件。</div><label class="check"><input id="repairFiles" type="checkbox" checked>用备份修复这 ${d.repairs} 份文件</label>`:''}
 ${d.hasPreferences?`<label class="check"><input id="restorePreferences" type="checkbox"><span class="prefExplanation">带回个人偏好<small>用备份里的外观、首页入口、入学年份、学期和常用水印覆盖相应设置。应用锁、权限和备份提醒保持不变。</small></span></label>`:''}
 ${groups?'<div class="compare">'+groups+'</div>':''}<div class="actions">${act('dismiss','只校验','','','secondary')}${act('applyRestore','确认恢复','restore','','primary')}</div>`);
 const update=()=>{
  let count=d.added+selectedChanges().length;const apply=$('[data-do=applyRestore]');
  const fixing=$('#repairFiles')&&$('#repairFiles').checked;
  const options=$('#restorePreferences')&&$('#restorePreferences').checked;
  apply.disabled=!count&&!d.packs&&!fixing&&!options;
  apply.textContent=fixing?(count||d.packs||options?'确认恢复与修复':'修复 '+d.repairs+' 份'):
   options?(count||d.packs?'确认恢复与偏好':'恢复个人偏好'):count?'恢复 '+count+' 份':d.packs?'恢复材料包':'无可恢复项';
 };
 for(const box of ['#repairFiles','#restorePreferences'])if($(box))$(box).onchange=update;
 overlay.querySelectorAll('.conflict').forEach(g=>{
  const all=g.querySelector('.every'),fields=Array.from(g.querySelectorAll('.one'));all.disabled=!fields.length;
  all.onchange=()=>{fields.forEach(f=>f.checked=all.checked);update();};
  fields.forEach(f=>f.onchange=()=>{all.checked=fields.every(x=>x.checked);all.indeterminate=!all.checked&&fields.some(x=>x.checked);update();});
 });update();
}
function selectedChanges(){
 return Array.from(overlay.querySelectorAll('.conflict')).map(g=>({id:g.dataset.id,pick:Array.from(g.querySelectorAll('.one:checked')).map(f=>f.value)})).filter(c=>c.pick.length);
}
function preflight(ids){
 const seen=new Set(),risks=[];
 for(const id of ids){
  let x=byId(id),hints=[];
  if(x.damaged)hints.push('文件异常，请先检查本机文件');
  if(x.expires&&remaining(x)<0)hints.push('已过期');
  if(!x.checkedVersion&&(x.extras||[]).some(a=>a.revision))hints.push('有续证文件，当前使用'+(x.versionLabel||'初始原件'));
  if(x.sameFile&&seen.has(x.sameFile))hints.push('与前面的原件重复');
  if(x.sameFile)seen.add(x.sameFile);
  if(!x.date||!x.issuer)hints.push('缺'+list([!x.date?'日期':'',!x.issuer?'单位':''],'和'));
  if(x.quality)hints.push('请检查清晰度与纸张边缘');
  if(x.writing)hints.push('使用上次正式保存的内容');
  if(/1[3-9]\d{9}|\d{16,}[xX]?|身份证|住址/.test([x.name,x.issuer,x.title,x.project,x.category,x.subtype].join(' ')))hints.push('文字可能含个人信息');
  if(hints.length)risks.push([x.name,hints]);
 }
 const need=risks.some(r=>r[1].some(msg=>/已过期|续证文件|重复|个人信息|文件异常/.test(msg)));
 return risks.length?`<details class="preflight" ${need?'open':''}><summary>提交前检查 · ${risks.length} 份需要核对</summary>
 ${risks.map(([name,h])=>`<div><b>${esc(name)}</b><small>${esc(h.join('，'))}</small></div>`).join('')}
 </details>${need?'<label class="check"><input id="acknowledge" type="checkbox">已核对上述材料，仍要导出</label>':''}`:'<p class="safecheck">材料检查已完成，仍请核对原图和个人信息。</p>';
}
const themes=[['wine','经典荣誉','#92293e','#bd8c49'],['navy','学院典藏','#1b405d','#c99748'],['jade','清新校园','#23645a','#9ab893'],['simple','极简白','#3f4d59','#c5ced6'],['dark','深色模式','#292931','#dfad72'],['system','跟随系统','#756f73','#333844']];
function applyTheme(){
 const t=prefs.theme||'wine',dark=nativeDark===null?window.matchMedia('(prefers-color-scheme: dark)').matches:nativeDark;
 document.documentElement.dataset.theme=t==='system'?(dark?'dark':'wine'):t;
 document.documentElement.dataset.frame=prefs.frame||'gold';
 document.documentElement.dataset.wall=prefs.wall||'linen';
}
const scheme=window.matchMedia('(prefers-color-scheme: dark)');
if(scheme.addEventListener)scheme.addEventListener('change',applyTheme);else scheme.addListener(applyTheme);
function savePrefs(changes){
 prefs=Object.assign({},prefs,changes);applyTheme();dismiss();direct('prefs',prefs);
}
function appearance(){
 const swatches=(arr,key,def)=>arr.map(([id,title,a,b])=>`<label class="swatch"><input type="radio" name="${key}" value="${id}" ${(prefs[key]||def)===id?'checked':''}><span><i style="background:linear-gradient(130deg,${a} 65%,${b} 65%)"></i>${title}</span></label>`).join('');
 sheet('主题与荣誉墙',`<h3 class="prefTitle">配色<span id="activeTheme" role="status"></span></h3><div class="palette">${swatches(themes,'theme','wine')}</div>
 <h3 class="prefTitle">相框</h3><div class="palette">${swatches([['gold','鎏金','#9b6029','#e7c284'],['walnut','胡桃木','#623925','#915c3d'],['white','象牙白','#eee9dc','#fffefb']],'frame','gold')}</div>
 <h3 class="prefTitle">墙面</h3><div class="palette">${swatches([['linen','暖米','#f1e2ce','#d6bc9e'],['sage','浅绿','#dfebe0','#8da695'],['ink','墨蓝','#203444','#476375']],'wall','linen')}</div>
 <label class="check"><input type="checkbox" id="homeWall" ${prefs.hideWall?'':'checked'}>首页显示荣誉墙入口</label>
 <label class="check"><input type="checkbox" id="homePacks" ${prefs.hidePacks?'':'checked'}>首页显示材料包入口</label>
 <label class="field">常用水印<small>导出时可以修改或清空</small><input type="text" maxlength="40" id="markTemplate" placeholder="例如 仅供申请审核使用" value="${esc(prefs.watermark||'')}"></label>
 <div class="spaced">${act('saveLook','应用外观','check','','primary')}</div>`);
 const showChoice=()=>{
  const picked=overlay.querySelector('input[name=theme]:checked');
  if(picked)$('#activeTheme').textContent='当前选择 · '+picked.nextElementSibling.textContent;
 };
 for(const input of overlay.querySelectorAll('input[name=theme]'))input.onchange=showChoice;
 showChoice();
}
const wallAll=()=>active().filter(x=>x.kind==='award'&&!nonPublic(x));
function wallButton(){
 const n=wallAll().length;if(!n)return '';
 return `<button class="packentry wallentry" data-do="wall"><i>${icon('award',22)}</i><span><b>荣誉墙</b><small>${n} 张奖状</small></span>${icon('right',17)}</button>`;
}
function wallRows(){
 return wallAll().filter(x=>!wallYear||(x.date||'').slice(0,4)===wallYear).sort((a,b)=>Number(!!b.pinned)-Number(!!a.pinned)||(b.date||'').localeCompare(a.date||'')||b.created-a.created);
}
function wall(scroll=0){
 const all=wallAll(),years=unique(all.map(x=>(x.date||'').slice(0,4))).sort().reverse();
 if(!years.includes(wallYear))wallYear='';
 const group=wallRows(),pin=group.filter(x=>x.pinned).length,levels=unique(group.map(x=>x.level));
 const head=bar('荣誉墙',act('appearance','外观','settings'));
 const pills=`<nav class="filters wallYears">${[''].concat(years).map(y=>act('wallYear',y?y+' 年':'全部年份','',y,'chip '+(wallYear===y?'active':''))).join('')}</nav>`;
 const summary=levels.map(k=>[k,group.filter(x=>x.level===k).length]).sort((a,b)=>b[1]-a[1]).slice(0,3);
 const wallBody=group.map(x=>`<article><button class="displayAward" data-do="detail" data-key="${x.id}">
 <div class="borderArt"><div class="pic">${thumb(x)}</div></div>
 <div class="caption"><b>${esc(x.name)}</b><small>${esc(list([x.date,x.level,x.prize&&!x.name.includes(x.prize)?x.prize:'']))}</small></div></button>
 <button class="pin ${x.pinned?'set':''}" data-do="pin" data-key="${x.id}" aria-label="${x.pinned?'取消置顶':'置顶到荣誉墙'}">${icon('pin',16,x.pinned?'currentColor':'none')}</button></article>`).join('');
 next('wall',head+`<section class="showcase"><div class="showTop">${pills}
 <div class="yearbook"><div><small>${wallYear?'年 度 回 顾':'我 的 荣 誉'}</small><h2>${wallYear?wallYear+' 年':'一路走来'} · ${group.length} 项</h2><p>${esc(summary.length?summary.map(x=>x[0]+' '+x[1]+' 项').join('　'):pin?'已置顶 '+pin+' 项':'点图钉可置顶奖项')}</p></div>${medal(true)}</div>
 <div class="wallTools"><div>${[['wall','相框'],['gallery','画廊'],['list','列表']].map(([key,title])=>act('wallMode',title,'',key,wallView===key?'selected':'')).join('')}</div>${act('posterSetup','生成长图','save')}</div>
 </div><div class="exhibit ${wallView}">${wallBody||'<div class="noresult">收录并校对奖状后，即可在这里展示。</div>'}</div></section>`,scroll);
}
function leaveWall(){if(wallFrom==='stats')stats();else home();}
function posterSetup(){
 const count=wallRows().length;
 const pages=Array.from({length:Math.ceil(count/24)},(_,i)=>`<option value="${i}">第 ${24*i+1} – ${Math.min(count,(i+1)*24)} 项</option>`).join('');
 if(!count)return toast('请先收录并校对奖状');
 sheet('制作荣誉长图',`<p>当前包含 ${count} 项，按照荣誉墙顺序排版。默认展示名称、级别和日期，请确认标题中没有个人信息。</p>
 <label class="field" ${count<=24?'hidden':''}>范围<select id="posterRange">${pages}</select></label>
 <label class="check"><input type="checkbox" id="posterPhotos">附上奖状照片</label>
 <div class="warning" id="posterWarning" hidden>图片可能包含姓名、编号或其他个人信息，长图不会自动遮挡。请确认后再分享。</div>
 <div class="spaced">${act('makePoster','预览长图','image','','primary')}</div>`);
 $('#posterPhotos').onchange=e=>$('#posterWarning').hidden=!e.target.checked;
}
function imageFor(x){
 return new Promise((resolve,reject)=>{
  const img=new Image();img.onload=()=>resolve(img);img.onerror=()=>reject(Error('无法读取图片'));
  img.src='thumb/'+(x.displayId||x.id)+(x.fix?'?fix='+x.fix:'');
 });
}
async function makePoster(){
 const slot=Number(fieldValue('posterRange')),photos=$('#posterPhotos').checked;
 const selectedRows=wallRows().slice(slot*24,slot*24+24);if(!selectedRows.length)return;
 wait('正在排版荣誉长图…');
 try{
  const canvas=document.createElement('canvas'),ctx=canvas.getContext('2d');
  const n=selectedRows.length,step=photos?526:310,top=354;
  const height=top+Math.ceil(n/2)*step+112;
  canvas.width=1080;canvas.height=height;
  const bg=({linen:'#f4e7d4',sage:'#e2ece1',ink:'#243745'})[prefs.wall]||'#f4e7d4';
  const frame=({gold:'#b48a45',walnut:'#71462d',white:'#e0d7c6'})[prefs.frame]||'#b48a45';
  const theme=themes.find(x=>x[0]===document.documentElement.dataset.theme)||themes[0],color=theme[2];
  const text=(str,x,y,size,ink,align='left',bold=false)=>{
   ctx.font=(bold?'bold ':'')+size+'px sans-serif';ctx.fillStyle=ink;ctx.textAlign=align;ctx.fillText(str,x,y);
  };
  const line=(x,y,u,v,c,w=2)=>{ctx.strokeStyle=c;ctx.lineWidth=w;ctx.beginPath();ctx.moveTo(x,y);ctx.lineTo(u,v);ctx.stroke();};
  const fit=(str,limit,size)=>{
   ctx.font='bold '+size+'px sans-serif';let chars=Array.from(str),end='';
   while(chars.length&&ctx.measureText(chars.join('')+end).width>limit){chars.pop();end='…';}
   return chars.join('')+end;
  };
  ctx.fillStyle=bg;ctx.fillRect(0,0,1080,height);
  ctx.fillStyle=color;ctx.fillRect(0,0,1080,304);
  ctx.strokeStyle='#d6ac72';ctx.lineWidth=2;ctx.strokeRect(22,22,1036,260);
  text('荣  誉  册',70,91,30,'#eed09b','left',true);
  text(wallYear?wallYear+' 年度荣誉回顾':'我的荣誉墙',68,187,66,'#fff7e6','left',true);
  text('共 '+n+' 项'+(wallRows().length>24?'    第 '+(slot+1)+' 辑':''),70,245,30,'#f1d8ac');
  ctx.save();ctx.translate(911,148);ctx.fillStyle='#e2b667';ctx.beginPath();
  for(let i=0;i<40;i++){const r=i%2?87:96;ctx.lineTo(Math.cos(i*Math.PI/20)*r,Math.sin(i*Math.PI/20)*r);}
  ctx.closePath();ctx.fill();ctx.fillStyle=color;ctx.beginPath();ctx.arc(0,0,72,0,Math.PI*2);ctx.fill();text('★',0,31,86,'#f9d58c','center');ctx.restore();
  for(let i=0;i<n;i++){
   const x=selectedRows[i],l=i%2?554:54,y=top+Math.floor(i/2)*step,mid=l+236;
   ctx.fillStyle='#fffdf7';ctx.fillRect(l,y,472,step-30);ctx.lineWidth=6;ctx.strokeStyle=frame;ctx.strokeRect(l,y,472,step-30);
   ctx.strokeStyle='#dbc296';ctx.lineWidth=1;ctx.strokeRect(l+12,y+12,448,step-54);
   if(photos){
    const img=await imageFor(x);const rotated=(x.turn||0)%2;
    const ratio=Math.min(410/(rotated?img.height:img.width),277/(rotated?img.width:img.height));
    ctx.save();ctx.translate(mid,y+167);ctx.rotate((x.turn||0)*Math.PI/2);ctx.scale(ratio,ratio);ctx.drawImage(img,-img.width/2,-img.height/2);ctx.restore();
   }else{
    line(l+62,y+59,mid-52,y+59,frame);line(mid+52,y+59,l+410,y+59,frame);text('★',mid,y+74,43,frame,'center');
   }
   const a=photos?348:125;
   const first=fit(x.name,412,30);
   const part=first.endsWith('…')?first.slice(0,-1):first;
   text(part,mid,y+a,30,color,'center',true);
   if(part!==x.name)text(fit(x.name.slice(part.length),412,30),mid,y+a+42,30,color,'center',true);
   text(fit(list([x.level,x.date]),414,25),mid,y+a+98,25,'#795e49','center');
  }
  text('荣  誉  册   /   '+(wallYear||'成长记录'),540,height-50,27,bg==='#243745'?'#ffe0a9':'#795e49','center');
  posterJpg=canvas.toDataURL('image/jpeg',.91);
  if(!posterJpg.startsWith('data:image/jpeg;base64,'))throw Error('无法创建长图');
  posterIds=selectedRows.map(x=>x.id);
  sheet('长图预览',`<div class="posterScroll"><img src="${posterJpg}" alt="荣誉长图预览"></div><p>请向下滚动核对全部内容。过长的名称会省略。</p>
  <div class="actions">${act('posterSetup','重新设置','','','secondary')}${act('savePoster','保存长图','save','','primary')}</div>`);
 }catch(e){toast('长图生成失败，请检查图片或改用纯文字');}
 finally{busy.hidden=true;}
}
paths.pin='<path d="m13 3 8 8-2 1-2 1-3 6-4-4-6 6 6-6-5-5 6-3z"/>';
function lifeEvent(event,data){
 if(event==='systemTheme'){nativeDark=data;applyTheme();return true;}
 if(event==='prefs'){
  prefs=data.preferences||data;health=data.health||health;applyTheme();
  if(page==='home')home(window.scrollY);
  else if(page==='me'&&overlay.hidden)me();
  toast('设置已保存');return true;
 }
 if(event==='pinned'||event==='tagged'||event==='untagged'){
  busy.hidden=true;items=data.items;health=data.health||health;
  if(event==='pinned'){if(page==='wall')wall(window.scrollY);else detail(selected,true);}
  else{chosen.clear();choosing=false;library(window.scrollY);}
  if(event==='tagged'){
   sheet('标签已更新',`<p>可以立即撤销，档案的原有标签会恢复。</p><div class="actions">${act('undoTag','撤销','restore','','secondary')}${act('dismiss','完成','check','','primary')}</div>`);
  }else toast(data.message);return true;
 }
 if(event==='audit'){
  busy.hidden=true;
  if(data.items)items=data.items;
  health.damaged=data.damaged||0;
  if(page==='home')home(window.scrollY);else if(page==='me')me();
  const ids=unique(data.bad);
  const count=data.copied?'已从相同副本补回 '+data.copied+' 个原件。':data.rebuilt?'已重建 '+data.rebuilt+' 张缩略图。':'';
  sheet('本机文件检查',`<p>本机档案占用 ${((data.storage||0)/1048576).toFixed(1)} MB。已检查 ${data.checked} 个文件及相应缩略图。${count}${ids.length?'以下档案有文件缺失或未通过校验。请保留原备份，不要卸载或清除数据。':'未发现读取或校验错误。仍请定期导出备份。'}</p>`+
  ids.map(id=>`<p>${esc(byId(id)?displayName(byId(id)):'档案不可用')}</p>`).join('')+
  (data.copies?option('localRepair','restore','用本机副本修复 '+data.copies+' 个原件','匹配文件内容和大小，保留两边的档案信息'):'')+
  (data.repairable?option('rebuild','image','重建 '+data.repairable+' 张缩略图','从校验通过的本机原件重新生成'):'')+
  (ids.length?option('repairMenu','restore','选择备份检查和修复','先核对文件，确认后才会写入'):'')+
  '<div class="spaced">'+act('dismiss','知道了','','','secondary')+'</div>');
  return true;
 }
 return false;
}
function lifeAction(a,k,id){
 switch(a){
 case 'enrollment':enrollment();break;
 case 'saveYears':saveYears();break;
 case 'recompute':suggestTerm(true);break;
 case 'appearance':appearance();break;
 case 'saveLook':{
  const choice=key=>overlay.querySelector('input[name="'+key+'"]:checked').value;
  savePrefs({theme:choice('theme'),frame:choice('frame'),wall:choice('wall'),hidePacks:!$('#homePacks').checked,hideWall:!$('#homeWall').checked,watermark:fieldValue('markTemplate')});break;
 }
 case 'wall':wallFrom=page;wallYear='';wall();break;
 case 'wallYear':wallYear=k;wall();break;
 case 'wallMode':wallView=k;wall();break;
 case 'posterSetup':posterSetup();break;
 case 'makePoster':makePoster();break;
 case 'savePoster':{
  const data={ids:posterIds,jpg:posterJpg.split(',')[1]};dismiss();send('poster',data);break;
 }
 case 'pin':send('pin',{id:k},'更新置顶…');break;
 case 'versions':versions();break;
 case 'version':versionEditor(k);break;
 case 'activate':{
  const data={id,file:k,date:fieldValue('vDate'),expires:fieldValue('vExpires'),number:fieldValue('vNumber'),indefinite:$('#vLong').checked,remind:parseInt(fieldValue('vRemind'))||0};
  if(!validDates(data))return true;
  dismiss();send('activate',data,'切换当前版本…');break;
 }
 case 'undoTag':dismiss();send('undoTag',{},'正在撤销…');break;
 case 'bulkTag':
  if(!chosen.size){toast('请先选择档案');break;}
  sheet('批量修改标签',`<p>将替换选中的 ${chosen.size} 份档案的标签，包括其他筛选条件下勾选的档案。</p><ol class="tagtargets">${Array.from(chosen).map(key=>`<li>${esc(displayName(byId(key)))}</li>`).join('')}</ol>`+combo('category','新标签',presets.concat(items.filter(x=>!nonPublic(x)).map(x=>x.category)),'')+'<div class="spaced">'+act('tagAll','确认修改','check','','primary')+'</div>');break;
 case 'tagAll':{
  const category=fieldValue('category');if(!category){toast('请输入标签');break;}
  dismiss();send('tag',{ids:Array.from(chosen),category},'正在保存标签…');break;
 }
 case 'localRepair':sheet('从本机副本修复？','<p>将用内容完全匹配的本机文件补回损坏或缺失的原件。会重新校验文件，保留两份档案、备注和附件，不使用回收站中的文件。</p><div class="actions">'+act('dismiss','取消','','','secondary')+act('confirmLocalRepair','确认修复','check','','primary')+'</div>');break;
 case 'confirmLocalRepair':dismiss();send('audit',{localRepair:true},'正在核对并修复原件…');break;
 case 'repairMenu':dismiss();send('restore');break;
 case 'rebuild':dismiss();send('audit',{rebuild:true},'正在重建缩略图…');break;
 case 'audit':send('audit',{},'正在检查本机原件与缩略图…');break;
 default:return false;
 }
 return true;
}
applyTheme();
if(window.MedalBook)window.MedalBook.post('ready','{}');
