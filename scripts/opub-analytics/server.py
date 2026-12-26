#!/usr/bin/env python3
"""First-party, cookie-less traffic analytics for opub.cn.

The service is intentionally small and uses only the Python standard library so
it can run on the existing ECS instance (Python 3.6+) without extra packages.
It is bound to localhost and published through nginx; admin pages are protected
by nginx Basic Auth. Only aggregate counters and salted visitor hashes are
stored, never raw IP addresses or user agents.
"""

import argparse
import collections
import datetime
import hashlib
import hmac
import ipaddress
import json
import os
import re
import secrets
import socketserver
import sqlite3
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, HTTPServer
from urllib.parse import parse_qs, urlsplit


VERSION = "1.0.0"
TZ = datetime.timezone(datetime.timedelta(hours=8))
MAX_BODY_BYTES = 2048

PAGES = collections.OrderedDict(
    [
        ("home", {"label": "官网首页", "path": "/"}),
        ("autoclick", {"label": "AutoClick 下载页", "path": "/autoclick/"}),
        ("autoclick_guide", {"label": "AutoClick 使用指南", "path": "/autoclick/guide/"}),
        ("autoclick_privacy", {"label": "AutoClick 隐私说明", "path": "/autoclick/privacy/"}),
    ]
)
AUTOCLICK_PAGES = frozenset(("autoclick", "autoclick_guide", "autoclick_privacy"))
FILE_RE = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._-]{0,120}\.(apk|zip)$", re.IGNORECASE)
BOT_RE = re.compile(
    r"(?:^|[^a-z])(?:bot|crawler|spider|slurp|scrapy)(?:[^a-z]|$)|"
    r"headless|phantomjs|selenium|playwright|puppeteer|lighthouse|"
    r"python-|python/|curl/|wget/|httpclient|okhttp|go-http-client|java/|libwww|"
    r"facebookexternalhit|bytespider|yandex|semrush|ahrefs|mj12|dataforseo|"
    r"petalbot|applebot|bingpreview|feedfetcher|uptime|monitor|checker|verifier|"
    r"analyticsverification",
    re.IGNORECASE,
)

SCHEMA = """
CREATE TABLE IF NOT EXISTS meta (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS pageviews (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    ts INTEGER NOT NULL,
    day TEXT NOT NULL,
    page TEXT NOT NULL,
    visitor TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_pageviews_day_page ON pageviews(day, page);
CREATE INDEX IF NOT EXISTS idx_pageviews_ts ON pageviews(ts);
CREATE TABLE IF NOT EXISTS downloads (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    ts INTEGER NOT NULL,
    day TEXT NOT NULL,
    file TEXT NOT NULL,
    kind TEXT NOT NULL,
    page TEXT NOT NULL,
    visitor TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_downloads_day_file ON downloads(day, file);
CREATE INDEX IF NOT EXISTS idx_downloads_ts ON downloads(ts);
"""


class RateLimiter:
    """A tiny in-memory per-address limiter; the site sees low traffic."""

    def __init__(self, limit=90, window=60):
        self.limit = limit
        self.window = window
        self._events = collections.defaultdict(collections.deque)
        self._lock = threading.Lock()
        self._last_prune = 0

    def allow(self, address, now):
        with self._lock:
            bucket = self._events[address]
            cutoff = now - self.window
            while bucket and bucket[0] <= cutoff:
                bucket.popleft()
            if len(bucket) >= self.limit:
                return False
            bucket.append(now)
            if now - self._last_prune > 300:
                stale = [key for key, value in self._events.items() if not value or value[-1] <= cutoff]
                for key in stale:
                    del self._events[key]
                self._last_prune = now
            return True


def local_day(epoch):
    return datetime.datetime.fromtimestamp(epoch, TZ).strftime("%Y-%m-%d")


def local_iso(epoch):
    return datetime.datetime.fromtimestamp(epoch, TZ).isoformat(timespec="seconds")


