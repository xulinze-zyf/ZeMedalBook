(function(){
 const status=parent.document.querySelector('#status');
 window.onerror=(m,u,l)=>{status.textContent='FAIL '+m+' line '+l;status.style.background='#a11';};
 const test=['校园书法比赛一等奖','全国计算机等级考试','个人证件样本','科学创意大赛','英语四级成绩单','本科毕业证书','校运动会接力赛冠军','绘画大赛优秀奖'].map((name,i)=>({id:String(i+1).padStart(32,'0'),name,kind:['award','career','id','award','career','school','award','award'][i],category:['艺术','科技','','科技','学习','','体育','艺术'][i],date:(2026-i%2)+'-05-10',level:['校级','','','省级','','','校级','市级'][i],prize:i===0?'一等奖':'',issuer:'校园活动组',star:[0,3,4].includes(i),note:'备注 '+i,ext:i===1?'pdf':'jpg',pages:i===1?2:1,bytes:357000,turn:0,created:50-i,subtype:i===2?'学生证':'',number:i===2?'TEST-12345678':'',holder:'林小禾',expires:i===2?new Date(Date.now()+21*86400000).toISOString().slice(0,10):''}));
 const get=s=>document.querySelector(s);
 function click(s){const t=get(s);if(!t)throw Error('Missing '+s);t.click();}
 function go(action,k){click('[data-do="'+action+'"]'+(k?'[data-key="'+k+'"]':''));}
 let count=0;
 function ok(a,label){if(!a)throw Error(label);count++;}
 let data=location.search==='?empty'?[]:test;
 const state=()=>({items:JSON.parse(JSON.stringify(data)),locked:true,notices:true});
 window.MedalBook={post:function(action,details){
  const d=JSON.parse(details);
  if(action==='ready'){
   receive('init',state());
   if(location.search==='?album'){
    ok(document.querySelectorAll('.card').length===6,'recent');
    go('library');ok(document.querySelectorAll('.card').length===8,'all');
    go('filter','star');ok(document.querySelectorAll('.card').length===3,'star filter');
    go('filter','cert');ok(document.querySelectorAll('.card').length===3,'certificate filter');
    go('filter','id');ok(!get('.card img')&&!get('.card').textContent.includes('1234'),'privacy in lists');
    go('detail');ok(!get('.preview img')&&!get('#serial').textContent.includes('TEST'),'mask default');go('number');ok(get('#serial').textContent==='TEST-12345678','reveal');go('back');
    go('filter','all');const q=get('#query');q.value='创意';q.dispatchEvent(new Event('input'));ok(document.querySelectorAll('.card').length===1,'search');
    go('clearQ');go('filters');get('#q-year').value='2025';go('applyFilters');ok(document.querySelectorAll('.card').length===4,'year');
    window.goBack();go('star');ok(get('.card .star').getAttribute('aria-label')==='收藏','star toggle');go('star');
    click('.card:nth-child(2) .open-card');go('zoom');go('next');ok(get('#counter').textContent==='2 / 2','pdf');window.goBack();
    go('edit');go('rotate');ok(get('.editpic img').style.transform==='rotate(90deg)','rotate');window.goBack();go('discard');
    ok(!!get('.info-title'),'discard');window.goBack();go('choose');go('selectAll');ok(document.querySelectorAll('.chosen').length===7,'excluded private docs');
    go('material');ok(!get('#includeNumber').checked&&!get('#includeHolder').checked&&get('#includeImageBox').hidden,'Word fields');
    get('#mode').value='proof';get('#mode').onchange();get('#includeImage').click();ok(!get('#imageWarning').hidden,'image warning');window.goBack();go('choose');
    go('stats');ok(document.querySelectorAll('.timeline button').length===7,'timeline');
    go('me');go('backupMenu');ok(!!get('[data-do=restore]'),'backup');window.goBack();
    go('add');ok(!!get('[data-do=pick]'),'import');window.goBack();go('home');
    go('add');go('pick');ok(get('#name').value==='校园科技节一等奖','ocr');go('save');ok(data.length===9,'save');data.shift();receive('init',state());
    if(!status.textContent.startsWith('FAIL'))status.textContent='界面交互测试通过 · '+count+' 项';
   }
   if(location.search==='?edit'){go('library');go('filter','cert');}
  }
  if(action==='star'){const it=data.find(x=>x.id===d.id);it.star=!it.star;receive('star',state());}
  if(action==='photo'||action==='pick'){receive('draft',{id:'9',ext:'jpg',pages:1,kind:'award',name:'',turn:0,issuer:'',created:333});receive('scan',{id:'9',fields:{kind:'award',name:'校园科技节一等奖',prize:'一等奖',level:'校级',issuer:'校团委'},raw:'示例材料 校园科技节一等奖'});}
  if(action==='save'){let it=data.find(x=>x.id===d.id);if(!it){it=Object.assign({},test[0]);data.unshift(it);}Object.assign(it,d);receive('saved',state());}
  if(action==='discard')receive('cancel',null);
 }};
})();
