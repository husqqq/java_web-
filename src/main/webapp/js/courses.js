'use strict';
const API = new URL('api/',location.href).href;
const roles={STUDENT:'学生',TEACHER:'教师',ADMIN:'管理员'}, statuses={CONFIRMED:'已选',WAITING:'候补中',FAILED:'未成功',DROPPED:'已取消'};
const state={user:null,meta:{colleges:[],fields:[],teachers:[]},courses:[],mine:[],users:[],page:1,total:0,q:'',category:'',view:'',busy:false};
const $=s=>document.querySelector(s),esc=v=>String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const opt=(v,name,selected)=>`<option value="${esc(v)}" ${String(v)===String(selected)?'selected':''}>${esc(name)}</option>`;
const tag=(s,type='')=>`<span class="tag ${type}">${esc(s)}</span>`;
const majors=()=>state.meta.colleges.flatMap(c=>c.majors.map(m=>({...m,collegeName:c.name})));
function toast(message,error=false){const el=$('#toast');el.textContent=message;el.className='toast'+(error?' error':'');el.hidden=false;clearTimeout(toast.timer);toast.timer=setTimeout(()=>el.hidden=true,4500);}
// 前端只消费 JSON。GET 的参数在 URL 中；POST 的参数在表单请求体中。
async function api(servlet,action,params={},method='GET'){
 const data=new URLSearchParams({action,...params}),options={method,credentials:'include'};
 let url=API+servlet;if(method==='GET')url+='?'+data;else options.body=data;
 const res=await fetch(url,options);const body=await res.json();
 if(!body.ok){if(res.status===401)location.href='index.html?reason=session';throw new Error(body.message);}return body.data;
}
const post=(s,a,p)=>api(s,a,p,'POST');
let kickedOut=false;
async function checkSingleLogin(){
 if(kickedOut)return;
 try{
  const res=await fetch(API+'enrollments?action=me',{credentials:'include',cache:'no-store'});
  const body=await res.json();
  if(!body.ok&&res.status===401){
   kickedOut=true;
   toast(body.message||'你的账号已在其他地点登录，当前页面已被顶下线',true);
   setTimeout(()=>location.href='index.html?reason=session',1800);
  }
 }catch(_){/* 网络短暂中断时不误判顶号，下一次心跳继续检查。 */}
}
function modal(title,body){$('#modalTitle').textContent=title;$('#modalBody').innerHTML=body;$('#modal').showModal();}
function formFooter(){return '<p id="formError" class="form-error" role="alert"></p><div class="form-actions"><button type="button" data-action="close">取消</button><button type="submit" class="primary">保存</button></div>';}
function navigation(){
 const items=state.user.guest===true?[['courses','▦','课程广场'],['mine','▤','我的选课']]:state.user.role==='STUDENT'?[['available','▦','可选课程'],['courses','▦','课程广场'],['mine','▤','我的选课'],['timetable','▦','我的课表']]:state.user.role==='TEACHER'?[['courses','▦','课程管理']]:[['overview','◈','教学概览'],['courses','▦','课程管理'],['users','♧','账号管理'],['academic','▤','学院与专业'],['fields','⚙','课程字段']];
 const requested=location.hash.slice(1);state.view=items.some(x=>x[0]===requested)?requested:items[0][0];
 $('#nav').innerHTML=items.map(([id,icon,name])=>`<a href="#${id}" class="${state.view===id?'active':''}"><span>${icon}</span>${name}</a>`).join('');
 $('#crumb').textContent=items.find(x=>x[0]===state.view)[2];
}
function hero(title,description,extra=''){return `<div class="hero"><div><h1>${esc(title)}</h1><div class="muted">${esc(description)}</div></div>${extra}</div>`;}
function stats(items){return `<div class="stats">${items.map(([n,v])=>`<div class="stat"><span>${esc(n)}</span><b>${esc(v)}</b></div>`).join('')}</div>`;}
function active(courseId){return state.mine.find(e=>e.id===courseId&&['CONFIRMED','WAITING','PENDING'].includes(e.enrollmentStatus));}
function courseCard(c){
 const en=active(c.id),student=state.user.guest===true||state.user.role==='STUDENT';
 const fields=c.fields.map(f=>`${esc(f.name)}：${esc(f.value)}`).join(' · ');
 return `<article class="card"><div class="card-top">${tag(c.category==='GENERAL'?'通识课':'专业课',c.category==='GENERAL'?'green':'')}<span class="muted">${esc(c.grade?c.grade+' 级':'不限年级')}</span></div>
 <h3>${esc(c.name)}</h3><div class="tags">${c.nature?tag(c.nature==='REQUIRED'?'必修':'限选','gray'):''}${c.majorName?tag(c.majorName,'gray'):''}${c.status==='CLOSED'?tag('未开放','red'):''}</div>
 <div class="details"><span>授课教师 &nbsp; ${esc(c.teacherName)}</span><span>上课时间 &nbsp; ${esc(c.schedule)}</span><span>上课地点 &nbsp; ${esc(c.location||'待定')}</span>${fields?`<span>${fields}</span>`:''}</div>
 <div class="card-foot"><div class="capacity"><span>选课人数 <b>${c.enrolledCount}</b> / ${c.capacity}</span><span>${c.waitingCount?'候补 '+c.waitingCount+' 人':(c.capacity-c.enrolledCount)+' 个余位'}</span></div><div class="meter"><div style="width:${Math.min(100,c.enrolledCount/c.capacity*100)}%"></div></div>
 <div class="card-actions">${student?`${en?tag(en.enrollmentStatus==='PENDING'?'待登录合并':en.enrollmentStatus==='WAITING'?'候补第 '+en.position+' 位':'已选课程',en.enrollmentStatus==='WAITING'?'orange':en.enrollmentStatus==='PENDING'?'gray':'green'):'<span class="muted">选择你的学习方向</span>'}<button class="${en?'danger':'primary'} small" data-action="${en?'drop':'select'}" data-id="${esc(c.id)}">${en?(en.enrollmentStatus==='WAITING'?'取消候补':en.enrollmentStatus==='PENDING'?'移除待选':'退课'):(c.enrolledCount>=c.capacity?'加入候补':'选择课程')}</button>`:`<button class="small" data-action="roster" data-id="${esc(c.id)}">查看名单</button><div><button class="small" data-action="editCourse" data-id="${esc(c.id)}">编辑</button> <button class="small danger" data-action="deleteCourse" data-id="${esc(c.id)}">删除</button></div>`}</div></div></article>`;
}
async function renderAvailable(){
 const response=await fetch('./api/courses',{credentials:'same-origin',cache:'no-store'});
 const result=await response.json();
 if(response.status===401 && result.code==='UNAUTHORIZED'){
  location.replace('index.html?reason=session'); return;
 }
 if(response.status!==200 || result.code!=='SUCCESS')throw new Error(result.message||'课程查询失败');
 const main=$('#content');
 main.innerHTML=hero('可选课程','按课程编号查看有余位的课程。可在课程广场选课或加入候补。');
 if(!result.data.length){
  const empty=document.createElement('p'); empty.className='empty'; empty.textContent='暂无可选课程'; main.append(empty); return;
 }
 const box=document.createElement('section');box.className='box';box.style.overflowX='auto';
 const table=document.createElement('table');const header=table.createTHead().insertRow();
 for(const title of ['课程编号','课程名称','教师姓名','学分','课程容量','剩余名额']){
  const th=document.createElement('th');th.scope='col';th.textContent=title;header.append(th);
 }
 const body=table.createTBody();
 for(const course of result.data){
  const row=body.insertRow();
  for(const key of ['courseId','courseName','teacherName','credits','capacity','remaining'])row.insertCell().textContent=course[key];
 }
 box.append(table);main.append(box);
}
async function renderCourses(){
 const student=state.user.guest===true||state.user.role==='STUDENT';
 const [page,mine]=await Promise.all([api('academic','list',{q:state.q,category:state.category,page:state.page,size:9}),student?api('enrollments','mine'):Promise.resolve([])]);
 state.courses=page.items;state.total=page.total;state.mine=mine;
 const confirmed=mine.filter(e=>e.enrollmentStatus==='CONFIRMED').length,waiting=mine.filter(e=>e.enrollmentStatus==='WAITING').length;
 $('#content').innerHTML=hero(student?'探索你的新课程':'课程管理',student?'根据你的专业与年级，发现适合自己的课程。':'维护课程信息、上课安排与学生名单。',student?'':'<button class="primary" data-action="newCourse">＋ 发布课程</button>')+
 (student?stats([['可选课程',page.total],['已选课程',confirmed],['候补课程',waiting],['身份',state.user.role==='GUEST'?'访客':state.user.grade+' 级']]):'')+
 `<form id="searchForm" class="toolbar"><input name="q" aria-label="搜索课程" placeholder="搜索课程、教师或地点" value="${esc(state.q)}"><select name="category" aria-label="课程类型">${opt('','全部类型',state.category)}${opt('MAJOR','专业课',state.category)}${opt('GENERAL','通识课',state.category)}</select><button type="submit">搜索</button><span class="spacer"></span><span class="muted">共 ${page.total} 门课程</span><button type="button" data-action="refresh">刷新</button></form>`+
 `<div class="grid">${page.items.map(courseCard).join('')||'<div class="empty">没有找到符合条件的课程</div>'}</div>`+
 `<div class="pagination"><button class="small" data-action="prev" ${state.page<=1?'disabled':''}>上一页</button>第 ${state.page} / ${Math.max(1,Math.ceil(page.total/9))} 页<button class="small" data-action="next" ${state.page*9>=page.total?'disabled':''}>下一页</button></div>`;
}
async function renderMine(timetable=false){
 state.mine=await api('enrollments','mine');const confirmed=state.mine.filter(e=>e.enrollmentStatus==='CONFIRMED'),waiting=state.mine.filter(e=>e.enrollmentStatus==='WAITING');
 let html=hero(timetable?'我的课表':'我的选课',timetable?'每周课程安排，只展示已选成功的课程。':'管理已选课程，关注候补顺位与最新结果。','<button data-action="refresh">刷新状态</button>')+stats([['已选课程',confirmed.length],['候补课程',waiting.length],['每周课时',confirmed.reduce((sum,c)=>sum+(c.dayOfWeek?c.endPeriod-c.startPeriod+1:0),0)],['专业',state.user.majorName]]);
 if(timetable){
  html+='<div class="box"><table class="week"><thead><tr><th>节次</th>'+['一','二','三','四','五','六','日'].map(d=>`<th>周${d}</th>`).join('')+'</tr></thead><tbody>';
  for(let p=1;p<=12;p++){html+=`<tr><th>第 ${p} 节</th>`;for(let d=1;d<=7;d++)html+='<td>'+confirmed.filter(c=>c.dayOfWeek===d&&c.startPeriod<=p&&c.endPeriod>=p).map(c=>`<div class="lesson">${esc(c.name)}<small>${esc(c.location)} · ${esc(c.teacherName)}</small></div>`).join('')+'</td>';html+='</tr>';}
  html+='</tbody></table></div>';
  const tbd=confirmed.filter(c=>!c.dayOfWeek);if(tbd.length)html+=`<div class="notice">时间待定：${tbd.map(c=>esc(c.name)).join('、')}</div>`;
 }else{
  html+='<div class="grid">'+[...confirmed,...waiting].map(courseCard).join('')+(!confirmed.length&&!waiting.length?'<div class="empty">还没有课程，前往课程广场开始选课吧。</div>':'')+'</div>';
  const recent=state.mine.filter(e=>!['CONFIRMED','WAITING'].includes(e.enrollmentStatus));
  if(recent.length)html+='<div class="box" style="margin-top:24px"><h2>最近动态</h2>'+recent.slice(0,20).map(e=>`<div class="history">${tag(statuses[e.enrollmentStatus],e.enrollmentStatus==='FAILED'?'red':'gray')} &nbsp; ${esc(e.name)} · ${esc(e.message)} <span class="muted">${esc(e.createdAt.replace('T',' '))}</span></div>`).join('')+'</div>';
 }
 $('#content').innerHTML=html;
}
async function renderOverview(){
 const s=await api('academic','stats');$('#content').innerHTML=hero('教学概览','你好，管理员。这里是当前教学与选课情况。')+stats([['学生人数',s.studentCount],['教师人数',s.teacherCount],['课程总数',s.courseCount],['成功选课',s.confirmedCount]])+
 `<div class="box"><h2>教学工作台</h2><p class="muted">候补中的选课共 ${s.waitingCount} 条。退课、扩容或重新开放课程后，系统按候补顺序自动递补。</p><div class="toolbar"><button data-action="goCourses">管理课程</button><button data-action="newUser">＋ 创建账号</button></div></div>`;
}
async function renderUsers(){
 state.users=await api('enrollments','users');$('#content').innerHTML=hero('账号管理','为学生和教师创建校园账号。','<button class="primary" data-action="newUser">＋ 创建账号</button>')+
 `<div class="box"><table><thead><tr><th>用户名</th><th>姓名</th><th>角色</th><th>学院 / 专业</th><th>年级</th></tr></thead><tbody>${state.users.map(u=>`<tr><td>${esc(u.username)}</td><td>${esc(u.realName)}</td><td>${tag(roles[u.role])}</td><td>${esc(u.majorName||state.meta.colleges.find(c=>c.id===u.collegeId)?.name||'—')}</td><td>${u.grade||'—'}</td></tr>`).join('')}</tbody></table></div>`;
}
function renderAcademic(){
 $('#content').innerHTML=hero('学院与专业','维护组织结构；已被使用的学院和专业不能删除。','<button class="primary" data-action="newCollege">＋ 新增学院</button>')+
 state.meta.colleges.map(c=>`<section class="box"><div class="hero"><h2 style="margin:0">${esc(c.name)}</h2><div class="table-actions"><button class="small" data-action="editCollege" data-id="${esc(c.id)}">编辑学院</button><button class="small" data-action="newMajor" data-id="${esc(c.id)}">＋ 新增专业</button><button class="small danger" data-action="deleteCollege" data-id="${esc(c.id)}">删除学院</button></div></div><table><tbody>${c.majors.map(m=>`<tr><td>${esc(m.name)}</td><td><div class="table-actions"><button class="small" data-action="editMajor" data-id="${esc(m.id)}">编辑</button><button class="small danger" data-action="deleteMajor" data-id="${esc(m.id)}">删除</button></div></td></tr>`).join('')||'<tr><td class="muted">暂无专业</td></tr>'}</tbody></table></section>`).join('');
}
function renderFields(){
 $('#content').innerHTML=hero('课程字段','为通识课设置文本或选择字段，专业课使用固定的专业与课程性质。','<button class="primary" data-action="newField">＋ 新增字段</button>')+
 `<div class="box"><table><thead><tr><th>字段名称</th><th>类型</th><th>必填</th><th>可选值</th><th>操作</th></tr></thead><tbody>${state.meta.fields.map(f=>`<tr><td>${esc(f.name)}</td><td>${f.fieldType==='TEXT'?'文本':'选择'}</td><td>${f.required?'是':'否'}</td><td class="wrap">${esc(f.options.join('、')||'—')}</td><td><div class="table-actions"><button class="small" data-action="editField" data-id="${esc(f.id)}">编辑</button><button class="small danger" data-action="deleteField" data-id="${esc(f.id)}">删除</button></div></td></tr>`).join('')}</tbody></table></div>`;
}
let renderToken=0;
async function render(){
 const token=++renderToken;navigation();
 try{state.meta=await api('academic','meta');if(token!==renderToken)return;
  if(state.view==='available')await renderAvailable();else if(state.view==='courses')await renderCourses();else if(state.view==='mine'||state.view==='timetable')await renderMine(state.view==='timetable');
  else if(state.view==='overview')await renderOverview();else if(state.view==='users')await renderUsers();else if(state.view==='academic')renderAcademic();else renderFields();
 }catch(e){toast(e.message,true);}
}
function courseForm(id){
 const c=state.courses.find(c=>c.id===id)||{category:'GENERAL',capacity:40,status:'OPEN',fields:[]};
 const admin=state.user.role==='ADMIN',teachers=state.meta.teachers;
 modal(id?'编辑课程':'发布课程',`<form id="courseForm"><input type="hidden" name="id" value="${esc(id||'')}"><div class="form-grid">
 <label class="wide">课程名称 *<input name="name" required maxlength="128" value="${esc(c.name)}"></label>
 ${admin?`<label>授课教师 *<select name="teacherId" required>${teachers.map(t=>opt(t.id,t.realName,c.teacherId)).join('')}</select></label>`:''}
 <label>课程类型 *<select name="category">${opt('GENERAL','通识课',c.category)}${opt('MAJOR','专业课',c.category)}</select></label>
 <label>学分 *<input type="number" min="0" max="30" name="credits" required value="${c.credits??3}"></label>
 <label>选课容量 *<input type="number" min="1" max="5000" name="capacity" required value="${c.capacity}"></label>
 <label>开放状态<select name="status">${opt('OPEN','开放选课',c.status)}${opt('CLOSED','暂停选课',c.status)}</select></label>
 <label>限定年级<input type="number" min="2000" max="2100" name="grade" placeholder="留空表示不限" value="${c.grade||''}"></label>
 <label>上课地点<input name="location" maxlength="64" value="${esc(c.location)}"></label>
 <label>上课星期<select name="dayOfWeek">${opt('','时间待定',c.dayOfWeek||'')}${['一','二','三','四','五','六','日'].map((d,i)=>opt(i+1,'周'+d,c.dayOfWeek)).join('')}</select></label>
 <label>开始节次<select name="startPeriod">${opt('','未安排',c.startPeriod||'')}${Array.from({length:12},(_,i)=>opt(i+1,'第 '+(i+1)+' 节',c.startPeriod)).join('')}</select></label>
 <label>结束节次<select name="endPeriod">${opt('','未安排',c.endPeriod||'')}${Array.from({length:12},(_,i)=>opt(i+1,'第 '+(i+1)+' 节',c.endPeriod)).join('')}</select></label>
 <label data-major>所属专业 *<select name="majorId">${majors().map(m=>opt(m.id,m.collegeName+' / '+m.name,c.majorId)).join('')}</select></label>
 <label data-major>课程性质 *<select name="nature">${opt('REQUIRED','必修',c.nature)}${opt('ELECTIVE_REQUIRED','限选',c.nature)}</select></label>
 ${state.meta.fields.map(f=>{const value=c.fields.find(x=>x.fieldId===f.id)?.value||'';return `<label data-general>${esc(f.name)}${f.required?' *':''}${f.fieldType==='SELECT'?`<select name="field_${esc(f.id)}" ${f.required?'required':''}>${opt('','请选择',value)}${f.options.map(v=>opt(v,v,value)).join('')}</select>`:`<input name="field_${esc(f.id)}" maxlength="500" ${f.required?'required':''} value="${esc(value)}">`}</label>`;}).join('')}
 </div><div class="muted" style="margin-top:18px">修改专业或年级会取消不再符合范围的选课；已有学生时，时间调整需通过冲突检查。</div>${formFooter()}</form>`);
 function update(){const major=$('#courseForm [name=category]').value==='MAJOR';$('#courseForm').querySelectorAll('[data-major],[data-general]').forEach(l=>{const show=l.hasAttribute('data-major')?major:!major;l.hidden=!show;l.querySelectorAll('input,select').forEach(el=>el.disabled=!show);});}
 $('#courseForm [name=category]').onchange=update;update();
}
function userForm(){
 modal('创建账号',`<form id="userForm"><div class="form-grid"><label>用户名 *<input name="username" required minlength="3" maxlength="32" pattern="[A-Za-z0-9_]{3,32}" autocomplete="off"></label><label>姓名 *<input name="realName" required maxlength="64"></label><label>初始密码 *<input name="password" type="password" required minlength="6" maxlength="64" autocomplete="new-password"></label><label>账号角色<select name="role">${opt('STUDENT','学生','STUDENT')}${opt('TEACHER','教师','STUDENT')}</select></label><label data-student>年级 *<input name="grade" type="number" required min="2000" max="2100" value="2024"></label><label data-student>专业 *<select name="majorId" required>${majors().map(m=>opt(m.id,m.collegeName+' / '+m.name)).join('')}</select></label><label data-teacher>学院 *<select name="collegeId" required>${state.meta.colleges.map(c=>opt(c.id,c.name)).join('')}</select></label></div>${formFooter()}</form>`);
 function update(){const student=$('#userForm [name=role]').value==='STUDENT';$('#userForm').querySelectorAll('[data-student],[data-teacher]').forEach(l=>{const show=l.hasAttribute('data-student')?student:!student;l.hidden=!show;l.querySelectorAll('input,select').forEach(el=>el.disabled=!show);});}
 $('#userForm [name=role]').onchange=update;update();
}
function academicForm(type,id,collegeId){
 const college=state.meta.colleges.find(c=>c.id===id),major=majors().find(m=>m.id===id),old=type==='college'?college:major;
 modal((id?'编辑':'新增')+(type==='college'?'学院':'专业'),`<form id="academicForm"><input type="hidden" name="action" value="${type}Save"><input type="hidden" name="id" value="${esc(id||'')}"><div class="form-grid"><label class="wide">名称 *<input name="name" required maxlength="64" value="${esc(old?.name||'')}"></label>${type==='major'?`<label class="wide">所属学院<select name="collegeId">${state.meta.colleges.map(c=>opt(c.id,c.name,old?.collegeId||collegeId)).join('')}</select></label>`:''}</div>${formFooter()}</form>`);
}
function fieldForm(id){
 const f=state.meta.fields.find(f=>f.id===id)||{fieldType:'TEXT',options:[]};
 modal(id?'编辑课程字段':'新增课程字段',`<form id="fieldForm"><input type="hidden" name="id" value="${esc(id||'')}"><div class="form-grid"><label class="wide">字段名称 *<input name="name" required maxlength="64" value="${esc(f.name)}"></label><label>字段类型<select name="fieldType">${opt('TEXT','文本',f.fieldType)}${opt('SELECT','选择',f.fieldType)}</select></label><label>是否必填<select name="required">${opt('false','否',!!f.required)}${opt('true','是',!!f.required)}</select></label><label class="wide">可选值（选择字段使用，每行一项）<textarea name="options" rows="4">${esc(f.options.join('\n'))}</textarea></label></div><div class="muted" style="margin-top:14px">新字段建议先设为非必填，补全现有通识课后再设为必填。</div>${formFooter()}</form>`);
}
async function roster(id){
 const rows=await api('academic','roster',{id});modal('选课与候补名单',`<table><thead><tr><th>姓名</th><th>用户名</th><th>状态</th><th>候补顺位</th></tr></thead><tbody>${rows.map(e=>`<tr><td>${esc(e.user.realName)}</td><td>${esc(e.user.username)}</td><td>${tag(statuses[e.status],e.status==='WAITING'?'orange':'green')}</td><td>${e.position||'—'}</td></tr>`).join('')||'<tr><td colspan="4" class="muted">暂无学生</td></tr>'}</tbody></table>`);
}
document.addEventListener('submit',async e=>{
 e.preventDefault();const form=e.target;if(form.getAttribute('id')==='searchForm'){const f=new FormData(form);state.q=f.get('q');state.category=f.get('category');state.page=1;await render();return;}
 const params=Object.fromEntries(new FormData(form)),button=form.querySelector('[type=submit]');if(!button)return;button.disabled=true;$('#formError').textContent='';
 try{let result;
  if(form.getAttribute('id')==='courseForm')result=await post('academic','save',params);
  else if(form.getAttribute('id')==='userForm')result=await post('enrollments','createUser',params);
  else if(form.getAttribute('id')==='academicForm')result=await post('academic',params.action,params);
  else if(form.getAttribute('id')==='fieldForm')result=await post('academic','fieldSave',params);
  await render();$('#modal').close();toast(result?.removedStudentCount?'已保存，已取消 '+result.removedStudentCount+' 条不符合范围的选课':'保存成功');
 }catch(err){$('#formError').textContent=err.message;}finally{button.disabled=false;}
});
document.addEventListener('click',async e=>{
 const b=e.target.closest('[data-action]');if(!b||b.disabled)return;const a=b.dataset.action,id=b.dataset.id;
 if(a==='close'){$('#modal').close();return;}b.disabled=true;
 try{
  switch(a){
   case 'login':location.href='index.html';break;
   case 'logout':await post('enrollments','logout');location.href='index.html';break;
   case 'refresh':await render();break;
   case 'prev':state.page--;await render();break;case 'next':state.page++;await render();break;
   case 'goCourses':location.hash='courses';break;
   case 'select':{const r=await post('enrollments','select',{courseId:id});toast(r.message+(r.position?'，当前第 '+r.position+' 位':''));await render();break;}
   case 'drop':if(confirm('确定退课或取消候补吗？')){toast((await post('enrollments','drop',{courseId:id})).message);await render();}break;
   case 'newCourse':courseForm();break;case 'editCourse':courseForm(id);break;
   case 'deleteCourse':if(confirm('确定删除课程吗？有已选或候补学生时不能删除。')){await post('academic','delete',{id});toast('课程已删除');await render();}break;
   case 'roster':await roster(id);break;case 'newUser':userForm();break;
   case 'newCollege':academicForm('college');break;case 'editCollege':academicForm('college',id);break;
   case 'newMajor':academicForm('major',null,id);break;case 'editMajor':academicForm('major',id);break;
   case 'deleteCollege':case 'deleteMajor':if(confirm('确定删除吗？')){await post('academic',a==='deleteCollege'?'collegeDelete':'majorDelete',{id});toast('已删除');await render();}break;
   case 'newField':fieldForm();break;case 'editField':fieldForm(id);break;
   case 'deleteField':if(confirm('确定删除字段吗？已使用的字段不能删除。')){await post('academic','fieldDelete',{id});toast('已删除');await render();}break;
  }
 }catch(err){toast(err.message,true);}finally{b.disabled=false;}
});
window.addEventListener('hashchange',()=>{state.page=1;state.q='';state.category='';render();});
window.addEventListener('focus',()=>{if(state.user&&!$('#modal').open&&!document.activeElement?.matches('input,select,textarea'))render();});
(async()=>{try{state.user=await api('enrollments','me');$('#realName').textContent=state.user.realName;$('#avatar').textContent=state.user.realName.slice(-2);$('#roleName').textContent=state.user.role==='GUEST'?'访客（待选课已保存）':roles[state.user.role]+(state.user.majorName?' · '+state.user.majorName:'');if(state.user.role==='GUEST'){$('[data-action="login"]').hidden=false;$('.identity [data-action="logout"]').textContent='退出访客';}await render();const rows=state.user.mergeResults;if(rows?.length){const ok=rows.filter(x=>x.status==='CONFIRMED'||x.status==='WAITING').length;const skipped=rows.filter(x=>x.status==='SKIPPED').length;toast(`待选课已合并：成功 ${ok} 门，跳过 ${skipped} 门` ,skipped>0);}if(state.user.role!=='GUEST')setInterval(checkSingleLogin,3000);}catch(e){toast('无法连接教学服务：'+e.message,true);}})();
