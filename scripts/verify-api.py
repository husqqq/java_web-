"""在已部署且已初始化为统一数据的实例上运行，只读账号与课程。"""
import http.client
import json
import sys
from http.cookies import SimpleCookie
from urllib.parse import urlencode, urlsplit

base = urlsplit(sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8080/course-system")
form_type = "application/x-www-form-urlencoded; charset=UTF-8"


def request(route, status, code, *, body=None, content_type=form_type, session=None):
    connection_class = http.client.HTTPSConnection if base.scheme == "https" else http.client.HTTPConnection
    conn = connection_class(base.hostname, base.port, timeout=10)
    headers = {}
    if session:
        headers["Cookie"] = "JSESSIONID=" + session
    if body is not None and content_type:
        headers["Content-Type"] = content_type
    try:
        conn.request("GET" if body is None else "POST", base.path.rstrip("/") + "/api/" + route,
                     body=body, headers=headers)
        response = conn.getresponse()
        assert response.status == status, (route, response.status, status)
        assert response.getheader("Cache-Control") == "no-store"
        assert response.getheader("Content-Type").lower().replace(" ", "") == "application/json;charset=utf-8"
        payload = json.loads(response.read().decode("utf-8"))
        assert set(payload) == {"code", "message", "data"} and payload["code"] == code
        assert isinstance(payload["message"], str)
        if status != 200:
            assert payload["data"] is None
        cookies = SimpleCookie(response.getheader("Set-Cookie", ""))
        sid = cookies["JSESSIONID"].value if "JSESSIONID" in cookies else None
        return payload["data"], sid
    finally:
        conn.close()


def login(sid="20260001", password="demo123", session=None):
    return request("login", 200, "SUCCESS", body=urlencode({"studentId": sid, "password": password}),
                   session=session)


if __name__ == "__main__":
    assert request("courses?studentId=20260001", 401, "UNAUTHORIZED") == (None, None)
    student, first = login()
    assert first and student == {"studentId": "20260001", "studentName": "张三"}
    student, second = login("20260002", "demo456", first)
    assert second and second != first and student == {"studentId": "20260002", "studentName": "李四"}
    request("courses", 401, "UNAUTHORIZED", session=first)
    data, _ = request("courses", 200, "SUCCESS", session=second)
    fields = ("courseId", "courseName", "teacherName", "credits", "capacity", "remaining")
    expected = [
        ("CS001", "Web应用开发", "王老师", 3, 40, 15),
        ("CS002", "计算机网络", "李老师", 4, 50, 8),
        ("CS004", "操作系统", "刘老师", 4, 60, 20),
    ]
    assert data == [dict(zip(fields, row)) for row in expected]
    assert all(type(course[key]) is int for course in data for key in fields[3:])
    for sid, password in [("20260001", "wrong"), ("99999999", "demo123"),
                          ("20260001 ", "demo123"), ("20260001", "Demo123"), ("20260001", "demo123 ")]:
        request("login", 401, "INVALID_CREDENTIALS", session=second,
                body=urlencode({"studentId": sid, "password": password}))
        request("courses", 401, "UNAUTHORIZED", session=second)
    for body, media, route in [
        ("studentId=20260001", form_type, "login"),
        ("password=demo123", form_type, "login"),
        ("studentId=++&password=demo123", form_type, "login"),
        ("studentId=20260001&password=", form_type, "login"),
        ("studentId=20260001&studentId=20260002&password=demo123", form_type, "login"),
        ("studentId=20260001&password=x&password=y", form_type, "login"),
        ("studentId=20260001&password=demo123", None, "login"),
        ("{}", "application/json", "login"),
        ("studentId=20260001&password=demo123", form_type, "login?extra=1"),
    ]:
        _, session = login()
        request(route, 400, "INVALID_PARAMETER", body=body, content_type=media, session=session)
        request("courses", 401, "UNAUTHORIZED", session=session)
    print("通过：两个账号、课程数据与顺序、错误及重复参数、会话轮换及失效、JSON 与响应头")
