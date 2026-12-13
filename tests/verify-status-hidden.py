import http.server
import socketserver
import threading
import os
from playwright.sync_api import sync_playwright

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

class QuietHandler(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=ROOT, **kwargs)
    def log_message(self, format, *args):
        pass

with socketserver.TCPServer(("127.0.0.1", 0), QuietHandler) as httpd:
    port = httpd.server_address[1]
    t = threading.Thread(target=httpd.serve_forever, daemon=True)
    t.start()

    with sync_playwright() as p:
        browser = p.chromium.launch(executable_path="/usr/bin/google-chrome", headless=True, args=["--no-sandbox"])
        context = browser.new_context(viewport={"width": 412, "height": 915}, device_scale_factor=2)
        page = context.new_page()

        console_errors = []
        page_errors = []
        page.on("console", lambda msg: console_errors.append(msg.text) if msg.type == "error" else None)
        page.on("pageerror", lambda err: page_errors.append(str(err)))

        # Mock Google Sheet gviz CSV response so test is deterministic and fast
        sample_csv = "\n".join([
            '"日期","收支","大類","小類","品名","金額"',
            '"2026-12-13","支出","食物","午餐","牛肉麵","180"',
            '"2026-12-12","收入","薪資","薪資","月薪","68427"'
        ])
        page.route("**/*docs.google.com/spreadsheets*", lambda route: route.fulfill(
            status=200,
            content_type="text/csv; charset=utf-8",
            body=sample_csv
        ))

        page.goto(f"http://127.0.0.1:{port}/index.html", wait_until="networkidle")
        page.wait_for_selector("#app:not([hidden])", timeout=5000)

        status_display = page.eval_on_selector("#status", "el => getComputedStyle(el).display")
        status_hidden_attr = page.eval_on_selector("#status", "el => el.hidden")
        overflow = page.evaluate("() => document.documentElement.scrollWidth > window.innerWidth")

        browser.close()

        assert status_hidden_attr is True, f"#status.hidden expected True, got {status_hidden_attr}"
        assert status_display == "none", f"#status computed display expected 'none', got '{status_display}'"
        assert overflow is False, "Horizontal overflow detected at 412x915"
        assert len(console_errors) == 0, f"Console errors: {console_errors}"
        assert len(page_errors) == 0, f"Page errors: {page_errors}"

        print("PASS: #status hidden (display=none), 0 console/page errors, no 412px overflow")
