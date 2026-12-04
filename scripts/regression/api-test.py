#!/usr/bin/env python3
"""标准库接口回归：启动测试实例后运行。脚本创建带唯一前缀的持久化数据。"""
from test_fixture import captcha_answer
import concurrent.futures
import http.cookiejar
import json
import os
import time
import urllib.error
import urllib.parse
import urllib.request

BASE=os.environ.get('XUANKE_API','http://127.0.0.1:8081/course-system/api/')
PREFIX='t'+str(time.time_ns())[-10:]
checks=0

def check(ok,label):
    global checks
    assert ok,label
    checks+=1

class Client:
    def __init__(self,username=None):
        self.jar=http.cookiejar.CookieJar()
        self.opener=urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar))
        if username:self.login(username)
    def call(self,servlet,action,method='GET',expected=200,**params):
        data=urllib.parse.urlencode({'action':action,**params}).encode()
        req=urllib.request.Request(BASE+servlet+('?' + data.decode() if method=='GET' else ''),data=None if method=='GET' else data,method=method)
        try:r=self.opener.open(req,timeout=15)
        except urllib.error.HTTPError as e:r=e
        body=json.load(r)
        check(r.code==expected,f'{action}: expected {expected}, got {r.code}: {body}')
        check(body['ok']==(expected==200),f'{action}: invalid envelope')
        return body.get('data',body)
    def get(self,s,a,expected=200,**kw):return self.call(s,a,expected=expected,**kw)
    def post(self,s,a,expected=200,**kw):return self.call(s,a,'POST',expected,**kw)
    def login(self,username,password='123456',expected=200):
        challenge=self.get('enrollments','captcha')
        data=urllib.parse.urlencode(dict(studentId=username,password=password,captchaId=challenge['id'],
                                        captchaAnswer=captcha_answer(challenge['id']))).encode()
        try: response=self.opener.open(BASE+'login',data,timeout=15)
        except urllib.error.HTTPError as e: response=e
        with response:
            body=json.load(response)
            check(response.status==expected and body['code']==('SUCCESS' if expected==200 else 'INVALID_CREDENTIALS'),'login')
            return body['data']


anon=Client();anon.get('academic','list',401)
Client().login('student',password='wrong',expected=401)
a=Client('admin');t=Client('teacher');other=Client('teacher2');student=Client('student')
student.get('enrollments','users',403)
student.post('academic','save',403)
t.get('academic','stats',403)
t.post('academic','fieldDelete',403,id='f1')
student.get('enrollments','select',400,courseId='c1')
check(len(student.get('enrollments','mine'))==0,'GET must not select')
rows=student.get('academic','list',size=100)['items']
check('c1' in [x['id'] for x in rows] and 'c2' not in [x['id'] for x in rows] and 'c3' not in [x['id'] for x in rows],'student course scope')
check(len(t.get('academic','list',q='大学英语')['items'])==0,'teacher ownership filter')
check('password' not in json.dumps(a.get('enrollments','users')),'never expose passwords')

def account(n,major='major1',grade=2024):
    username=PREFIX+'_'+str(n)
    a.post('enrollments','createUser',username=username,password='123456',realName='测试学生 '+str(n),role='STUDENT',majorId=major,grade=grade)
    return Client(username)

def course(name,cap=10,day=6,start=1,end=2,**kw):
    params=dict(name=PREFIX+name,teacherId='u2',capacity=cap,status='OPEN',category='GENERAL',location='测试教室',dayOfWeek=day,startPeriod=start,endPeriod=end,field_f1='科学精神')
    params.update(kw)
    return a.post('academic','save',**params)

def save(c,expected=200,**kw):
    params={k:c[k] for k in ['id','name','teacherId','capacity','status','category','location','dayOfWeek','startPeriod','endPeriod']}
    params['grade']=c['grade'] or '';params['majorId']=c['majorId'];params['nature']=c['nature']
    params.update({'field_'+f['fieldId']:f['value'] for f in c['fields']});params.update(kw)
    return a.post('academic','save',expected,**params)

def select(u,c,expected=200):return u.post('enrollments','select',expected,courseId=c['id'])
def drop(u,c):return u.post('enrollments','drop',courseId=c['id'])
def mine(u,c):return [e for e in u.get('enrollments','mine') if e['id']==c['id']]

u,v,w=account(1),account(2),account(3)
c=course('候补验证',cap=1)
check(select(u,c)['status']=='CONFIRMED','initial seat')
check(select(v,c)['position']==1,'first waitlist position')
check(select(w,c)['position']==2,'FIFO position')
select(v,c,400)
a.post('academic','delete',400,id=c['id'])
other.get('academic','roster',403,id=c['id'])
other.post('academic','delete',403,id=c['id'])
select(u,{'id':'missing'},404)
conflict=course('冲突课',cap=10)
select(u,conflict,400)
# 等候者选上另一门同时间课程后，递补时重新检查冲突，跳过后继续递补。
select(v,conflict)
drop(u,c)
check(mine(v,c)[0]['enrollmentStatus']=='FAILED','late conflict on promotion')
check(mine(w,c)[0]['enrollmentStatus']=='CONFIRMED','skip invalid waiter and promote next')
save(c,capacity=1)
# 改时间不得使已有学生与其他已选课程冲突。
second=course('另一时段',day=7,start=3,end=4)
select(w,second)
save(second,400,dayOfWeek=6,startPeriod=1,endPeriod=2)
# 专业、年级范围调整取消不再符合条件的选课。
result=save(c,grade=2023)
check(result['removedStudentCount']==1,'scope change count')
check(mine(w,c)[0]['enrollmentStatus']=='FAILED','scope change notification')
select(w,result,400)
closed=course('关闭课',status='CLOSED');select(u,closed,400)
# 候补、扩容、关闭再打开。
capacity=course('扩容',cap=1,day=6,start=5,end=6)
select(u,capacity);select(v,capacity);select(w,capacity)
save(capacity,400,capacity=0)
capacity=save(capacity,capacity=3)
check(capacity['enrolledCount']==3 and capacity['waitingCount']==0,'capacity expansion promotes all')
save(capacity,400,capacity=2)
# 同一账号并发提交必须只有一次成功。
dup=course('并发重复',day=7,start=7,end=8)
def duplicate(_):
    data=urllib.parse.urlencode(dict(action='select',courseId=dup['id'])).encode()
    cookie='; '.join(f'{x.name}={x.value}' for x in u.jar)
    req=urllib.request.Request(BASE+'enrollments',data=data,headers={'Cookie':cookie})
    try:r=urllib.request.urlopen(req,timeout=15)
    except urllib.error.HTTPError as e:r=e
    return r.code,json.load(r)