def connect(db_path, readonly=False):
    if readonly:
        uri = "file:" + db_path + "?mode=ro"
        conn = sqlite3.connect(uri, uri=True, timeout=5)
    else:
        conn = sqlite3.connect(db_path, timeout=5)
    conn.execute("PRAGMA busy_timeout=5000")
    return conn


def ensure_secret(path):
    """Create a random HMAC key once; never regenerate an existing key."""
    parent = os.path.dirname(os.path.abspath(path))
    if not os.path.isdir(parent):
        os.makedirs(parent)
    try:
        with open(path, "rb") as stream:
            value = stream.read().strip()
    except FileNotFoundError:
        value = secrets.token_hex(32).encode("ascii")
        fd = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
        try:
            os.write(fd, value + b"\n")
        finally:
            os.close(fd)
    if len(value) < 32:
        raise RuntimeError("analytics secret must contain at least 32 bytes")
    return value


def init_db(db_path, now=None):
    now = int(time.time()) if now is None else int(now)
    parent = os.path.dirname(os.path.abspath(db_path))
    if not os.path.isdir(parent):
        os.makedirs(parent)
    conn = connect(db_path)
    try:
        conn.execute("PRAGMA journal_mode=WAL")
        conn.execute("PRAGMA synchronous=NORMAL")
        conn.executescript(SCHEMA)
        conn.execute(
            "INSERT OR IGNORE INTO meta(key, value) VALUES('installed_day', ?)",
            (local_day(now),),
        )
        conn.execute(
            "INSERT OR IGNORE INTO meta(key, value) VALUES('installed_at', ?)",
            (str(now),),
        )
        conn.commit()
    finally:
        conn.close()


def is_bot(user_agent):
    ua = (user_agent or "").strip()
    # Some real in-app browsers (for example vivo's Cronet browser) do not use
    # a Mozilla/5.0 prefix. Since only a browser executing our own script sends
    # these events, rely on the obvious bot tokens rather than requiring one
    # particular browser family.
    if not ua or ua.lower() in ("mozilla/5.0", "mozilla/5.0 (compatible)"):
        return True
    return BOT_RE.search(ua) is not None


def visitor_id(secret, client_ip, user_agent):
    message = (client_ip.strip() + "\n" + (user_agent or "").strip()).encode("utf-8", "replace")
    return hmac.new(secret, message, hashlib.sha256).hexdigest()[:32]


def normalize_ip(value):
    if value:
        candidate = value.split(",")[0].strip()
        try:
            return str(ipaddress.ip_address(candidate))
        except ValueError:
            pass
    return "unknown"


def validate_event(event):
    """Return (kind, data) for a supported event, or raise ValueError."""
    if not isinstance(event, dict):
        raise ValueError("event must be an object")
    kind = event.get("type")
    if kind == "pageview":
        page = event.get("page")
        if page not in PAGES:
            raise ValueError("unknown page")
        return kind, {"page": page}
    if kind == "download":
        filename = event.get("file")
        page = event.get("page")
        if not isinstance(filename, str) or not FILE_RE.fullmatch(filename):
            raise ValueError("unknown download")
        if page not in AUTOCLICK_PAGES:
            raise ValueError("unknown download page")
        return kind, {"file": filename, "kind": filename.rsplit(".", 1)[1].lower(), "page": page}
    raise ValueError("unknown event type")


def record_event(db_path, secret, event, client_ip, user_agent, now=None, limiter=None):
    """Validate, filter, hash and store one event.

    Returns (stored, reason). Reasons are for tests/logging only and are not
    exposed verbatim by the public endpoint.
    """
    now = int(time.time()) if now is None else int(now)
    if is_bot(user_agent):
        return False, "bot"
    try:
        kind, data = validate_event(event)
    except ValueError:
        return False, "invalid_event"
    if limiter is not None and not limiter.allow(client_ip, now):
        return False, "rate_limited"
    visitor = visitor_id(secret, client_ip, user_agent)
    day = local_day(now)
    conn = connect(db_path)
    try:
        if kind == "pageview":
            conn.execute(
                "INSERT INTO pageviews(ts, day, page, visitor) VALUES(?, ?, ?, ?)",
                (now, day, data["page"], visitor),
            )
        else:
            conn.execute(
                "INSERT INTO downloads(ts, day, file, kind, page, visitor) VALUES(?, ?, ?, ?, ?, ?)",
                (now, day, data["file"], data["kind"], data["page"], visitor),
            )
        conn.commit()
    finally:
        conn.close()
    return True, "stored"


