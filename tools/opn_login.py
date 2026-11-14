#!/usr/bin/env python3
"""Login automático al portal OPN por POST HTTP (solo biblioteca estándar).

Pensado para Termux (Android) + tmux; también funciona en Linux.

Uso:
    python3 opn_login.py            # login una vez (pide credenciales si no existen)
    python3 opn_login.py --watch    # vigila la red y hace login al conectarse a la red de la universidad
    python3 opn_login.py --reset    # vuelve a pedir usuario, clave y SSIDs
    python3 opn_login.py --url http://host/login.html

credentials.json (junto al script, permisos 600):
    {"username": "...", "password": "...",
     "portal_url": "http://192.0.2.1/login.html",
     "ssids": ["Estudiantes.Biblioteca"]}

Cómo detecta "conectado a la red de la universidad" (--watch), en orden:
  1. nmcli (Linux/NetworkManager): SSID del WiFi activo, filtrada por "ssids".
  2. termux-wifi-connectioninfo (Termux + app Termux:API de F-Droid/GitHub): SSID, filtrada por "ssids".
  3. Sin ninguno de los dos (p. ej. Termux de Google Play): el portal contesta una petición HTTP GET.
     Solo se alcanza desde la red de la universidad, así que no hace falta permiso de ubicación ni apps extra.
"""
import argparse
import getpass
import http.client
import json
import os
import re
import shutil
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

DEFAULT_URL = "http://192.0.2.1/login.html"
DEFAULT_SSIDS = ["Estudiantes.Biblioteca"]
CRED_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "credentials.json")
ANY_SSID = "*"  # etiqueta del backend por alcanzabilidad: no hay SSID que filtrar


def log(msg):
    print(f"[{time.strftime('%H:%M:%S')}] {msg}", flush=True)


# ---------------------------------------------------------------- credenciales
def load_credentials(path):
    """Devuelve el dict de credenciales o None si falta/está corrupto/incompleto."""
    try:
        with open(path, encoding="utf-8") as fh:
            data = json.load(fh)
    except (FileNotFoundError, ValueError):
        return None
    if isinstance(data, dict) and data.get("username") and data.get("password"):
        data.setdefault("portal_url", DEFAULT_URL)
        data.setdefault("ssids", DEFAULT_SSIDS)
        return data
    return None


def save_credentials(path, data):
    # 0o600: solo el dueño puede leer la clave
    fd = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
    with os.fdopen(fd, "w", encoding="utf-8") as fh:
        json.dump(data, fh, indent=2, ensure_ascii=False)
    os.chmod(path, 0o600)


def ask_credentials(default_url):
    if not sys.stdin.isatty():
        sys.exit("No hay credenciales guardadas y no hay terminal para pedirlas. "
                 "Ejecuta el script manualmente una vez (o adjúntate a la sesión tmux).")
    print("No hay credenciales guardadas. Ingresa tus datos del portal OPN.")
    username = input("Username: ").strip()
    password = getpass.getpass("Password: ")
    if not username or not password:
        sys.exit("Username y password no pueden estar vacíos.")
    raw = input(f"SSIDs de la universidad, separadas por coma [{', '.join(DEFAULT_SSIDS)}]: ").strip()
    ssids = [s.strip() for s in raw.split(",") if s.strip()] or DEFAULT_SSIDS
    return {"username": username, "password": password,
            "portal_url": default_url, "ssids": ssids}


# ------------------------------------------------------------------------ POST
def _hidden_fields(html):
    """Campos <input type=hidden> de la página, como dict (nombre -> valor)."""
    out = {}
    for tag in re.findall(r"<input\b[^>]*>", html, re.I):
        def attr(n):
            m = re.search(r"\b%s\s*=\s*(?:\"([^\"]*)\"|'([^']*)'|([^\s>]+))" % n, tag, re.I)
            return next((g for g in m.groups() if g), "") if m else None
        if (attr("type") or "").lower() == "hidden" and attr("name"):
            out[attr("name")] = attr("value") or ""
    return out


def login(url, username, password, timeout=10):
    """El portal real (Cisco WLC) exige los campos ocultos del formulario y buttonClicked=4
    (lo que hace el botón Submit por JavaScript); con solo usuario/clave devuelve la misma página.
    Devuelve el código HTTP; un 401 sintético si el portal marca err_flag=1 (credenciales malas)."""
    try:
        with urllib.request.urlopen(url, timeout=timeout) as resp:
            fields = _hidden_fields(resp.read(65536).decode(errors="replace"))
    except (urllib.error.URLError, OSError):
        fields = {}
    fields.update({"buttonClicked": "4", "username": username, "password": password})
    req = urllib.request.Request(url, data=urllib.parse.urlencode(fields).encode(), method="POST",
                                 headers={"Content-Type": "application/x-www-form-urlencoded"})
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            status, page = resp.status, resp.read(65536).decode(errors="replace")
    except urllib.error.HTTPError as e:
        return e.code
    return 401 if _hidden_fields(page).get("err_flag") == "1" else status


def try_login(creds, url, attempts=5, delay=3):
    """Reintenta solo ante errores de red (p. ej. DHCP/ruta aún no listos).
    Devuelve True si el portal aceptó el login."""
    for i in range(1, attempts + 1):
        try:
            status = login(url, creds["username"], creds["password"])
        except (urllib.error.URLError, OSError) as e:
            log(f"Intento {i}/{attempts}: no se pudo contactar {url}: {e}")
            time.sleep(delay)
            continue
        if 200 <= status < 300:
            log(f"Login OK (HTTP {status})")
            return True
        log(f"Login falló (HTTP {status}). Revisa credenciales; usa --reset para cambiarlas.")
        return False
    log("Sin respuesta del portal tras varios intentos.")
    return False


