#!/usr/bin/env python3
"""Create the first application administrator in an initialized database."""

import argparse
import base64
import getpass
import hashlib
import os
import re
import secrets
import subprocess


def main():
    parser = argparse.ArgumentParser(description="在已启动初始化的选课库中创建首个管理员")
    parser.add_argument("username")
    parser.add_argument("--host", default=os.environ.get("PGHOST", "127.0.0.1"))
    parser.add_argument("--port", default=os.environ.get("PGPORT", "5433"))
    parser.add_argument("--database", default=os.environ.get("PGDATABASE", "xuanke"))
    parser.add_argument("--db-user", default=os.environ.get("PGUSER", "xuanke"))
    args = parser.parse_args()
    if not re.fullmatch(r"[A-Za-z0-9_]{3,32}", args.username):
        parser.error("用户名需为 3–32 位字母、数字或下划线")
    password = getpass.getpass("管理员密码：")
    if not 6 <= len(password.encode("utf-16-le")) // 2 <= 64:
        parser.error("密码需为 6–64 位")
    if password != getpass.getpass("再次输入管理员密码："):
        parser.error("两次输入的密码不一致")

    salt = secrets.token_bytes(16)
    digest = hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt, 600_000)
    password_hash = ":".join(base64.b64encode(part).decode("ascii") for part in (salt, digest))
    sql = f"""
\\set VERBOSITY terse
BEGIN;
SELECT pg_advisory_xact_lock(1263424597, 1);
WITH created AS (
    INSERT INTO xuanke_servlet.users (id, username, password_hash, name, role, grade)
    SELECT nextval('xuanke_servlet.app_id_seq')::text, '{args.username}',
           '{password_hash}', '{args.username}', 'ADMIN', 0
    WHERE NOT EXISTS (SELECT FROM xuanke_servlet.users WHERE role = 'ADMIN')
    ON CONFLICT (username) DO NOTHING
    RETURNING 1
)
SELECT EXISTS (SELECT FROM created) AS created \\gset
COMMIT;
\\if :created
\\echo 管理员已创建。
\\else
\\echo 已存在管理员或用户名已被使用。
\\endif
"""
    return subprocess.run(
        ["psql", "-X", "-q", "-v", "ON_ERROR_STOP=1", "-h", args.host, "-p", args.port,
         "-U", args.db_user, "-d", args.database],
        input=sql, text=True,
    ).returncode


if __name__ == "__main__":
    raise SystemExit(main())