def parse_day(value):
    return datetime.datetime.strptime(value, "%Y-%m-%d").date()


def iter_days(start, end):
    day = parse_day(start)
    last = parse_day(end)
    while day <= last:
        yield day.strftime("%Y-%m-%d")
        day += datetime.timedelta(days=1)


def get_stats(db_path, range_key="7d", now=None):
    now = int(time.time()) if now is None else int(now)
    today_date = datetime.datetime.fromtimestamp(now, TZ).date()
    today = today_date.strftime("%Y-%m-%d")
    if range_key not in ("today", "7d", "30d", "all"):
        raise ValueError("unsupported range")

    conn = connect(db_path, readonly=True)
    try:
        installed_day = today
        row = conn.execute("SELECT value FROM meta WHERE key='installed_day'").fetchone()
        if row:
            installed_day = row[0]
        if range_key == "today":
            start, end, label = today, today, "今日"
        elif range_key == "7d":
            start = (today_date - datetime.timedelta(days=6)).strftime("%Y-%m-%d")
            end, label = today, "近 7 天"
        elif range_key == "30d":
            start = (today_date - datetime.timedelta(days=29)).strftime("%Y-%m-%d")
            end, label = today, "近 30 天"
        else:
            start, end, label = installed_day, today, "全部"
        if start > end:
            start = end

        page_rows = conn.execute(
            "SELECT page, COUNT(*) AS pv, COUNT(DISTINCT visitor) AS uv "
            "FROM pageviews WHERE day >= ? AND day <= ? GROUP BY page",
            (start, end),
        ).fetchall()
        page_totals = {page: {"pv": 0, "uv": 0} for page in PAGES}
        for page, pv, uv in page_rows:
            if page in page_totals:
                page_totals[page] = {"pv": int(pv), "uv": int(uv)}
        all_uv = conn.execute(
            "SELECT COUNT(DISTINCT visitor) FROM pageviews WHERE day >= ? AND day <= ?",
            (start, end),
        ).fetchone()[0]

        download_rows = conn.execute(
            "SELECT file, kind, COUNT(*) AS n, MAX(ts) AS last_ts "
            "FROM downloads WHERE day >= ? AND day <= ? "
            "GROUP BY file, kind ORDER BY n DESC, file ASC",
            (start, end),
        ).fetchall()
        downloads_by_file = [
            {
                "file": row[0],
                "kind": row[1],
                "count": int(row[2]),
                "last_at": local_iso(int(row[3])) if row[3] is not None else None,
            }
            for row in download_rows
        ]
        downloads_apk = sum(item["count"] for item in downloads_by_file if item["kind"] == "apk")
        downloads_zip = sum(item["count"] for item in downloads_by_file if item["kind"] == "zip")

        daily_map = {
            day: {
                "day": day,
                "pv": 0,
                "uv": 0,
                "home_pv": 0,
                "home_uv": 0,
                "autoclick_pv": 0,
                "autoclick_uv": 0,
                "guide_pv": 0,
                "privacy_pv": 0,
                "downloads": 0,
                "downloads_apk": 0,
                "downloads_zip": 0,
            }
            for day in iter_days(start, end)
        }
        daily_page_rows = conn.execute(
            "SELECT day, page, COUNT(*), COUNT(DISTINCT visitor) "
            "FROM pageviews WHERE day >= ? AND day <= ? GROUP BY day, page",
            (start, end),
        ).fetchall()
        for day, page, pv, uv in daily_page_rows:
            if day not in daily_map:
                continue
            item = daily_map[day]
            item["pv"] += int(pv)
            if page == "home":
                item["home_pv"] = int(pv)
                item["home_uv"] = int(uv)
            elif page == "autoclick":
                item["autoclick_pv"] = int(pv)
                item["autoclick_uv"] = int(uv)
            elif page == "autoclick_guide":
                item["guide_pv"] = int(pv)
            elif page == "autoclick_privacy":
                item["privacy_pv"] = int(pv)
        daily_uv_rows = conn.execute(
            "SELECT day, COUNT(DISTINCT visitor) FROM pageviews "
            "WHERE day >= ? AND day <= ? GROUP BY day",
            (start, end),
        ).fetchall()
        for day, uv in daily_uv_rows:
            if day in daily_map:
                daily_map[day]["uv"] = int(uv)
        daily_download_rows = conn.execute(
            "SELECT day, kind, COUNT(*) FROM downloads "
            "WHERE day >= ? AND day <= ? GROUP BY day, kind",
            (start, end),
        ).fetchall()
        for day, kind, count in daily_download_rows:
            if day in daily_map:
                daily_map[day]["downloads"] += int(count)
                if kind == "apk":
                    daily_map[day]["downloads_apk"] = int(count)
                elif kind == "zip":
                    daily_map[day]["downloads_zip"] = int(count)

        pages = [
            {
                "key": page,
                "label": PAGES[page]["label"],
                "path": PAGES[page]["path"],
                "pv": page_totals[page]["pv"],
                "uv": page_totals[page]["uv"],
            }
            for page in PAGES
        ]
        pv_total = sum(item["pv"] for item in pages)
        return {
            "generated_at": local_iso(now),
            "timezone": "Asia/Shanghai (UTC+8)",
            "since": installed_day,
            "range": {
                "key": range_key,
                "label": label,
                "from": start,
                "to": end,
                "days": len(daily_map),
            },
            "totals": {
                "pv": pv_total,
                "uv": int(all_uv or 0),
                "home_pv": page_totals["home"]["pv"],
                "home_uv": page_totals["home"]["uv"],
                "autoclick_pv": page_totals["autoclick"]["pv"],
                "autoclick_uv": page_totals["autoclick"]["uv"],
                "downloads": downloads_apk + downloads_zip,
                "downloads_apk": downloads_apk,
                "downloads_zip": downloads_zip,
            },
            "pages": pages,
            "downloads_by_file": downloads_by_file,
            "daily": [daily_map[day] for day in iter_days(start, end)],
        }
    finally:
        conn.close()


