'use strict';
// 前端页面与 API 位于同一个 Tomcat 应用。
const API = new URL('./api/', location.href).href;
const form = document.querySelector('#loginForm');
const submit = form.querySelector('.submit');
const refresh = document.querySelector('#refreshCaptcha');
const error = document.querySelector('#error');
const captchaId = document.querySelector('#captchaId');

function showError(err) {
 error.textContent = err instanceof TypeError ? '无法连接服务器，请先运行项目启动脚本。' : err.message;
}

async function loadCaptcha() {
 captchaId.value = '';
 submit.disabled = true;
 const response = await fetch(API + 'enrollments?action=captcha', {credentials:'include', cache:'no-store'});
 const result = await response.json();
 if (!result.ok) throw new Error(result.message || '验证码加载失败');
 document.querySelector('#captchaImage').src = result.data.image;
 const options = result.data.options.map(option => {
  const label = document.createElement('label');
  const input = document.createElement('input');
  label.className = 'captcha-option';
  input.type = 'radio';
  input.name = 'captchaAnswer';
  input.value = option;
  label.append(input, option);
  return label;
 });
 document.querySelector('.captcha-options').replaceChildren(...options);
 document.querySelector('#captchaQuestion').textContent = result.data.question;
 captchaId.value = result.data.id;
}

async function refreshCaptcha() {
 error.textContent = '';
 refresh.disabled = true;
 try {
  await loadCaptcha();
 } catch (err) {
  showError(err);
 } finally {
  refresh.disabled = false;
  submit.disabled = !captchaId.value;
 }
}

refresh.onclick = refreshCaptcha;
form.onsubmit = async event => {
 event.preventDefault();
 if (submit.disabled) return;
 error.textContent = '';
 const hasUsername = form.elements.studentId.value.trim().length > 0;
 const hasPassword = form.elements.password.value.length > 0;
 const guest = event.submitter?.id === 'guestLogin';
 if (!guest && (!hasUsername || !hasPassword)) {
  error.textContent = '请输入完整的用户名和密码';
  (hasUsername ? form.elements.password : form.elements.studentId).focus();
  return;
 }
 if (!form.querySelector('[name=captchaAnswer]:checked')) {
  error.textContent = '请选择验证码答案';
  return;
 }
 submit.disabled = true;
 refresh.disabled = true;
 try {
  const body = new URLSearchParams(new FormData(form));
  if (guest) {
   body.delete('studentId');
   body.delete('password');
   body.set('action','guest');
  }
  const response = await fetch(API + (guest ? 'enrollments' : 'login'), {method:'POST', credentials:'include', body});
  const result = await response.json();
  if (response.status !== 200 || (guest ? !result.ok : result.code !== 'SUCCESS')) {
   throw new Error(result.message || '登录失败，请重试');
  }
  location.href = './courses.html';
 } catch (err) {
  showError(err);
  try {
   await loadCaptcha();
  } catch (captchaError) {
   showError(captchaError);
  } finally {
   submit.disabled = !captchaId.value;
   refresh.disabled = false;
  }
 }
};
refreshCaptcha().then(() => {
 if(new URLSearchParams(location.search).has('reason')) error.textContent='请先登录，会话已结束。';
});
