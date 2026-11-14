#!/usr/bin/env python3
"""Portal OPN simulado para pruebas (NO es el portal real).

GET  /login.html  -> formulario HTML
POST /login.html  -> espera username= y password= (x-www-form-urlencoded o JSON)

Credenciales válidas de prueba: usuario "estudiante" / clave "secreta".
Escucha en 0.0.0.0:8080; el emulador Android lo ve en http://10.0.2.2:8080/login.html
"""
import json
import sys
from http.server import BaseHTTPRequestHandler, HTTPServer
from urllib.parse import parse_qs

VALID = ("estudiante", "secreta")


class Handler(BaseHTTPRequestHandler):
    def _send(self, code, body, ctype="text/html; charset=utf-8"):
        data = body.encode()
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        self._send(200, "<form method=post action=/login.html>"
                        "<input name=username><input name=password type=password>"
                        "<button>Login</button></form>")

    def do_POST(self):
        raw = self.rfile.read(int(self.headers.get("Content-Length", 0))).decode()
        ctype = self.headers.get("Content-Type", "")
        if "json" in ctype:
            try:
                f = json.loads(raw)
            except ValueError:
                f = {}
        else:
            f = {k: v[0] for k, v in parse_qs(raw).items()}
        user, pwd = f.get("username", ""), f.get("password", "")
        # No se imprime la clave en el log
        print(f"POST {self.path} ctype={ctype!r} user={user!r} pass_len={len(pwd)}",
              flush=True)
        if (user, pwd) == VALID:
            self._send(200, "<h1>Login successful</h1>")
        else:
            self._send(401, "<h1>Login failed</h1>")

    def log_message(self, *a):
        pass


if __name__ == "__main__":
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8080
    print(f"Mock OPN portal en :{port}", flush=True)
    HTTPServer(("0.0.0.0", port), Handler).serve_forever()