class AnalyticsHandler(BaseHTTPRequestHandler):
    server_version = "opub-analytics/" + VERSION
    sys_version = ""
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        # Avoid writing request paths or addresses into the journal on every
        # hit. Errors are still surfaced through the web server's 5xx response.
        return

    def _send(self, status, body=b"", content_type="text/plain; charset=utf-8", extra=None):
        self.send_response(status)
        if content_type:
            self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("X-Content-Type-Options", "nosniff")
        if extra:
            for key, value in extra.items():
                self.send_header(key, value)
        self.end_headers()
        if body and self.command != "HEAD":
            self.wfile.write(body)

    def _json(self, status, payload):
        body = json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        self._send(status, body, "application/json; charset=utf-8", {"Cache-Control": "no-store"})

    def _client_ip(self):
        forwarded = self.headers.get("X-Real-IP") or ""
        if forwarded:
            return normalize_ip(forwarded)
        return normalize_ip(self.client_address[0])

    def do_GET(self):
        path = urlsplit(self.path).path
        if path in ("/", "/index.html"):
            try:
                with open(self.server.dashboard_path, "rb") as stream:
                    body = stream.read()
            except OSError:
                self._json(500, {"error": "dashboard unavailable"})
                return
            self._send(
                200,
                body,
                "text/html; charset=utf-8",
                {
                    "Cache-Control": "no-store",
                    "X-Frame-Options": "DENY",
                    "Referrer-Policy": "no-referrer",
                    "X-Robots-Tag": "noindex, nofollow, noarchive",
                },
            )
            return
        if path == "/healthz":
            self._json(200, {"ok": True, "version": VERSION})
            return
        if path == "/api/stats":
            query = parse_qs(urlsplit(self.path).query)
            range_key = (query.get("range") or ["7d"])[0]
            try:
                payload = get_stats(self.server.db_path, range_key)
            except ValueError:
                self._json(400, {"error": "unsupported range"})
                return
            except Exception:
                self._json(500, {"error": "stats unavailable"})
                return
            self._json(200, payload)
            return
        self._json(404, {"error": "not found"})

    def do_HEAD(self):
        self.do_GET()

    def do_POST(self):
        path = urlsplit(self.path).path
        if path != "/api/collect":
            self._json(404, {"error": "not found"})
            return
        allowed = self.server.allowed_origins
        origin = (self.headers.get("Origin") or "").strip()
        referer = (self.headers.get("Referer") or "").strip()
        if origin:
            if origin not in allowed:
                self._json(403, {"error": "origin not allowed"})
                return
        else:
            if not any(referer == item or referer.startswith(item + "/") for item in allowed):
                self._json(403, {"error": "origin required"})
                return
        try:
            length = int(self.headers.get("Content-Length") or "0")
        except ValueError:
            length = 0
        if length <= 0 or length > MAX_BODY_BYTES:
            self._json(413, {"error": "body size"})
            return
        content_type = (self.headers.get("Content-Type") or "").lower()
        if not (content_type.startswith("text/plain") or content_type.startswith("application/json")):
            self._json(415, {"error": "content type"})
            return
        raw = self.rfile.read(length)
        try:
            event = json.loads(raw.decode("utf-8"))
        except (UnicodeDecodeError, ValueError):
            self._json(400, {"error": "invalid json"})
            return
        try:
            record_event(
                self.server.db_path,
                self.server.secret,
                event,
                self._client_ip(),
                self.headers.get("User-Agent") or "",
                limiter=self.server.limiter,
            )
        except sqlite3.Error:
            self._json(503, {"error": "storage unavailable"})
            return
        # A uniform 204 keeps the public endpoint quiet and does not teach
        # automated clients which requests were filtered.
        self._send(
            204,
            b"",
            None,
            {
                "Cache-Control": "no-store",
                "X-Robots-Tag": "noindex, nofollow",
            },
        )


