#!/usr/bin/env python3
"""Small Chrome DevTools client used by the emulator test.

The debug build enables WebView remote debugging, so the test can read the page
state (and sign in) the same way a user would, then check that the session
survives an app restart.
"""

import json
import os
import sys
import time
import urllib.request

import websocket

PORT = int(os.environ.get("CDP_PORT", "9222"))

STATE_JS = """(function(){
  var login = document.getElementById('screen-login');
  var admin = document.getElementById('screen-admin');
  var pass = document.getElementById('admin-pass');
  return JSON.stringify({
    url: location.href,
    ready: document.readyState,
    hasLoginForm: !!pass && !!login && !login.classList.contains('hidden'),
    loggedIn: !!admin && !admin.classList.contains('hidden'),
    title: document.title,
    text: (document.body ? document.body.innerText : '').slice(0, 240)
  });
})()"""


class DevToolsError(Exception):
    pass


def page_target():
    last_error = None
    for _ in range(45):
        try:
            with urllib.request.urlopen("http://127.0.0.1:%d/json" % PORT, timeout=5) as response:
                data = json.load(response)
            pages = [t for t in data if t.get("type") == "page" and t.get("webSocketDebuggerUrl")]
            if pages:
                return pages[0]
        except Exception as error:  # devtools may not be up yet
            last_error = error
        time.sleep(1)
    raise DevToolsError("no devtools page target: %s" % last_error)


def evaluate(expression, timeout=30):
    target = page_target()
    socket = websocket.create_connection(target["webSocketDebuggerUrl"], timeout=timeout)
    try:
        socket.send(json.dumps({
            "id": 1,
            "method": "Runtime.evaluate",
            "params": {"expression": expression, "returnByValue": True, "awaitPromise": True},
        }))
        deadline = time.time() + timeout
        while time.time() < deadline:
            message = json.loads(socket.recv())
            if message.get("id") != 1:
                continue
            if "error" in message:
                raise DevToolsError(str(message["error"]))
            result = message.get("result", {})
            if result.get("exceptionDetails"):
                raise DevToolsError(str(result["exceptionDetails"].get("text")))
            return result.get("result", {}).get("value")
        raise DevToolsError("devtools timeout")
    finally:
        socket.close()


def state():
    raw = evaluate(STATE_JS)
    return json.loads(raw) if raw else {}


def wait_ready(seconds=45):
    deadline = time.time() + seconds
    current = {}
    while time.time() < deadline:
        try:
            current = state()
        except DevToolsError:
            current = {}
        if current.get("ready") == "complete" and (current.get("hasLoginForm") or current.get("loggedIn")):
            return current
        time.sleep(2)
    return current


def do_login():
    password = os.environ.get("ADMIN_PASS", "")
    if not password:
        print("no ADMIN_PASS in the environment; skipping the sign-in step")
        return 0
    wait_ready()
    script = ("(function(){var p=document.getElementById('admin-pass');"
              "if(!p){return 'no-login-form';}"
              "p.value=%s;"
              "p.dispatchEvent(new Event('input',{bubbles:true}));"
              "var b=document.getElementById('admin-login-btn');"
              "if(!b){return 'no-login-button';}"
              "b.click();return 'clicked';})()" % json.dumps(password))
    print("login click: %s" % evaluate(script))
    deadline = time.time() + 45
    while time.time() < deadline:
        current = state()
        if current.get("loggedIn"):
            print("logged in: %s" % json.dumps(current, ensure_ascii=False))
            return 0
        time.sleep(2)
    print("login did not reach the admin screen: %s" % json.dumps(state(), ensure_ascii=False))
    return 1


def session_check(seconds=90):
    """The page shows its login screen until the session check comes back, so give a
    slow emulator time and one reload before calling the session lost."""
    current = wait_ready()
    deadline = time.time() + seconds
    reloaded = False
    while time.time() < deadline:
        if current.get("loggedIn") and not current.get("hasLoginForm"):
            print("after restart: %s" % json.dumps(current, ensure_ascii=False))
            print("session survived the restart")
            return 0
        if not reloaded and time.time() > deadline - seconds / 2:
            print("reloading once before giving up")
            evaluate("location.reload(); 'reloaded'")
            reloaded = True
            time.sleep(5)
        time.sleep(3)
        try:
            current = state()
        except DevToolsError:
            pass
    print("after restart: %s" % json.dumps(current, ensure_ascii=False))
    print("session did NOT survive the restart")
    return 1


def main():
    command = sys.argv[1] if len(sys.argv) > 1 else "state"
    try:
        if command == "state":
            print(json.dumps(state(), ensure_ascii=False))
            return 0
        if command == "wait-ready":
            print(json.dumps(wait_ready(), ensure_ascii=False))
            return 0
        if command == "login":
            return do_login()
        if command == "session-check":
            return session_check()
    except DevToolsError as error:
        print("devtools error: %s" % error)
        return 2
    print("unknown command: %s" % command)
    return 2


if __name__ == "__main__":
    sys.exit(main())
