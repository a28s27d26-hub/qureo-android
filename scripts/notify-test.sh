#!/usr/bin/env bash
# Creates (or reuses) a test account, then opens a new chapter for it.
# The site sends the "فصل جديد اتفتح" push the moment that call lands.
set -uo pipefail

MODE="${1:-unlock}"
CODE="${2:-900000321}"
TARGET="${3:-9}"

python3 - "$CODE" "$MODE" "$TARGET" <<'PY'
import json, os, sys, urllib.request, urllib.error

code = sys.argv[1]
mode = sys.argv[2] if len(sys.argv) > 2 else 'unlock'
target = int(sys.argv[3]) if len(sys.argv) > 3 else 9
base = 'https://qureo-portal.vercel.app'
password = os.environ.get('ADMIN_PASS', '')
if not password:
    print('no ADMIN_PASS, skipping the notification trigger')
    raise SystemExit(0)

def call(path, payload=None, cookie=None):
    data = json.dumps(payload).encode() if payload is not None else None
    req = urllib.request.Request(base + path, data=data, method='POST' if data else 'GET')
    if data:
        req.add_header('Content-Type', 'application/json')
    if cookie:
        req.add_header('Cookie', cookie)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            body = r.read().decode()
            return r.status, dict(r.headers), json.loads(body) if body.strip() else {}
    except urllib.error.HTTPError as e:
        body = e.read().decode()
        try:
            return e.code, dict(e.headers), json.loads(body)
        except Exception:
            return e.code, dict(e.headers), {'raw': body[:200]}

status, headers, _ = call('/api/admin/login', {'password': password})
if status != 200:
    print('admin login failed', status)
    raise SystemExit(0)
cookie = (headers.get('Set-Cookie') or '').split(';')[0]
print('admin session ok')

status, _, data = call('/api/admin/users', {'account': code, 'unlockedTo': 5}, cookie)
user_id = ''
if status in (200, 201):
    user_id = str((data.get('user') or {}).get('id') or '')
    print('created test account', code, 'id', user_id)
else:
    print('create said', status, str(data)[:120])

if not user_id:
    req = urllib.request.Request(base + '/api/admin/users')
    req.add_header('Cookie', cookie)
    with urllib.request.urlopen(req, timeout=30) as r:
        listing = json.load(r)
    for user in listing.get('users', []):
        if str(user.get('code') or user.get('account') or '') == code:
            user_id = str(user.get('id'))
            break
    print('found existing account id', user_id)

if not user_id:
    print('no test account, cannot trigger the notification')
    raise SystemExit(0)

if mode == 'create':
    print('test account ready, id', user_id)
    raise SystemExit(0)

status, _, data = call('/api/admin/users/%s/unlock' % user_id, {'unlockedTo': target}, cookie)
print('unlock ->', status, str(data)[:120])
PY