# ------------------------------------------------- detección de red (backends)
# Cada backend devuelve {clave_de_red: etiqueta}. Un cambio de clave o de etiqueta
# cuenta como "nueva conexión" y dispara el login.
def _split_nmcli(line):
    """Separa una línea de `nmcli -t` respetando los ':' escapados (\\:)."""
    return [p.replace("\\:", ":") for p in re.split(r"(?<!\\):", line)]


def active_wifi_nmcli():
    """Linux: {dispositivo: SSID} de las interfaces WiFi con conexión activa."""
    out = subprocess.run(["nmcli", "-t", "-f", "DEVICE,TYPE,STATE,CONNECTION", "device"],
                         capture_output=True, text=True, timeout=10).stdout
    result = {}
    for line in out.splitlines():
        dev, typ, state, conn = (_split_nmcli(line) + ["", "", "", ""])[:4]
        if typ != "wifi" or state != "connected" or not conn:
            continue
        ssid = subprocess.run(["nmcli", "-g", "802-11-wireless.ssid", "connection", "show", conn],
                              capture_output=True, text=True, timeout=10).stdout.strip()
        result[dev] = ssid or conn
    return result


_warned_unknown_ssid = False


def active_wifi_termux():
    """Android (Termux:API): {'wlan0': SSID}. Lanza OSError si Termux:API no responde."""
    global _warned_unknown_ssid
    out = subprocess.run(["termux-wifi-connectioninfo"], capture_output=True,
                         text=True, timeout=15).stdout
    try:
        info = json.loads(out)
    except ValueError:
        raise OSError("termux-wifi-connectioninfo no devolvió JSON "
                      "(Termux:API ausente; en Termux de Google Play no existe)")
    ssid = (info.get("ssid") or "").strip('"')
    if info.get("supplicant_state") != "COMPLETED":
        return {}
    if not ssid or ssid == "<unknown ssid>":
        if not _warned_unknown_ssid:
            log("WiFi conectado pero Android oculta la SSID: concede el permiso de "
                "Ubicación a Termux:API y activa la Ubicación del teléfono.")
            _warned_unknown_ssid = True
        return {}
    return {"wlan0": ssid}


def _portal_hostport(url):
    p = urllib.parse.urlsplit(url)
    return p.hostname, p.port or (443 if p.scheme == "https" else 80)


def active_net_reachable(url, timeout=3):
    """Sin SSID: {IP local usada para llegar al portal: '*'} si el portal contesta HTTP.
    Se exige una respuesta HTTP real (no basta el handshake TCP, que un proxy puede falsear)."""
    host, port = _portal_hostport(url)
    path = urllib.parse.urlsplit(url).path or "/"
    conn = http.client.HTTPConnection(host, port, timeout=timeout)
    try:
        conn.request("GET", path)
        local_ip = conn.sock.getsockname()[0]   # antes de leer: la respuesta puede cerrar el socket
        conn.getresponse().read(1)              # cualquier status (200/302/401...) vale
        return {local_ip: ANY_SSID}
    except (OSError, http.client.HTTPException):
        return {}
    finally:
        conn.close()


def pick_backend(url):
    """Devuelve (nombre, función) con el mejor detector disponible."""
    if shutil.which("nmcli"):
        return "nmcli (SSID)", active_wifi_nmcli
    if shutil.which("termux-wifi-connectioninfo"):
        try:
            active_wifi_termux()
            return "Termux:API (SSID)", active_wifi_termux
        except (OSError, subprocess.SubprocessError) as e:
            log(f"Termux:API no disponible: {e}")
    return "alcanzabilidad del portal", lambda: active_net_reachable(url)


def watch(creds, url, interval=3):
    ssids = set(creds["ssids"])
    name, probe = pick_backend(url)
    log(f"Vigilando red con: {name} | portal: {url}")
    if probe.__name__ == "<lambda>":
        interval = max(interval, 5)     # no martillar el portal con peticiones GET
    else:
        log(f"SSIDs objetivo: {sorted(ssids)}")
    seen = {}  # clave de red -> etiqueta ya logueada
    while True:
        try:
            now = probe()
        except (OSError, subprocess.SubprocessError) as e:
            log(f"Error consultando la red: {e}")
            time.sleep(interval)
            continue
        for key in list(seen):          # desconectado -> permitir nuevo login al reconectar
            if now.get(key) != seen[key]:
                log(f"{key}: desconectado de {seen[key]!r}")
                del seen[key]
        for key, label in now.items():
            if key in seen or (label != ANY_SSID and label not in ssids):
                continue
            log(f"{key}: red de la universidad detectada ({label!r}) -> iniciando login")
            try_login(creds, url)
            seen[key] = label           # no insistir hasta que se reconecte
        time.sleep(interval)


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--watch", action="store_true", help="vigilar la red y loguear al conectarse")
    ap.add_argument("--reset", action="store_true", help="pedir credenciales de nuevo")
    ap.add_argument("--url", help="URL del portal (sobrescribe la del JSON)")
    ap.add_argument("--file", default=CRED_FILE, help="ruta del JSON de credenciales")
    args = ap.parse_args()

    creds = None if args.reset else load_credentials(args.file)
    if creds is None:
        creds = ask_credentials(args.url or DEFAULT_URL)
        save_credentials(args.file, creds)
        print(f"Credenciales guardadas en {args.file}")

    url = args.url or creds["portal_url"]
    if args.watch:
        try:
            watch(creds, url)
        except KeyboardInterrupt:
            log("Detenido.")
    elif not try_login(creds, url):
        sys.exit(1)


if __name__ == "__main__":
    main()
