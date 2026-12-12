#!/usr/bin/env python3
"""Tiny OpenAI-compatible chat endpoint for CI end-to-end tests (no real model, no network).

Replies to every chat completion with a fixed rewrite after a short delay, so the
in-progress UI can be captured. Usage: mock_llm.py [port] [reply]
"""
import json
import sys
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8080
REPLY = sys.argv[2] if len(sys.argv) > 2 else "Hello world."


class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        length = int(self.headers.get("Content-Length", "0"))
        body = json.loads(self.rfile.read(length) or b"{}")
        user = next((m.get("content") for m in body.get("messages", []) if m.get("role") == "user"), "")
        print(f"mock-llm: request model={body.get('model')!r} user={user!r}", flush=True)
        time.sleep(2.5)
        payload = json.dumps({
            "id": "mock", "object": "chat.completion", "model": body.get("model", "mock"),
            "choices": [{"index": 0, "message": {"role": "assistant", "content": REPLY}, "finish_reason": "stop"}],
        }).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

    def log_message(self, *args):
        pass


ThreadingHTTPServer(("0.0.0.0", PORT), Handler).serve_forever()
