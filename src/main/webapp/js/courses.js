const results = document.querySelector('#results');
const rows = document.querySelector('tbody');
const statusLine = document.querySelector('#status');
const retry = document.querySelector('#retry');
const fields = ['courseId', 'courseName', 'teacherName', 'credits', 'capacity', 'remaining'];

async function loadCourses() {
  results.hidden = true;
  rows.replaceChildren();
  retry.hidden = true;
  statusLine.textContent = '正在查询课程…';
  try {
    const response = await fetch('./api/courses', {credentials: 'same-origin'});
    const result = await response.json();
    if (response.status === 401 && result.code === 'UNAUTHORIZED') {
      location.replace('./index.html?reason=session');
      return;
    }
    if (response.status !== 200 || result.code !== 'SUCCESS' || !Array.isArray(result.data)) {
      throw new Error();
    }
    if (result.data.length === 0) {
      statusLine.textContent = '暂无可选课程';
      return;
    }
    for (const course of result.data) {
      const row = rows.insertRow();
      for (const field of fields) row.insertCell().textContent = course[field];
    }
    statusLine.textContent = '';
    results.hidden = false;
  } catch {
    statusLine.textContent = '未能读取课程，请稍后重新查询。';
    retry.hidden = false;
  }
}

retry.addEventListener('click', loadCourses);
window.addEventListener('pageshow', loadCourses);