with concurrent.futures.ThreadPoolExecutor(max_workers=10) as pool:results=list(pool.map(duplicate,range(10)))
check(sum(code==200 for code,_ in results)==1 and all(code in (200,400) for code,_ in results),'concurrent duplicate prevention')
# 60 人并发抢 10 个名额，后续一次扩容递补 50 人。
people=[account('race'+str(i)) for i in range(60)]
race=course('并发抢课',cap=10,day=7,start=11,end=12)
with concurrent.futures.ThreadPoolExecutor(max_workers=20) as pool:
    results=list(pool.map(lambda x:select(x,race),people))
check(sum(x['status']=='CONFIRMED' for x in results)==10,'no overbooking')
check(sum(x['status']=='WAITING' for x in results)==50,'all remaining requests waitlisted')
race=save(race,capacity=60)
check(race['enrolledCount']==60 and race['waitingCount']==0,'bulk promotion')
# 更大候补队列：确保没有“最多递补 50 人”的遗漏。
large=course('超过50递补',cap=1,day=6,start=11,end=12)
with concurrent.futures.ThreadPoolExecutor(max_workers=20) as pool:list(pool.map(lambda x:select(x,large),people))
large=save(large,capacity=60)
check(large['enrolledCount']==60 and large['waitingCount']==0,'promote more than 50')
# 专业课教师学院、必填字段和完整时间验证。
invalid=dict(name=PREFIX+'bad',teacherId='u3',capacity=1,status='OPEN',category='MAJOR',majorId='major1',nature='REQUIRED')
a.post('academic','save',400,**invalid)
a.post('academic','save',400,name='bad',teacherId='u2',capacity=1,status='OPEN',category='GENERAL')
a.post('academic','save',400,name='bad',teacherId='u2',capacity=1,status='OPEN',category='GENERAL',field_f1='不合法')
a.post('academic','save',400,name='bad',teacherId='u2',capacity=1,status='OPEN',category='GENERAL',field_f1='科学精神',dayOfWeek=1)
# 管理员账号/组织/字段 CRUD，检查引用保护和 JSON 特殊字符。
a.post('enrollments','createUser',400,username=PREFIX,password='123456',realName='管理员',role='ADMIN')
a.post('academic','collegeDelete',400,id='college1');a.post('academic','majorDelete',400,id='major1');a.post('academic','fieldDelete',400,id='f1')
a.post('academic','collegeSave',name=PREFIX+'学院')
meta=a.get('academic','meta');college=next(x for x in meta['colleges'] if x['name']==PREFIX+'学院')
a.post('academic','majorSave',name=PREFIX+'专业',collegeId=college['id'])
meta=a.get('academic','meta');major=next(x for x in meta['colleges'] if x['id']==college['id'])['majors'][0]
a.post('academic','majorSave',id=major['id'],name='更新专业',collegeId=college['id'])
a.post('academic','majorDelete',id=major['id']);a.post('academic','collegeDelete',id=college['id'])
a.post('academic','fieldSave',name=PREFIX+'字段 "\n<测试>',fieldType='SELECT',required='false',options='甲\n乙')
f=next(f for f in a.get('academic','meta')['fields'] if f['name'].startswith(PREFIX+'字段'))
a.post('academic','fieldSave',id=f['id'],name=f['name'],fieldType='TEXT',required='false')
a.post('academic','fieldDelete',id=f['id'])
# 删除没有活动学生的课程后，退课历史仍可读取。
history=course('可删除历史',day=7,start=9,end=10);select(u,history);drop(u,history)
a.post('academic','delete',id=history['id']);check(mine(u,history)[0]['enrollmentStatus']=='DROPPED','history survives course deletion')
# CORS 只允许指定前端，拒绝其他来源的修改请求。
req=urllib.request.Request(BASE+'academic?action=meta',headers={'Origin':'http://127.0.0.1:5173'})
try:r=urllib.request.urlopen(req)
except urllib.error.HTTPError as e:r=e
check(r.headers.get('Access-Control-Allow-Origin')=='http://127.0.0.1:5173' and r.headers.get('Access-Control-Allow-Credentials')=='true','credentialed CORS')
req=urllib.request.Request(BASE+'enrollments',data=b'action=login&username=admin&password=123456',headers={'Origin':'http://evil.example'})
try:r=urllib.request.urlopen(req)
except urllib.error.HTTPError as e:r=e
check(r.code==403,'reject foreign origin')
old_cookie=list(u.jar)[0].value;u.login(PREFIX+'_1');check(list(u.jar)[0].value!=old_cookie,'session id rotated')
u.post('enrollments','logout');u.get('enrollments','me',401)
print(f'PASS: {checks} checks; 60 concurrent students; no overbooking; FIFO/late conflicts; promotion >50. Prefix={PREFIX}')
