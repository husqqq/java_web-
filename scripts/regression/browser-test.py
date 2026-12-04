#!/usr/bin/env python3
"""浏览器交互回归；需安装 playwright 及 Chromium。截图写入 dist/ui-check/。"""
import os
from test_fixture import captcha_answer
from pathlib import Path
import time
from playwright.sync_api import sync_playwright, expect

ROOT=Path(__file__).resolve().parents[2]
OUT=ROOT/'dist/ui-check';OUT.mkdir(parents=True,exist_ok=True)
PREFIX='UI'+str(time.time_ns())[-8:]
errors=[]
SITE=os.environ.get('XUANKE_SITE','http://127.0.0.1:8081/course-system/').rstrip('/')+'/'

def ready(page,title):expect(page.locator('h1')).to_have_text(title)
def api_login(request,base,username):
    challenge=request.get(base+'?action=captcha').json()['data']
    response=request.post(SITE+'api/login',form=dict(studentId=username,password='123456',
                                        captchaId=challenge['id'],captchaAnswer=captcha_answer(challenge['id'])))
    assert response.ok,response.text()


def login(browser,user,viewport=None):
    ctx=browser.new_context(viewport=viewport or {'width':1440,'height':1000})
    page=ctx.new_page();page.on('pageerror',lambda e:errors.append(str(e)));page.on('dialog',lambda d:d.accept())
    page.goto(SITE)
    page.locator('#username').fill(user);page.locator('#password').fill('123456')
    expect(page.locator('#captchaId')).not_to_have_value('')
    answer=captcha_answer(page.locator('#captchaId').input_value())
    page.get_by_label(answer,exact=True).check()
    page.get_by_role('button',name='登录系统').click()
    page.wait_for_url('**/courses.html')
    expect(page.locator('#nav a').first).to_be_visible()
    return page


def search(page,q):
    if page.get_by_role('link', name='课程广场').count(): page.get_by_role('link',name='课程广场').click()
    page.locator('#searchForm [name=q]').fill(q);page.locator('#searchForm').get_by_role('button',name='搜索',exact=True).click()
    expect(page.locator('article.card')).to_have_count(1)

def save(page):
    page.locator('#modal').get_by_role('button',name='保存',exact=True).click()
    expect(page.locator('#modal')).not_to_be_visible()

