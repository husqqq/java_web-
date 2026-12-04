"""仅供回归脚本使用。由测试库读取本次生成的验证码，继续验证真实登录流程。"""
import os
import subprocess


def captcha_answer(challenge_id):
    database = os.environ["XUANKE_TEST_DATABASE"]
    result = subprocess.run(
        ["psql", "-XAtq", "-v", "ON_ERROR_STOP=1", "-d", database, "-v", "captcha_id=" + challenge_id],
        input="SELECT answer FROM xuanke_servlet.login_captchas WHERE id = :'captcha_id';",
        text=True, capture_output=True, check=True,
    )
    answer = result.stdout.strip()
    if not answer:
        raise AssertionError("本次验证码未出现在指定的回归数据库中")
    return answer