class ThreadingHTTPServer(socketserver.ThreadingMixIn, HTTPServer):
    daemon_threads = True
    allow_reuse_address = True


def build_parser():
    base_dir = os.path.dirname(os.path.abspath(__file__))
    parser = argparse.ArgumentParser(description="opub.cn first-party analytics")
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8014)
    parser.add_argument("--db", default="/var/lib/opub-analytics/analytics.sqlite3")
    parser.add_argument("--secret-file", default="/var/lib/opub-analytics/secret")
    parser.add_argument("--dashboard", default=os.path.join(base_dir, "dashboard.html"))
    parser.add_argument("--allowed-origins", default="https://opub.cn,https://www.opub.cn")
    return parser


def main(argv=None):
    args = build_parser().parse_args(argv)
    ensure_secret(args.secret_file)
    init_db(args.db)
    server = ThreadingHTTPServer((args.host, args.port), AnalyticsHandler)
    server.db_path = args.db
    server.dashboard_path = args.dashboard
    server.allowed_origins = frozenset(
        item.strip().rstrip("/") for item in args.allowed_origins.split(",") if item.strip()
    )
    server.secret = open(args.secret_file, "rb").read().strip()
    server.limiter = RateLimiter()
    try:
        server.serve_forever(poll_interval=0.5)
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
    return 0


if __name__ == "__main__":
    sys.exit(main())
