"""Local Maven reverse proxy for flaky networks.

Gradle -> http://127.0.0.1:8899/<route>/<path> -> upstream HTTPS fetched in
256 KiB Range chunks with per-chunk retries and a browser User-Agent, then
relayed downstream while downloading. Successful responses are cached on
disk so reruns never touch the flaky middlebox again.

Routes:
  /google/  -> https://dl.google.com/dl/android/maven2/
  /mgoogle/ -> https://maven.google.com/
  /central/ -> https://repo.maven.apache.org/maven2/
  /portal/  -> https://plugins.gradle.org/m2/

Start:  python tools/maven_proxy.py
"""
import http.server
import sys
import time
import urllib.request
import urllib.error
from pathlib import Path

PORT = 8899
CACHE = Path.home() / ".musika-maven-proxy-cache"
CHUNK = 256 * 1024
CHUNK_ATTEMPTS = 12
CHUNK_TIMEOUT = 20
ROUTES = {
    "google": "https://dl.google.com/dl/android/maven2/",
    "mgoogle": "https://maven.google.com/",
    "central": "https://repo.maven.apache.org/maven2/",
    "portal": "https://plugins.gradle.org/m2/",
}
BACKOFF = [0.3, 0.6, 1.2, 2.5, 4.0, 6.0, 8.0, 10.0, 12.0, 15.0, 20.0]
UA = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/126.0 Safari/537.36")


class NotFound(Exception):
    """Definitive 404: confirmed by both the primary and the alternate host."""


def open_range(url: str, start: int, end: int):
    """Open one chunk request; returns a stream-like response."""
    headers = {"User-Agent": UA, "Accept-Encoding": "identity"}
    if start > 0 or end >= 0:
        headers["Range"] = f"bytes={start}-{end}"
    req = urllib.request.Request(url, headers=headers)
    return urllib.request.urlopen(req, timeout=CHUNK_TIMEOUT)


def probe_size(url: str):
    """Return (total_or_None, supports_range) or raise NotFound on confirmed 404."""
    hosts = [url]
    if url.startswith("https://dl.google.com/"):
        hosts.append(url.replace("dl.google.com/dl/android/maven2/", "maven.google.com/"))
    elif url.startswith("https://maven.google.com/"):
        hosts.append(url.replace("maven.google.com/", "dl.google.com/dl/android/maven2/"))
    last = None
    for attempt in range(4):
        for host_index, u in enumerate(hosts):
            try:
                with open_range(u, 0, 0) as r:
                    if r.status == 206:
                        return int(r.headers["Content-Range"].split("/")[-1]), True
                    cl = r.headers.get("Content-Length", -1)
                    return (int(cl) if cl != -1 else None), False
            except urllib.error.HTTPError as e:
                last = e
                if e.code not in (404, 410):
                    continue
                # One quiet re-check on the alternate host defeats the flaky
                # middlebox; if both hosts agree, the artifact truly is absent.
                if host_index == len(hosts) - 1:
                    if attempt >= 1:
                        raise NotFound(e.code)
                    time.sleep(0.4)
            except Exception:  # noqa: BLE001
                last = e
        time.sleep(BACKOFF[min(attempt, len(BACKOFF) - 1)])
    raise NotFound(str(last))


def fetch_stream(url: str):
    """Return (generator, total_size_or_None) resilient to stalls and fake 404s."""
    total, supports_range = probe_size(url)
    stream_host = url
    if not supports_range and url.startswith("https://dl.google.com/"):
        stream_host = url.replace("dl.google.com/dl/android/maven2/", "maven.google.com/")
    elif not supports_range and url.startswith("https://maven.google.com/"):
        stream_host = url.replace("maven.google.com/", "dl.google.com/dl/android/maven2/")

    def stream():
        offset = 0
        while True:
            if total is not None and offset >= total:
                return
            end = offset + CHUNK - 1 if supports_range else -1
            got = 0
            for attempt in range(CHUNK_ATTEMPTS):
                try:
                    with open_range(stream_host, offset, end) as r:
                        while True:
                            piece = r.read(64 * 1024)
                            if not piece:
                                break
                            yield piece
                            got += len(piece)
                            if total is not None and offset + got >= total:
                                break
                    break
                except Exception as e:  # noqa: BLE001
                    sys.stderr.write(f"chunk retry {attempt} @{offset} {type(e).__name__}\n")
                    sys.stderr.flush()
                    if attempt == CHUNK_ATTEMPTS - 1:
                        raise
                    time.sleep(BACKOFF[min(attempt, len(BACKOFF) - 1)])
            if got == 0 and total is None:
                return
            offset += got

    return stream(), total


class Handler(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):  # quiet
        pass

    def do_HEAD(self):
        self.handle_req(head_only=True)

    def do_GET(self):
        self.handle_req(head_only=False)

    def handle_req(self, head_only: bool):
        parts = self.path.lstrip("/").split("/", 1)
        if len(parts) != 2 or parts[0] not in ROUTES:
            self.send_error(404, "route must be one of " + ",".join(ROUTES))
            return
        route, rel = parts
        if ".." in rel:
            self.send_error(400, "bad path")
            return
        url = ROUTES[route] + rel
        cache_file = CACHE / route / rel
        if cache_file.is_file():
            self.serve_bytes(cache_file.read_bytes(), head_only, "application/octet-stream")
            return
        try:
            gen, total = fetch_stream(url)
        except NotFound:
            sys.stderr.write(f"404 {self.path}\n")
            sys.stderr.flush()
            self.send_error(404, "Not found upstream")
            return
        except Exception as e:  # noqa: BLE001
            sys.stderr.write(f"MISS {self.path} {type(e).__name__}\n")
            sys.stderr.flush()
            self.send_error(404, type(e).__name__)
            return
        tmp = cache_file.with_suffix(cache_file.suffix + ".tmp")
        tmp.parent.mkdir(parents=True, exist_ok=True)
        sent = 0
        try:
            with open(tmp, "wb") as out:
                if head_only:
                    self.send_response(200)
                    self.send_header("Content-Type", "application/octet-stream")
                    if total is not None:
                        self.send_header("Content-Length", str(total))
                    self.end_headers()
                    return
                self.send_response(200)
                self.send_header("Content-Type", "application/octet-stream")
                if total is not None:
                    self.send_header("Content-Length", str(total))
                else:
                    self.send_header("Transfer-Encoding", "chunked")
                self.end_headers()
                for piece in gen:
                    out.write(piece)
                    sent += len(piece)
                    self.wfile.write(piece)
        except (BrokenPipeError, ConnectionResetError):
            tmp.unlink(missing_ok=True)  # client gave up; do not keep partial
            return
        if total is None or sent == total:
            cache_file.write_bytes(tmp.read_bytes())
            tmp.unlink()
            sys.stderr.write(f"FETCH {self.path} ({sent} bytes)\n")
            sys.stderr.flush()
        else:
            tmp.unlink(missing_ok=True)
            sys.stderr.write(f"PARTIAL {self.path} {sent}/{total}\n")
            sys.stderr.flush()

    def serve_bytes(self, body: bytes, head_only: bool, ctype: str):
        self.send_response(200)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        if not head_only:
            self.wfile.write(body)


class Server(http.server.ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = True


if __name__ == "__main__":
    CACHE.mkdir(parents=True, exist_ok=True)
    Server(("127.0.0.1", PORT), Handler).serve_forever()