with sync_playwright() as p:
    browser=p.chromium.launch(channel=os.getenv('CHROME_CHANNEL'))
    setup=browser.new_context()
    base=SITE+'api/enrollments'
    api_login(setup.request,base,'admin')
    for suffix in ('s1','s2'):
        response=setup.request.post(base,form=dict(action='createUser',username=PREFIX.lower()+suffix,password='123456',realName=PREFIX+suffix,role='STUDENT',majorId='major1',grade='2024'))
        assert response.ok,response.text()
    setup.close()
    teacher=login(browser,'teacher');ready(teacher,'课程管理')
    teacher.get_by_role('button',name='＋ 发布课程').click()
    form=teacher.locator('#courseForm');form.locator('[name=name]').fill(PREFIX+'通识课');form.locator('[name=capacity]').fill('1')
    form.locator('[name=dayOfWeek]').select_option('2');form.locator('[name=startPeriod]').select_option('7');form.locator('[name=endPeriod]').select_option('8')
    form.locator('[name=field_f1]').select_option('科学精神');save(teacher);search(teacher,PREFIX+'通识课')
    teacher.get_by_role('button',name='编辑',exact=True).click();expect(teacher.locator('#courseForm [name=name]')).to_have_value(PREFIX+'通识课');teacher.locator('#modal').get_by_role('button',name='取消',exact=True).click()
    student=login(browser,PREFIX.lower()+'s1');search(student,PREFIX+'通识课');student.get_by_role('button',name='选择课程',exact=True).click();expect(student.get_by_role('button',name='退课',exact=True)).to_be_visible()
    candidate=login(browser,PREFIX.lower()+'s2');search(candidate,PREFIX+'通识课');candidate.get_by_role('button',name='加入候补',exact=True).click();expect(candidate.get_by_text('候补第 1 位',exact=True)).to_be_visible()
    teacher.get_by_role('button',name='查看名单').click();expect(teacher.locator('#modalBody tbody tr')).to_have_count(2);teacher.locator('#modal').get_by_role('button',name='关闭',exact=True).click()
    teacher.get_by_role('button',name='删除',exact=True).click();expect(teacher.locator('#toast')).to_contain_text('不能删除')
    student.get_by_role('button',name='退课',exact=True).click();expect(student.get_by_role('button',name='加入候补',exact=True)).to_be_visible()
    candidate.get_by_role('link',name='我的选课').click();ready(candidate,'我的选课');expect(candidate.get_by_role('button',name='退课',exact=True)).to_be_visible()
    candidate.get_by_role('link',name='我的课表').click();ready(candidate,'我的课表');expect(candidate.locator('.week tbody tr')).to_have_count(12);expect(candidate.locator('.lesson').first).to_contain_text(PREFIX)
    candidate.screenshot(path=str(OUT/'timetable.png'),full_page=True)
    candidate.get_by_role('link',name='我的选课').click();ready(candidate,'我的选课');candidate.get_by_role('button',name='退课',exact=True).click();expect(candidate.locator('article.card')).to_have_count(0)
    teacher.get_by_role('button',name='删除',exact=True).click();expect(teacher.locator('article.card')).to_have_count(0)
    # 管理员所有页面与真实表单提交。
    admin=login(browser,'admin');ready(admin,'教学概览')
    admin.get_by_role('link',name='账号管理').click();ready(admin,'账号管理');admin.get_by_role('button',name='＋ 创建账号').click()
    f=admin.locator('#userForm');f.locator('[name=username]').fill(PREFIX.lower());f.locator('[name=realName]').fill('浏览器测试账号');f.locator('[name=password]').fill('123456');f.locator('[name=role]').select_option('TEACHER');save(admin)
    expect(admin.locator('tbody')).to_contain_text(PREFIX.lower())
    admin.get_by_role('link',name='学院与专业').click();ready(admin,'学院与专业');admin.get_by_role('button',name='＋ 新增学院').click();admin.locator('#academicForm [name=name]').fill(PREFIX+'学院');save(admin)
    box=admin.locator('section.box').filter(has=admin.get_by_role('heading',name=PREFIX+'学院',exact=True))
    box.get_by_role('button',name='＋ 新增专业').click();admin.locator('#academicForm [name=name]').fill(PREFIX+'专业');save(admin)
    box=admin.locator('section.box').filter(has=admin.get_by_role('heading',name=PREFIX+'学院',exact=True));expect(box).to_contain_text(PREFIX+'专业')
    box.get_by_role('button',name='编辑',exact=True).click();admin.locator('#academicForm [name=name]').fill(PREFIX+'新专业');save(admin)
    box=admin.locator('section.box').filter(has=admin.get_by_role('heading',name=PREFIX+'学院',exact=True));box.get_by_role('button',name='删除',exact=True).click();expect(box).not_to_contain_text(PREFIX+'新专业');box.get_by_role('button',name='删除学院',exact=True).click();expect(admin.get_by_role('heading',name=PREFIX+'学院',exact=True)).to_have_count(0)
    admin.get_by_role('link',name='课程字段').click();ready(admin,'课程字段');admin.get_by_role('button',name='＋ 新增字段').click();admin.locator('#fieldForm [name=name]').fill(PREFIX+'文本字段');save(admin)
    row=admin.locator('tbody tr').filter(has_text=PREFIX+'文本字段');row.get_by_role('button',name='编辑',exact=True).click();admin.locator('#fieldForm [name=fieldType]').select_option('SELECT');admin.locator('#fieldForm [name=options]').fill('甲\n乙');save(admin)
    row=admin.locator('tbody tr').filter(has_text=PREFIX+'文本字段');expect(row).to_contain_text('甲、乙');row.get_by_role('button',name='删除',exact=True).click();expect(admin.locator('tbody')).not_to_contain_text(PREFIX+'文本字段')
    admin.get_by_role('link',name='课程管理').click();ready(admin,'课程管理');admin.get_by_role('button',name='＋ 发布课程').click()
    f=admin.locator('#courseForm');f.locator('[name=name]').fill(PREFIX+'专业课');f.locator('[name=category]').select_option('MAJOR');f.locator('[name=teacherId]').select_option('u3');f.locator('[name=majorId]').select_option('major3');save(admin)
    search(admin,PREFIX+'专业课');admin.get_by_role('button',name='查看名单').click();expect(admin.locator('#modalBody')).to_contain_text('暂无学生');admin.locator('#modal').get_by_role('button',name='关闭',exact=True).click();admin.get_by_role('button',name='删除',exact=True).click();expect(admin.locator('article.card')).to_have_count(0)
    admin.screenshot(path=str(OUT/'admin.png'),full_page=True)
    student.get_by_role('button',name='退出登录').click();expect(student.locator('h2')).to_have_text('欢迎回来')
    for desktop in (student,teacher,candidate,admin):desktop.context.close()
    # 三个角色移动端布局，页面没有全局横向溢出。
    for user in ['student','teacher','admin']:
        phone=login(browser,user,{'width':390,'height':844})
        assert phone.evaluate('document.documentElement.scrollWidth<=innerWidth'),user+' mobile overflow'
        phone.bring_to_front();phone.wait_for_load_state('networkidle')
        phone.screenshot(path=str(OUT/(user+'-mobile.png')),full_page=True,timeout=10000)
        phone.context.close()
    local=browser.new_page();local.goto(SITE)
    expect(local.locator('.submit')).to_be_enabled()
    with_posts=[]
    local.on('request', lambda req: with_posts.append(req) if req.method=='POST' else None)
    local.locator('#username').fill('student')
    local.locator('.submit').click()
    expect(local.locator('#error')).to_contain_text('完整的用户名和密码')
    local.locator('#password').fill('123456')
    local.locator('.submit').click()
    expect(local.locator('#error')).to_contain_text('请选择验证码答案')
    assert not with_posts, '无效表单应在浏览器拦截'
    assert not errors,errors
    print('PASS: browser role workflows, course CRUD, select/waitlist/drop/timetable, accounts, academic, fields, mobile, same-origin deployment; JS errors=0')
    browser.close()
