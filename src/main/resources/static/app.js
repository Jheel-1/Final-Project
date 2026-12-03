'use strict';

// Framework-free views. Planner data is always fetched from the authenticated JDBC API.
const state = { user: null, csrf: '', courses: [], data: {}, version: 0, zone: 'America/New_York', ai: false };
const $ = selector => document.querySelector(selector);
const escapeHtml = value => String(value ?? '').replace(/[&<>"']/g, char => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[char]));
const e = escapeHtml;
const hours = minutes => (Number(minutes || 0) / 60).toLocaleString('en-US', {maximumFractionDigits: 1});
const color = value => /^#[0-9a-f]{6}$/i.test(value || '') ? value : '#7564b5';
const statusLabel = value => ({TODO:'To do',IN_PROGRESS:'In progress',DONE:'Done'}[value] || value);
const badge = value => `<span class="badge ${e(value.toLowerCase())}">${e(statusLabel(value))}</span>`;
const today = () => new Intl.DateTimeFormat('sv-SE', {timeZone:state.zone}).format(new Date());
const wallNow = () => new Intl.DateTimeFormat('sv-SE', {timeZone:state.zone,year:'numeric',month:'2-digit',day:'2-digit',hour:'2-digit',minute:'2-digit',second:'2-digit',hourCycle:'h23'}).format(new Date()).replace(' ','T');
const overdue = task => task.status !== 'DONE' && task.due_at < wallNow();
const displayDate = value => new Date(value.length === 10 ? value+'T12:00:00' : value).toLocaleDateString('en-US',{month:'short',day:'numeric'});
const displayTime = value => new Date(value).toLocaleTimeString('en-US',{hour:'numeric',minute:'2-digit'});
const addDays = (date,days) => { const result = new Date(date+'T12:00:00Z'); result.setUTCDate(result.getUTCDate()+days); return result.toISOString().slice(0,10); };
const progress = (done,total) => total ? Math.min(100,Math.round(Number(done)/Number(total)*100)) : 0;

async function api(path, method='GET', body) {
  let response;
  try {
    response = await fetch('/api'+path,{method,credentials:'same-origin',headers:{'Content-Type':'application/json','X-CSRF-Token':state.csrf},...(body === undefined ? {} : {body:JSON.stringify(body)})});
  } catch { throw new Error('Cannot reach Studyspace. Check that the application is running, then try again.'); }
  let data;
  try { data = await response.json(); } catch { throw new Error('The server returned an unexpected response. Please try again.'); }
  if (!response.ok) {
    if (response.status === 401 && !path.startsWith('/auth/')) { state.user=null; navigate('/login'); }
    throw new Error(data.error || 'This request could not be completed.');
  }
  return data;
}
function setSession(data) { state.user=data.authenticated ? data.user : null; state.csrf=data.csrfToken; }
function toast(message) {
  const element=$('#toast'); element.textContent=message; element.hidden=false;
  clearTimeout(toast.timer); toast.timer=setTimeout(()=>{element.hidden=true;},4200);
}
function navigate(path,replace=false) {
  if (replace) history.replaceState({},'',path); else history.pushState({},'',path);
  $('#editor').close(); return render();
}
function heading(eyebrow,title,description,action='') {
  return `<div class="page-heading"><div><div class="eyebrow">${e(eyebrow)}</div><h1>${title}</h1><p class="intro">${e(description)}</p></div>${action}</div>`;
}
function empty(title,description,action='') {
  return `<div class="empty"><div class="empty-symbol" aria-hidden="true">✳</div><h3>${e(title)}</h3><p>${e(description)}</p>${action}</div>`;
}
function courseOptions(selected,all=false) {
  return (all ? '<option value="0">All courses</option>' : '<option value="">Choose a course</option>') + state.courses.map(c=>`<option value="${c.id}" ${Number(selected)===Number(c.id)?'selected':''}>${e(c.code)} · ${e(c.title)}</option>`).join('');
}
function authView(signup) {
  $('#auth-screen').innerHTML=`<div class="auth-layout"><section class="auth-story"><a href="/login" class="brand"><span class="brand-icon">✦</span><span>Study<span class="brand-accent">space</span><small>STUDENT PLANNER</small></span></a><div class="eyebrow">A LITTLE SPACE FOR WHAT MATTERS</div><h1>Your semester.<br>A little more<br><em>in balance.</em></h1><p class="intro">Classes, deadlines, and time to focus. Bring it all together in a space that feels like yours.</p><div class="auth-illustration" aria-hidden="true"><div class="illustration-card"><strong>One thing at a time.</strong>✓ A plan for the week<br>✓ Room to make progress<br>○ A moment to breathe</div><span class="illustration-sparkle">✳</span></div></section><main class="auth-main"><div class="auth-box"><div class="eyebrow">${signup?'YOUR FRESH START':'GOOD TO SEE YOU'}</div><h2>${signup?'Make yourself at home.':'Welcome back.'}</h2><p class="intro">${signup?'Create your personal workspace. Your next chapter starts here.':'Your classes and plans are right where you left them.'}</p><form id="auth-form" class="auth-form" data-mode="${signup?'signup':'login'}">${signup?'<label class="field">Your name<input name="displayName" autocomplete="name" maxlength="80" required placeholder="Alex Chen"></label>':''}<label class="field">Username<input name="username" autocomplete="username" minlength="3" maxlength="40" required placeholder="Your username" ${signup?'pattern="[A-Za-z0-9_]{3,40}" title="3–40 letters, numbers, or underscores"':''}></label>${signup?'<label class="field">Email<input name="email" type="email" autocomplete="email" maxlength="254" required placeholder="you@example.edu"></label>':''}<label class="field">Password<input name="password" type="password" autocomplete="${signup?'new-password':'current-password'}" ${signup?'minlength="12"':''} maxlength="128" required placeholder="${signup?'At least 12 characters':'Your password'}"></label><div id="auth-error" class="error-message" role="alert" hidden></div><button class="button" type="submit">${signup?'Create your workspace':'Sign in'} <span aria-hidden="true">→</span></button></form><p class="auth-switch">${signup?'Already have a workspace? <a href="/login">Sign in</a>':'New here? <a href="/signup">Create an account</a>'}</p><div class="demo-info"><strong>Take a look around</strong><br>Demo usernames: <code>alex</code>, <code>maya</code>, <code>jordan</code><br>Password for each: <code>Studyspace!2026</code><br>These accounts contain fictional student data.</div></div></main></div>`;
}
async function render() {
  const version=++state.version;
  let page=location.pathname.slice(1) || 'dashboard';
  if (!state.user) {
    if (!['login','signup'].includes(page)) { history.replaceState({},'','/login'); page='login'; }
    $('#workspace').hidden=true; $('#auth-screen').hidden=false; authView(page==='signup');
    document.title=(page==='signup'?'Create account':'Sign in')+' · Studyspace'; return;
  }
  if (!['dashboard','assignments','courses','schedule'].includes(page)) { history.replaceState({},'','/dashboard'); page='dashboard'; }
  $('#workspace').hidden=false; $('#auth-screen').hidden=true;
  $('#account-name').textContent=state.user.displayName;
  $('#avatar').textContent=state.user.displayName.split(' ').map(p=>p[0]).slice(0,2).join('').toUpperCase();
  document.querySelectorAll('[data-page]').forEach(link=>{if(link.dataset.page===page)link.setAttribute('aria-current','page');else link.removeAttribute('aria-current');});
  $('#breadcrumb').textContent='YOUR WORKSPACE / '+page.toUpperCase();
  $('#today-label').textContent=new Intl.DateTimeFormat('en-US',{timeZone:state.zone,weekday:'short',month:'short',day:'numeric'}).format(new Date());
  document.title=page[0].toUpperCase()+page.slice(1)+' · Studyspace';
  $('#content').innerHTML='<p class="loading">Loading your '+e(page)+'…</p>';
  try {
    const parameters=new URLSearchParams(location.search);
    const endpoint=page==='assignments'?'/assignments?'+parameters:page==='schedule'?'/schedule?'+parameters:'/'+page;
    const [data,courseData]=await Promise.all([api(endpoint),['assignments','schedule'].includes(page)?api('/courses'):Promise.resolve(null)]);
    if (version!==state.version) return;
    state.data=data; state.courses=courseData?.enrolled || (page==='courses'?data.enrolled:data.courses) || state.courses;
    if(data.timeZone)state.zone=data.timeZone;
    $('#zone-label').textContent=state.zone;
    $('#content').innerHTML=page==='dashboard'?dashboardView(data):page==='assignments'?assignmentsView(data,parameters):page==='courses'?coursesView(data,parameters):scheduleView(data);
  } catch(error) {
    if(version===state.version)$('#content').innerHTML=heading('LET’S TRY THAT AGAIN','A small <em>interruption.</em>','')+`<div class="error-message" role="alert">${e(error.message)}</div><button class="button" data-action="retry">Try again</button>`;
  }
}
function taskRow(task) {
  return `<div class="task-row"><button class="check-task" data-action="complete" data-id="${task.id}" aria-label="Mark ${e(task.title)} complete"></button><div class="task-details"><div class="task-title">${e(task.title)}</div><div class="task-meta"><span style="--course-color:${color(task.courseColor)}"><i class="dot"></i>${e(task.courseCode)}</span><span class="${overdue(task)?'overdue':''}">${overdue(task)?'Overdue · ':''}${displayDate(task.due_at)}</span><span>${task.estimated_minutes} min</span></div></div>${badge(task.priority)}</div>`;
}
function dashboardView(data) {
  const stats=data.stats, study=data.study, goal=data.goal.targetMinutes;
  const stat=(label,value,note,symbol,tint)=>`<article class="stat"><span class="stat-symbol ${tint}" aria-hidden="true">${symbol}</span><div class="stat-label">${label}</div><div class="stat-value">${value}</div><div class="stat-note">${note}</div></article>`;
  return heading('YOUR PLANNER, AT A GLANCE','Make space for <em>progress.</em>',`Welcome back, ${state.user.displayName.split(' ')[0]}. Here’s a little clarity for the week ahead.`,'<button class="button" data-action="add-assignment">＋ Add assignment</button>')+
    `<div class="stats">${stat('Open assignments',stats.open,`${stats.overdue} overdue · ${hours(stats.remainingMinutes)} hours to go`,'↗','purple')}${stat('Due in 7 days',stats.dueSoon,'One step at a time','◷','peach')}${stat('Completed',stats.done,`${progress(stats.done,stats.total)}% of your assignments`,'✓','green')}${stat('Study this week',hours(study.completedMinutes)+' <small>hrs</small>',`${hours(study.plannedMinutes)} hours scheduled`,'◷','blue')}</div>`+
    `<div class="dashboard-grid"><section class="panel"><div class="panel-header"><h2>Next on your list</h2><a href="/assignments">All assignments ↗</a></div><div class="task-list">${data.upcoming.length?data.upcoming.map(taskRow).join(''):empty('A little breathing room.','Add an assignment to keep your next deadline in sight.')}</div></section><section class="panel goal-panel"><div class="panel-header"><h2>Your weekly rhythm</h2><span aria-hidden="true">✳</span></div><div class="goal-ring" style="--progress:${progress(study.completedMinutes,goal)}%"><div><strong>${hours(study.completedMinutes)}h</strong><span>${goal?'of '+hours(goal)+'h goal':'studied this week'}</span></div></div><div class="goal-caption">${goal?`${progress(study.completedMinutes,goal)}% of your weekly goal.<br>Small sessions add up.`:'Set a study goal that fits your week.'}</div><button class="button secondary small" data-action="edit-goal">${goal?'Adjust':'Set'} weekly goal</button></section></div>`+
    `<section class="panel workload-panel"><div class="panel-header"><h2>A little progress in every class</h2><a href="/courses">Your courses ↗</a></div>${data.courses.length?`<div class="workload">${data.courses.map(c=>`<div class="workload-item" style="--course-color:${color(c.color)}"><strong><i class="dot"></i>${e(c.code)}</strong><p>${c.doneCount} of ${c.assignmentCount} assignments complete</p><div class="progress-track" aria-label="${progress(c.doneCount,c.assignmentCount)} percent complete"><span style="width:${progress(c.doneCount,c.assignmentCount)}%"></span></div><p>${hours(c.remainingMinutes)} hours of work remaining</p></div>`).join('')}</div>`:empty('Start with your classes.','Browse the course catalog and add your semester.','<a href="/courses?tab=catalog" class="button secondary">Find your courses</a>')}</section>`+
    `<section class="panel assistant-panel"><div class="assistant-top"><div><div class="eyebrow">A THOUGHTFUL NEXT STEP</div><h2 style="margin-top:8px">A little help finding your focus.</h2><p class="panel-subtitle">Turn your upcoming deadlines into a manageable starting point.</p></div><button class="button secondary" data-action="focus-plan">Build a focus plan ↗</button></div><div id="assistant-answer" class="assistant-answer" role="status"></div>${state.ai?'<form id="assistant-form" class="assistant-form"><input name="question" aria-label="Ask the study assistant" maxlength="600" required placeholder="How should I prioritize my work this week?"><button class="button" type="submit">Ask AI assistant</button></form><p class="assistant-disclosure">Asking AI sends your question and your next eight task titles, courses, deadlines, priorities, and time estimates to Google Gemini. Suggestions do not change your planner.</p>':'<p class="assistant-disclosure">Focus plans use your saved deadlines and time estimates.</p>'}</section>`;
}
function assignmentsView(data,parameters) {
  const selectedStatus=parameters.get('status')||'', course=parameters.get('courseId')||0, query=parameters.get('q')||'';
  return heading('ONE TASK AT A TIME','Your <em>assignments.</em>','A clear view of what’s ahead, and what you’ve already accomplished.','<button class="button" data-action="add-assignment">＋ Add assignment</button>')+
    `<div class="toolbar"><form id="search-form" class="search"><input type="search" name="q" aria-label="Search assignment titles and notes" maxlength="100" placeholder="Search assignments…" value="${e(query)}"><button type="submit" class="button secondary">Search</button></form><label><span>Status</span><select id="status-filter" aria-label="Filter by status"><option value="">All statuses</option>${['TODO','IN_PROGRESS','DONE'].map(s=>`<option value="${s}" ${selectedStatus===s?'selected':''}>${statusLabel(s)}</option>`).join('')}</select></label><label><span>Course</span><select id="course-filter" aria-label="Filter by course">${courseOptions(course,true)}</select></label></div>`+
    (data.items.length?`<div class="table-wrap"><table><thead><tr><th scope="col">Assignment</th><th scope="col">Course</th><th scope="col">Due date</th><th scope="col">Priority</th><th scope="col">Status</th><th scope="col">Actions</th></tr></thead><tbody>${data.items.map(task=>`<tr><td class="assignment-title"><span class="task-title">${e(task.title)}</span><small>${task.estimated_minutes} min estimated</small></td><td class="cell-course" style="--course-color:${color(task.courseColor)}"><i class="dot"></i>${e(task.courseCode)}</td><td class="cell-date ${overdue(task)?'overdue':''}">${displayDate(task.due_at)}<br>${displayTime(task.due_at)}${overdue(task)?' · Overdue':''}</td><td>${badge(task.priority)}</td><td>${badge(task.status)}</td><td><div class="row-actions"><button class="text-button" data-action="edit-assignment" data-id="${task.id}" aria-label="Edit ${e(task.title)}">Edit</button><button class="check-task ${task.status==='DONE'?'done':''}" data-action="complete" data-id="${task.id}" data-status="${task.status==='DONE'?'TODO':'DONE'}" aria-label="${task.status==='DONE'?'Reopen':'Complete'} ${e(task.title)}">${task.status==='DONE'?'✓':''}</button></div></td></tr>`).join('')}</tbody></table></div>`:empty('Nothing on this list.','Try another filter, or add an assignment for one of your courses.'))+
    `<div class="pagination"><span>${data.total?((data.page-1)*data.pageSize+1)+'–'+Math.min(data.page*data.pageSize,data.total)+' of '+data.total:'0'} assignments</span><div><button class="button secondary small" data-action="page" data-page="${data.page-1}" ${data.page<=1?'disabled':''}>← Previous</button><span>Page ${data.page}</span><button class="button secondary small" data-action="page" data-page="${data.page+1}" ${data.page*data.pageSize>=data.total?'disabled':''}>Next →</button></div></div>`;
}
function coursesView(data,parameters) {
  const catalog=parameters.get('tab')==='catalog', courses=catalog?data.catalog:data.enrolled;
  return heading('YOUR SEMESTER, TOGETHER','Your <em>courses.</em>','Keep every class in view. Make room for steady progress.')+
    `<div class="tabs" aria-label="Course views"><a class="tab ${!catalog?'active':''}" href="/courses" ${!catalog?'aria-current="page"':''}>My courses (${data.enrolled.length})</a><a class="tab ${catalog?'active':''}" href="/courses?tab=catalog" ${catalog?'aria-current="page"':''}>Browse catalog (${data.catalog.length})</a></div>`+
    (courses.length?`<div class="course-grid">${courses.map(c=>{
      const enrolled=!catalog || Boolean(c.enrolled);
      return `<article class="course-card" style="--course-color:${color(c.color)}"><div class="course-card-top"><span class="course-code">${e(c.code)}</span><span class="badge ${enrolled?'done':'todo'}">${enrolled?'Enrolled':c.credits+' credits'}</span></div><h3>${e(c.title)}</h3><p class="course-instructor">${e(c.instructor)}</p><div class="course-details">${e(c.meeting_days)} · ${e(c.meeting_time)}<br>${e(c.location)}<br>${e(c.term)} · ${c.credits} credits</div>${catalog?`<div class="course-progress">${c.enrollmentCount} students enrolled</div>`:`<div class="course-progress">${c.doneCount} of ${c.assignmentCount} assignments complete<div class="progress-track"><span style="width:${progress(c.doneCount,c.assignmentCount)}%"></span></div><p>${c.nextDue?'Next deadline '+displayDate(c.nextDue):'No outstanding deadlines'}</p></div>`}<div class="course-card-bottom">${enrolled?`<a href="/assignments?courseId=${c.id}">View assignments ↗</a><button class="text-button" data-action="unenroll" data-id="${c.id}">Leave course</button>`:`<button class="button secondary small" data-action="enroll" data-id="${c.id}">＋ Add to my courses</button>`}</div></article>`;
    }).join('')}</div>`:empty('Your semester starts here.','Find your classes in the course catalog, then add assignments and study time.','<a href="/courses?tab=catalog" class="button">Browse courses</a>'));
}
function scheduleView(data) {
  const start=data.weekStart;
  return heading('MAKE TIME FOR WHAT MATTERS','Your <em>schedule.</em>','A little structure for your week. Room for focus, room for life.','<button class="button" data-action="add-session">＋ Plan a study session</button>')+
    `<div class="week-controls"><div><button class="button secondary small" data-action="week" data-start="${addDays(start,-7)}" aria-label="Previous week">←</button><span class="week-label">${displayDate(start)} – ${displayDate(addDays(start,6))}, ${start.slice(0,4)}</span><button class="button secondary small" data-action="week" data-start="${addDays(start,7)}" aria-label="Next week">→</button><a class="button quiet small" href="/schedule">This week</a></div><div class="week-summary"><span>${hours(data.study.plannedMinutes)}h planned</span><span>${hours(data.study.completedMinutes)}h completed</span></div></div><div class="calendar-scroll" tabindex="0" aria-label="Weekly schedule; scroll horizontally to see all days"><div class="calendar">${Array.from({length:7},(_,i)=>{
      const date=addDays(start,i), sessions=data.sessions.filter(s=>s.starts_at.startsWith(date)), tasks=data.deadlines.filter(a=>a.due_at.startsWith(date));
      const events=[...sessions.map(s=>({time:s.starts_at,html:`<button class="calendar-event" style="--course-color:${color(s.courseColor)}" data-action="edit-session" data-id="${s.id}"><small>${displayTime(s.starts_at)} · ${s.duration_minutes} min</small><strong>${e(s.title)}</strong><span>${e(s.courseCode)}${s.completed?' · ✓ Done':''}</span></button>`})),...tasks.map(a=>({time:a.due_at,html:`<a class="calendar-event deadline" style="--course-color:${color(a.courseColor)}" href="/assignments?q=${encodeURIComponent(a.title)}"><small>${displayTime(a.due_at)} · Due</small><strong>${e(a.title)}</strong><span>${e(a.courseCode)}${a.status==='DONE'?' · ✓ Done':''}</span></a>`}))].sort((a,b)=>a.time.localeCompare(b.time));
      return `<section class="day-column ${date===today()?'today':''}"><h2 class="day-heading"><span>${['Mon','Tue','Wed','Thu','Fri','Sat','Sun'][i]}</span><strong>${Number(date.slice(-2))}</strong></h2>${events.length?events.map(event=>event.html).join(''):'<p class="day-empty">A little open space.</p>'}</section>`;
    }).join('')}</div></div><div class="schedule-bottom"><div class="legend"><span><i></i>Study session</span><span><i class="dashed"></i>Assignment deadline</span></div><button class="button secondary small" data-action="edit-goal">Weekly goal: ${data.goal.targetMinutes?hours(data.goal.targetMinutes)+'h':'Set a goal'} ↗</button></div>`;
}
function modal(title,fields,kind,id) {
  $('#editor-content').innerHTML=`<div class="dialog-heading"><h2 id="editor-title">${e(title)}</h2><button type="button" class="icon-button" data-action="close-modal" aria-label="Close dialog">×</button></div><form id="editor-form" data-kind="${kind}" data-id="${id||''}"><div class="form-grid">${fields}</div><div id="editor-error" class="error-message" role="alert" hidden></div><div class="dialog-actions">${id?`<button type="button" class="button danger" data-action="delete-${kind}" data-id="${id}">Delete</button>`:''}<button type="button" class="button secondary" data-action="close-modal">Cancel</button><button type="submit" class="button">Save ${kind==='assignment'?'assignment':kind==='session'?'session':'goal'}</button></div></form>`;
  $('#editor').showModal();
}
function assignmentEditor(id) {
  if(!state.courses.length){toast('Add a course first, then create your assignments.');return navigate('/courses?tab=catalog');}
  const task=id?state.data.items?.find(item=>Number(item.id)===Number(id)):null;
  if(id&&!task)throw new Error('Refresh the assignment list and try again.');
  modal(task?'Edit assignment':'One step closer.',`
    <label class="field full">Assignment title<input name="title" required maxlength="160" value="${e(task?.title||'')}" placeholder="What are you working on?"></label>
    <label class="field full">Course<select name="courseId" required>${courseOptions(task?.course_id || new URLSearchParams(location.search).get('courseId'))}</select></label>
    <label class="field">Due date & time<input name="dueAt" type="datetime-local" required min="2000-01-01T00:00" max="2100-12-31T23:59" value="${e(task?.due_at?.slice(0,16)||today()+'T23:59')}"><small>${e(state.zone)}</small></label>
    <label class="field">Estimated minutes<input name="estimatedMinutes" type="number" min="5" max="2400" required value="${task?.estimated_minutes||60}"></label>
    <label class="field">Priority<select name="priority">${['LOW','MEDIUM','HIGH'].map(p=>`<option ${p===(task?.priority||'MEDIUM')?'selected':''}>${p}</option>`).join('')}</select></label>
    <label class="field">Status<select name="status">${['TODO','IN_PROGRESS','DONE'].map(s=>`<option value="${s}" ${s===(task?.status||'TODO')?'selected':''}>${statusLabel(s)}</option>`).join('')}</select></label>
    <label class="field full">Notes <small>Optional · up to 2,000 characters</small><textarea name="notes" maxlength="2000" placeholder="A few details to help you get started…">${e(task?.notes||'')}</textarea></label>`, 'assignment',task?.id);
}
function sessionEditor(id) {
  if(!state.courses.length){toast('Add a course first, then plan your study time.');return navigate('/courses?tab=catalog');}
  const session=id?state.data.sessions?.find(s=>Number(s.id)===Number(id)):null;
  if(id&&!session)throw new Error('Refresh the schedule and try again.');
  const date=state.data.weekStart && (today()<state.data.weekStart||today()>addDays(state.data.weekStart,6)) ? state.data.weekStart : today();
  modal(session?'Edit study session':'Make a little time.',`
    <label class="field full">Session title<input name="title" required maxlength="160" value="${e(session?.title||'')}" placeholder="An hour for focused progress"></label>
    <label class="field full">Course<select name="courseId" required>${courseOptions(session?.course_id)}</select></label>
    <label class="field">Start date & time<input name="startsAt" type="datetime-local" required min="2000-01-01T00:00" max="2100-12-31T23:59" value="${e(session?.starts_at?.slice(0,16)||date+'T10:00')}"><small>${e(state.zone)}</small></label>
    <label class="field">Duration in minutes<input name="durationMinutes" type="number" min="15" max="480" required value="${session?.duration_minutes||60}"></label>
    <label class="field full">Notes<textarea name="notes" maxlength="2000" placeholder="What would make this session a success?">${e(session?.notes||'')}</textarea></label>
    <label class="check-field"><input name="completed" type="checkbox" ${session?.completed?'checked':''}>Session completed</label>`, 'session',session?.id);
}
function goalEditor() {
  modal('Find your weekly rhythm.',`<label class="field full">Study goal in minutes<input name="targetMinutes" type="number" min="30" max="6000" required value="${state.data.goal?.targetMinutes||480}"><small>For the week of ${displayDate(state.data.weekStart)}. 480 minutes is 8 hours. Completed study sessions count toward your goal.</small></label>`,'goal');
}
async function saveEditor(form) {
  const fields=Object.fromEntries(new FormData(form)), kind=form.dataset.kind,id=form.dataset.id;
  const button=form.querySelector('[type=submit]');button.disabled=true;$('#editor-error').hidden=true;
  try {
    if(kind==='assignment') {
      fields.courseId=Number(fields.courseId);fields.estimatedMinutes=Number(fields.estimatedMinutes);
      await api('/assignments'+(id?'/'+id:''),id?'PUT':'POST',fields);
    } else if(kind==='session') {
      fields.courseId=Number(fields.courseId);fields.durationMinutes=Number(fields.durationMinutes);fields.completed=form.elements.completed.checked;
      await api('/sessions'+(id?'/'+id:''),id?'PUT':'POST',fields);
    } else await api('/goal','PUT',{weekStart:state.data.weekStart,targetMinutes:Number(fields.targetMinutes)});
    $('#editor').close();toast(kind==='goal'?'Weekly goal saved.':'Saved. A little more organized.');await render();
  }catch(error){$('#editor-error').textContent=error.message;$('#editor-error').hidden=false;}
  finally{button.disabled=false;}
}
function updateQuery(changes) {
  const parameters=new URLSearchParams(location.search);
  Object.entries(changes).forEach(([key,value])=>{if(value===''||value===null)parameters.delete(key);else parameters.set(key,value);});
  navigate(location.pathname+(parameters.size?'?'+parameters:''));
}
document.addEventListener('click',async event=>{
  const link=event.target.closest('a');
  if(link && link.origin===location.origin && !link.hash && !event.ctrlKey && !event.metaKey && !event.shiftKey && event.button===0){event.preventDefault();navigate(link.pathname+link.search);return;}
  const button=event.target.closest('[data-action]');
  if(!button||button.disabled)return;
  const action=button.dataset.action,id=button.dataset.id;
  button.disabled=true;
  try {
    if(action==='logout'){setSession(await api('/auth/logout','POST'));navigate('/login');}
    else if(action==='retry')await render();
    else if(action==='close-modal')$('#editor').close();
    else if(action==='add-assignment'||action==='edit-assignment')assignmentEditor(id);
    else if(action==='add-session'||action==='edit-session')sessionEditor(id);
    else if(action==='edit-goal')goalEditor();
    else if(action==='complete'){await api('/assignments/'+id+'/status','PATCH',{status:button.dataset.status||'DONE'});toast(button.dataset.status==='TODO'?'Assignment reopened.':'A little progress. Assignment complete!');await render();}
    else if(action==='enroll'){await api('/courses/'+id+'/enrollment','POST');toast('Course added to your workspace.');await render();}
    else if(action==='unenroll'){
      if(confirm('Leave this course? Courses with assignments or study sessions cannot be removed until you delete those items.')){await api('/courses/'+id+'/enrollment','DELETE');toast('Course removed from your workspace.');await render();}
    }
    else if(action.startsWith('delete-')){
      if(confirm('Delete this '+action.slice(7)+'? This cannot be undone.')){await api((action==='delete-assignment'?'/assignments/':'/sessions/')+id,'DELETE');$('#editor').close();toast('Deleted from your planner.');await render();}
    }
    else if(action==='page')updateQuery({page:button.dataset.page});
    else if(action==='week')updateQuery({start:button.dataset.start});
    else if(action==='focus-plan'){
      const result=await api('/assistant/focus');$('#assistant-answer').textContent=result.answer;
    }
  } catch(error) {
    if($('#editor').open){$('#editor-error').textContent=error.message;$('#editor-error').hidden=false;}
    else toast(error.message);
  }finally{button.disabled=false;}
});
document.addEventListener('change',event=>{
  if(event.target.id==='status-filter')updateQuery({status:event.target.value,page:'1'});
  if(event.target.id==='course-filter')updateQuery({courseId:event.target.value,page:'1'});
});
document.addEventListener('submit',async event=>{
  const form=event.target;
  if(!['auth-form','editor-form','search-form','assistant-form'].includes(form.id))return;
  event.preventDefault();
  if(form.id==='editor-form')return saveEditor(form);
  if(form.id==='search-form')return updateQuery({q:form.elements.q.value.trim(),page:'1'});
  const button=form.querySelector('[type=submit]');if(button.disabled)return;button.disabled=true;
  try {
    if(form.id==='auth-form'){
      $('#auth-error').hidden=true;
      setSession(await api('/auth/'+form.dataset.mode,'POST',Object.fromEntries(new FormData(form))));
      try{state.ai=(await api('/assistant/status')).enabled;}catch{state.ai=false;}
      navigate('/dashboard');
    }else{
      $('#assistant-answer').textContent='Thinking through your upcoming work…';
      const result=await api('/assistant/ask','POST',{question:form.elements.question.value});
      $('#assistant-answer').textContent=result.answer;
    }
  }catch(error){
    const output=form.id==='auth-form'?$('#auth-error'):$('#assistant-answer');output.textContent=error.message;output.hidden=false;
  }finally{button.disabled=false;}
});
window.addEventListener('popstate',render);
async function boot(){
  try{
    setSession(await api('/auth/session'));
    if(state.user){try{state.ai=(await api('/assistant/status')).enabled;}catch{state.ai=false;}}
    // Preserve bookmarks from the original starter's hash navigation.
    if(['#dashboard','#assignments','#courses','#schedule'].includes(location.hash))history.replaceState({},'','/'+location.hash.slice(1));
    await render();
  }catch(error){
    $('#auth-screen').hidden=false;
    $('#auth-screen').innerHTML=`<main class="auth-main"><div class="auth-box"><h1>Let’s reconnect.</h1><div class="error-message" role="alert">${e(error.message)}</div><a class="button" href="/login" id="reconnect">Try again</a></div></main>`;
    $('#reconnect').addEventListener('click',event=>{event.preventDefault();event.stopPropagation();boot();});
  }
}
boot();
