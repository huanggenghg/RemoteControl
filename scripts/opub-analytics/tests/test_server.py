#!/usr/bin/env python3
"""Unit and HTTP tests for the opub.cn analytics service (stdlib only)."""

import datetime
import http.client
import json
import os
import shutil
import sqlite3
import sys
import tempfile
import threading
import time
import unittest


HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, ROOT)

import server  # noqa: E402


TZ = datetime.timezone(datetime.timedelta(hours=8))
UA_DESKTOP = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/155.0.0.0 Safari/537.36"
)
UA_ANDROID = (
    "Mozilla/5.0 (Linux; Android 16; V2505A Build/BP2A.250605.031.A3_V000L1) "
    "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/155.0.0.0 Mobile Safari/537.36"
)
UA_OTHER = (
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 "
    "(KHTML, like Gecko) Version/19.0 Safari/605.1.15"
)
UA_BOT = "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)"
UA_HEADLESS = UA_DESKTOP.replace("Chrome/155.0.0.0", "HeadlessChrome/155.0.0.0")
UA_CURL = "curl/8.23.0"
UA_VIVO = (
    "com.vivo.browser/70320000 (Linux; U; Android 16; zh_CN; V2505A; "
    "Build/BP2A.250605.031.A3_V000L1; Cronet/146.0.7680.178)"
)
SECRET = b"unit-test-secret-" + b"x" * 40


def epoch(text):
    return int(datetime.datetime.strptime(text, "%Y-%m-%d %H:%M").replace(tzinfo=TZ).timestamp())


class AnalyticsDataTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="opub-analytics-test-")
        self.db = os.path.join(self.tmp, "analytics.sqlite3")
        self.install = epoch("2026-12-20 10:00")
        server.init_db(self.db, now=self.install)

    def tearDown(self):
        shutil.rmtree(self.tmp, ignore_errors=True)

    def store(self, event, ip, ua, when, limiter=None):
        return server.record_event(self.db, SECRET, event, ip, ua, now=when, limiter=limiter)

    def test_totals_daily_breakdowns_and_uv(self):
        day1 = epoch("2026-12-20 11:00")
        day2 = epoch("2026-12-21 09:00")
        day3 = epoch("2026-12-26 15:00")
        home = {"type": "pageview", "page": "home"}
        autoclick = {"type": "pageview", "page": "autoclick"}
        guide = {"type": "pageview", "page": "autoclick_guide"}
        privacy = {"type": "pageview", "page": "autoclick_privacy"}
        apk = {
            "type": "download",
            "page": "autoclick",
            "file": "AutoClick-1.0.2-beta-offline.apk",
        }
        zip_file = {
            "type": "download",
            "page": "autoclick",
            "file": "AutoClick-1.0.2-beta.zip",
        }

        self.assertEqual(self.store(home, "1.1.1.1", UA_DESKTOP, day1), (True, "stored"))
        self.assertEqual(self.store(home, "1.1.1.1", UA_DESKTOP, day1 + 20), (True, "stored"))
        self.assertEqual(self.store(autoclick, "1.1.1.1", UA_DESKTOP, day1 + 21), (True, "stored"))
        self.assertEqual(self.store(apk, "1.1.1.1", UA_DESKTOP, day1 + 22), (True, "stored"))

        self.assertEqual(self.store(home, "2.2.2.2", UA_ANDROID, day2), (True, "stored"))
        self.assertEqual(self.store(guide, "2.2.2.2", UA_ANDROID, day2 + 1), (True, "stored"))
        self.assertEqual(self.store(zip_file, "2.2.2.2", UA_ANDROID, day2 + 2), (True, "stored"))
        self.assertEqual(self.store(apk, "2.2.2.2", UA_ANDROID, day2 + 3), (True, "stored"))

        self.assertEqual(self.store(autoclick, "3.3.3.3", UA_ANDROID, day3), (True, "stored"))
        self.assertEqual(self.store(privacy, "3.3.3.3", UA_ANDROID, day3 + 1), (True, "stored"))
        self.assertEqual(self.store(apk, "3.3.3.3", UA_ANDROID, day3 + 2), (True, "stored"))

        self.assertEqual(self.store(home, "9.9.9.9", UA_BOT, day3), (False, "bot"))
        self.assertEqual(self.store(home, "9.9.9.9", UA_HEADLESS, day3), (False, "bot"))
        self.assertEqual(self.store(home, "9.9.9.9", UA_CURL, day3), (False, "bot"))
        self.assertEqual(self.store(home, "9.9.9.9", "", day3), (False, "bot"))
        self.assertEqual(self.store({"type": "pageview", "page": "admin"}, "1.1.1.1", UA_DESKTOP, day3), (False, "invalid_event"))
        self.assertEqual(self.store({"type": "download", "page": "autoclick", "file": "../secret.apk"}, "1.1.1.1", UA_DESKTOP, day3), (False, "invalid_event"))
        self.assertEqual(self.store({"type": "download", "page": "home", "file": "AutoClick-1.0.2-beta-offline.apk"}, "1.1.1.1", UA_DESKTOP, day3), (False, "invalid_event"))
        self.assertEqual(self.store({"type": "download", "page": "autoclick", "file": "SHA256SUMS"}, "1.1.1.1", UA_DESKTOP, day3), (False, "invalid_event"))

        today = server.get_stats(self.db, "today", now=day3 + 100)
        self.assertEqual(today["totals"]["pv"], 2)
        self.assertEqual(today["totals"]["autoclick_pv"], 1)
        self.assertEqual(today["totals"]["autoclick_uv"], 1)
        self.assertEqual(today["totals"]["downloads_apk"], 1)
        self.assertEqual(today["totals"]["downloads_zip"], 0)
        self.assertEqual(today["range"]["from"], "2026-12-26")
        self.assertEqual(len(today["daily"]), 1)

        week = server.get_stats(self.db, "7d", now=day3 + 100)
        self.assertEqual(week["range"]["from"], "2026-12-20")
        self.assertEqual(week["range"]["to"], "2026-12-26")
        self.assertEqual(len(week["daily"]), 7)
        self.assertEqual(
            {k: week["totals"][k] for k in ("pv", "uv", "home_pv", "home_uv", "autoclick_pv", "autoclick_uv", "downloads", "downloads_apk", "downloads_zip")},
            {
                "pv": 7,
                "uv": 3,
                "home_pv": 3,
                "home_uv": 2,
                "autoclick_pv": 2,
                "autoclick_uv": 2,
                "downloads": 4,
                "downloads_apk": 3,
                "downloads_zip": 1,
            },
        )
        pages = {item["key"]: item for item in week["pages"]}
        self.assertEqual(pages["home"]["pv"], 3)
        self.assertEqual(pages["home"]["uv"], 2)
        self.assertEqual(pages["autoclick_guide"]["pv"], 1)
        self.assertEqual(pages["autoclick_privacy"]["pv"], 1)
        self.assertEqual(
            [(item["file"], item["count"]) for item in week["downloads_by_file"]],
            [
                ("AutoClick-1.0.2-beta-offline.apk", 3),
                ("AutoClick-1.0.2-beta.zip", 1),
            ],
        )
        daily = {item["day"]: item for item in week["daily"]}
        self.assertEqual(daily["2026-12-20"]["home_pv"], 2)
        self.assertEqual(daily["2026-12-20"]["home_uv"], 1)
        self.assertEqual(daily["2026-12-20"]["pv"], 3)
        self.assertEqual(daily["2026-12-21"]["pv"], 2)
        self.assertEqual(daily["2026-12-21"]["uv"], 1)
        self.assertEqual(daily["2026-12-21"]["downloads"], 2)
        self.assertEqual(daily["2026-12-22"]["pv"], 0)
        self.assertEqual(daily["2026-12-26"]["guide_pv"], 0)
        self.assertEqual(daily["2026-12-26"]["privacy_pv"], 1)

        thirty = server.get_stats(self.db, "30d", now=day3 + 100)
        self.assertEqual(thirty["range"]["from"], "2026-11-27")
        self.assertEqual(len(thirty["daily"]), 30)
        self.assertEqual(thirty["totals"]["pv"], 7)

        all_time = server.get_stats(self.db, "all", now=day3 + 100)
        self.assertEqual(all_time["since"], "2026-12-20")
        self.assertEqual(all_time["range"]["from"], "2026-12-20")
        self.assertEqual(all_time["totals"]["pv"], 7)
        with self.assertRaises(ValueError):
            server.get_stats(self.db, "forever")

    def test_visitor_hash_is_pseudonymous_and_stable(self):
        first = server.visitor_id(SECRET, "1.2.3.4", UA_DESKTOP)
        second = server.visitor_id(SECRET, "1.2.3.4", UA_DESKTOP)
        other_ip = server.visitor_id(SECRET, "1.2.3.5", UA_DESKTOP)
        other_ua = server.visitor_id(SECRET, "1.2.3.4", UA_OTHER)
        self.assertEqual(first, second)
        self.assertNotEqual(first, other_ip)
        self.assertNotEqual(first, other_ua)
        self.assertEqual(len(first), 32)
        self.assertNotIn("1.2.3.4", first)
        self.store({"type": "pageview", "page": "home"}, "203.0.113.77", UA_DESKTOP, epoch("2026-12-20 12:00"))
        conn = sqlite3.connect(self.db)
        try:
            record = conn.execute("SELECT visitor FROM pageviews").fetchone()[0]
        finally:
            conn.close()
        self.assertNotEqual(record, "203.0.113.77")
        for name in ("analytics.sqlite3", "analytics.sqlite3-wal"):
            path = os.path.join(self.tmp, name)
            if os.path.exists(path):
                with open(path, "rb") as stream:
                    self.assertNotIn(b"203.0.113.77", stream.read())

    def test_rate_limiter(self):
        limiter = server.RateLimiter(limit=2, window=60)
        self.assertTrue(limiter.allow("1.1.1.1", 1000))
        self.assertTrue(limiter.allow("1.1.1.1", 1001))
        self.assertFalse(limiter.allow("1.1.1.1", 1002))
        self.assertTrue(limiter.allow("2.2.2.2", 1002))
        self.assertTrue(limiter.allow("1.1.1.1", 1061))

    def test_secret_creation_and_reuse(self):
        path = os.path.join(self.tmp, "nested", "secret")
        first = server.ensure_secret(path)
        second = server.ensure_secret(path)
        self.assertEqual(first, second)
        self.assertGreaterEqual(len(first), 32)
        if os.name != "nt":
            self.assertEqual(os.stat(path).st_mode & 0o777, 0o600)

    def test_bot_detection(self):
        self.assertFalse(server.is_bot(UA_DESKTOP))
        self.assertFalse(server.is_bot(UA_ANDROID))
        self.assertFalse(server.is_bot(UA_OTHER))
        self.assertFalse(server.is_bot(UA_VIVO))
        self.assertTrue(server.is_bot(UA_BOT))
        self.assertTrue(server.is_bot(UA_HEADLESS))
        self.assertTrue(server.is_bot(UA_CURL))
        self.assertTrue(server.is_bot("Mozilla/5.0"))
        self.assertTrue(server.is_bot(""))
        self.assertTrue(server.is_bot(UA_DESKTOP + " AnalyticsVerification"))


class AnalyticsHTTPTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="opub-analytics-http-")
        self.db = os.path.join(self.tmp, "analytics.sqlite3")
        self.dashboard = os.path.join(ROOT, "dashboard.html")
        server.init_db(self.db)
        self.httpd = server.ThreadingHTTPServer(("127.0.0.1", 0), server.AnalyticsHandler)
        self.httpd.db_path = self.db
        self.httpd.dashboard_path = self.dashboard
        self.httpd.allowed_origins = frozenset(("https://opub.cn", "https://www.opub.cn"))
        self.httpd.secret = SECRET
        self.httpd.limiter = server.RateLimiter(limit=1000)
        self.port = self.httpd.server_address[1]
        self.thread = threading.Thread(target=self.httpd.serve_forever, kwargs={"poll_interval": 0.05})
        self.thread.daemon = True
        self.thread.start()

    def tearDown(self):
        self.httpd.shutdown()
        self.thread.join(timeout=5)
        self.httpd.server_close()
        shutil.rmtree(self.tmp, ignore_errors=True)

    def request(self, method, path, body=None, headers=None):
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        try:
            conn.request(method, path, body=body, headers=headers or {})
            response = conn.getresponse()
            data = response.read()
            return response.status, dict(response.getheaders()), data
        finally:
            conn.close()

    def collect_headers(self, origin="https://opub.cn", ua=UA_DESKTOP, content_type="text/plain;charset=UTF-8"):
        headers = {"Content-Type": content_type, "User-Agent": ua, "X-Real-IP": "198.51.100.8"}
        if origin is not None:
            headers["Origin"] = origin
        return headers

    def post_event(self, event, headers=None):
        body = json.dumps(event).encode("utf-8")
        return self.request("POST", "/api/collect", body=body, headers=headers or self.collect_headers())

    def stats(self, range_key="today"):
        status, _headers, data = self.request("GET", "/api/stats?range=" + range_key)
        self.assertEqual(status, 200)
        return json.loads(data.decode("utf-8"))

    def test_page_and_download_flow_and_filtering(self):
        status, _headers, _body = self.request("GET", "/")
        self.assertEqual(status, 200)
        status, _headers, _body = self.request("HEAD", "/")
        self.assertEqual(status, 200)
        self.assertEqual(self.stats()["totals"]["pv"], 0)

        status, headers, body = self.post_event({"type": "pageview", "page": "home"})
        self.assertEqual((status, body), (204, b""))
        self.assertEqual(self.stats()["totals"]["home_pv"], 1)
        self.assertEqual(self.stats()["totals"]["home_uv"], 1)

        status, _, _ = self.post_event({"type": "download", "page": "autoclick", "file": "AutoClick-1.0.2-beta-offline.apk"})
        self.assertEqual(status, 204)
        stats = self.stats()
        self.assertEqual(stats["totals"]["downloads_apk"], 1)
        self.assertEqual(stats["downloads_by_file"][0]["file"], "AutoClick-1.0.2-beta-offline.apk")

        for event in (
            {"type": "pageview", "page": "home"},
            {"type": "pageview", "page": "bogus"},
            {"type": "download", "page": "autoclick", "file": "malware.exe"},
        ):
            status, _, _ = self.post_event(event, self.collect_headers(ua=UA_BOT))
            self.assertEqual(status, 204)
        self.assertEqual(self.stats()["totals"]["home_pv"], 1)
        self.assertEqual(self.stats()["totals"]["downloads"], 1)

        # A browser-origin POST is accepted, a third-party Origin is rejected.
        status, _, _ = self.post_event({"type": "pageview", "page": "autoclick"})
        self.assertEqual(status, 204)
        status, _, _ = self.post_event({"type": "pageview", "page": "home"}, self.collect_headers(origin="https://evil.example"))
        self.assertEqual(status, 403)
        status, _, _ = self.post_event({"type": "pageview", "page": "home"}, self.collect_headers(origin=None))
        self.assertEqual(status, 403)
        referer_headers = self.collect_headers(origin=None)
        referer_headers["Referer"] = "https://opub.cn/autoclick/"
        status, _, _ = self.post_event({"type": "pageview", "page": "home"}, referer_headers)
        self.assertEqual(status, 204)
        self.assertEqual(self.stats()["totals"]["home_pv"], 2)

    def test_invalid_requests_and_routes(self):
        status, _, _ = self.request("POST", "/api/collect", body=b"{", headers=self.collect_headers())
        self.assertEqual(status, 400)
        status, _, _ = self.post_event({"type": "pageview", "page": "home"}, self.collect_headers(content_type="application/x-www-form-urlencoded"))
        self.assertEqual(status, 415)
        status, _, _ = self.request("POST", "/api/collect", body=b"x" * 3000, headers=self.collect_headers())
        self.assertEqual(status, 413)
        status, _, data = self.request("GET", "/api/stats?range=forever")
        self.assertEqual(status, 400)
        self.assertIn("error", json.loads(data.decode("utf-8")))
        for path in ("/api/../server.py", "/server.py", "/api/collect", "/api/unknown"):
            status, _, _ = self.request("GET", path)
            self.assertEqual(status, 404, path)
        status, _, _ = self.request("POST", "/api/other", body=b"{}", headers=self.collect_headers())
        self.assertEqual(status, 404)
        status, _, data = self.request("GET", "/healthz")
        self.assertEqual(status, 200)
        self.assertTrue(json.loads(data.decode("utf-8"))["ok"])

    def test_headers_and_health(self):
        status, headers, body = self.request("GET", "/")
        self.assertEqual(status, 200)
        self.assertIn("text/html", headers.get("Content-Type", ""))
        self.assertEqual(headers.get("Cache-Control"), "no-store")
        self.assertEqual(headers.get("X-Frame-Options"), "DENY")
        self.assertIn(b"opub", body)
        status, headers, _ = self.request("GET", "/api/stats?range=7d")
        self.assertEqual(headers.get("Cache-Control"), "no-store")
        self.assertIn("application/json", headers.get("Content-Type", ""))


if __name__ == "__main__":
    unittest.main(verbosity=2)
