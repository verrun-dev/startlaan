#!/usr/bin/env python3
"""Create one synthetic case on a fresh, disposable Startlån Compose stack."""
import json
import re
import sys
import time
from urllib.error import HTTPError
from urllib.request import HTTPRedirectHandler, HTTPCookieProcessor, ProxyHandler, Request, build_opener


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


def check(ok, message):
    if not ok:
        raise SystemExit("Compose smoke failed: " + message)


def session(base):
    # Separate cookies per user. Never send demo data through a proxy or follow a redirect.
    client = build_opener(ProxyHandler({}), NoRedirect(), HTTPCookieProcessor())

    def request(path, body=None, *, method=None, headers=None, expected=(200,)):
        data = json.dumps(body).encode() if body is not None else None
        req = Request(base + path, data, headers or {}, method=method)
        if data is not None:
            req.add_header("Content-Type", "application/json")
        try:
            response = client.open(req, timeout=15)
        except HTTPError as error:
            response = error
        with response:
            route = path.split("/")[:3]
            check(response.status in expected, f"{req.get_method()} {'/'.join(route)} returned HTTP {response.status}")
            if response.status >= 400:
                return None
            return json.load(response) if path.startswith("/api/") else response.read()

    return request


def smoke(base):
    resident, local, other = (session(base) for _ in range(3))
    html = resident("/")
    script = re.search(rb'src="(/assets/[\w.-]+\.js)"', html)
    check(b'id="root"' in html and script, "missing packaged frontend")
    bundle = resident(script.group(1).decode())
    check(bundle and not bundle.lstrip().startswith(b"<"), "missing JavaScript bundle")
    contract = resident("/openapi/startlaan.yaml")
    check(contract.startswith(b"openapi:") and b"/api/applications:" in contract, "missing API contract")

    citizen = "applicant-11"
    users = ((resident, citizen), (local, "officer-bergen"), (other, "officer-trondheim"))
    for client, profile in users:
        client("/api/session", {"profileId": profile})
    for client, profile in users:
        check(client("/api/session")["active"]["id"] == profile, "session isolation")

    headers = {"X-Profile": citizen}
    form = {"household": {"adults": 1, "children": 0, "housing": "Leier"},
            "finances": {"income": 39000, "expenses": 18000, "debt": 0, "requested": 1600000},
            "motivation": "Fiktiv søknad for lokal testing."}
    draft = {"version": 0, "step": 2, "fields": {"motivation": form["motivation"]}, "images": []}
    saved = resident("/api/draft", draft, method="PUT", headers=headers)
    check(saved["version"] > 0 and saved["fields"] == draft["fields"]
          and resident("/api/draft", headers=headers) == saved, "draft persistence")
    local("/api/draft", headers=headers, expected=(403,))

    receipt = resident("/api/applications", form, expected=(202,),
                       headers={**headers, "X-Draft-Version": str(saved["version"])})
    path = "/api/cases/" + receipt["id"]
    deadline = time.monotonic() + 30
    while True:
        case = resident(path, expected=(200, 404))
        if case is not None:
            break
        check(time.monotonic() < deadline, "registration timed out")
        time.sleep(0.25)
    check(case["id"] == receipt["id"] and case["status"] == "RECEIVED"
          and case["motivation"] == form["motivation"], "registered case")
    check(resident("/api/draft", headers=headers)["version"] == 0, "draft cleanup")
    check(local(path)["id"] == receipt["id"], "municipal case access")
    other(path, expected=(404,))
    other(path + "/contact", expected=(404,))
    resident(path + "/contact", expected=(403,))
    contact = local(path + "/contact")
    check(contact == {"epost": "ida.solberg@example.invalid", "telefon": "+47 00 00 00 11"}, "contact lookup")


if __name__ == "__main__":
    match = len(sys.argv) == 2 and re.fullmatch(r"http://127\.0\.0\.1:([1-9][0-9]{0,4})/?", sys.argv[1])
    if not match or int(match.group(1)) > 65535:
        raise SystemExit("Usage: python3 scripts/smoke-compose.py http://127.0.0.1:<port>")
    try:
        smoke(sys.argv[1].rstrip("/"))
    except Exception as error:
        # Exceptions may contain response data, identifiers or cookies.
        raise SystemExit(f"Compose smoke failed ({type(error).__name__})") from None
    print("Compose smoke passed. Frontend, API, sessions, drafts, registration, access and contacts checked.")
