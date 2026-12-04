const form = document.querySelector('form');
const statusLine = document.querySelector('#status');
const button = form.querySelector('button');

if (new URLSearchParams(location.search).get('reason') === 'session') {
  statusLine.textContent = '请先登录，有效会话已结束或尚未建立。';
}

form.addEventListener('submit', async (event) => {
  event.preventDefault();
  if (button.disabled) return;
  button.disabled = true;
  statusLine.textContent = '正在登录…';
  try {
    const response = await fetch('./api/login', {
      method: 'POST',
      credentials: 'same-origin',
      headers: {'Content-Type': 'application/x-www-form-urlencoded; charset=UTF-8'},
      body: new URLSearchParams(new FormData(form))
    });
    const result = await response.json();
    if (response.status === 200 && result.code === 'SUCCESS') {
      form.reset();
      location.replace('./courses.html');
      return;
    }
    if (response.status === 401 && result.code === 'INVALID_CREDENTIALS') {
      statusLine.textContent = '学号或密码错误，请重新输入。';
      form.elements.password.select();
    } else if (response.status === 400 && result.code === 'INVALID_PARAMETER') {
      statusLine.textContent = '请填写有效的学号和密码。';
    } else {
      statusLine.textContent = '登录服务暂时不可用，请稍后重试。';
    }
  } catch {
    statusLine.textContent = '未能读取登录结果，请检查网络后重试。';
  } finally {
    button.disabled = false;
  }
});
