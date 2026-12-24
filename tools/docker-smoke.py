"""Exercise the running local Docker stack over its public API (no extra packages)."""
import json
import secrets
from urllib.error import HTTPError
from urllib.request import Request, urlopen

BASE = "http://127.0.0.1:8998"
username = "smoke_" + secrets.token_hex(8)
password = secrets.token_urlsafe(24)

def request(method, path, payload=None, token=None, expected=200):
    headers = {"Accept": "application/json"}
    data = None
    if payload is not None:
        data = json.dumps(payload).encode()
        headers["Content-Type"] = "application/json"
    if token:
        headers["Authorization"] = "Bearer " + token
    try:
        with urlopen(Request(BASE + path, data=data, headers=headers, method=method), timeout=20) as response:
            assert response.status == expected, (path, response.status, expected)
            body = response.read()
            return json.loads(body) if body else None
    except HTTPError as error:
        if error.code == expected:
            return None
        raise AssertionError(f"{method} {path}: HTTP {error.code}, expected {expected}") from error

request("GET", "/actuator/health")
user = request("POST", "/users/register", {
    "username": username, "password": password, "email": f"{username}@example.test"
}, expected=201)
assert "password" not in user
uid = user["id"]
request("GET", f"/users/{uid}", expected=401)
request("POST", "/users/login", {"username": username, "password": "incorrect-password"}, expected=401)
token = request("POST", "/users/login", {"username": username, "password": password})["accessToken"]
assert request("GET", f"/users/orders/{uid}", token=token)["orders"] == []
order = request("POST", "/users/orders", {"productId": 101}, token=token, expected=201)
assert order["product"]["id"] == 101
assert order["status"] == "CREATED"
orders = request("GET", f"/users/orders/{uid}", token=token)
assert orders["userId"] == uid
assert any(item["orderId"] == order["orderId"] for item in orders["orders"])
request("GET", f"/users/orders/{uid + 1}", token=token, expected=403)
print("Docker end-to-end smoke test passed (registration, login, JWT relay, order persistence, and ownership).")

