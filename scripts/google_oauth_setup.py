#!/usr/bin/env python3
"""
Obtiene el refresh token de Google para la sincronización con Calendar (una sola vez).

1. En Google Cloud Console: crear un proyecto, habilitar "Google Calendar API", configurar la
   pantalla de consentimiento (tipo Externo, agregarte como usuario de prueba) y crear una
   credencial "ID de cliente de OAuth" de tipo **App de escritorio**. Descargá el JSON.
2. Correr:  python3 scripts/google_oauth_setup.py ~/Downloads/client_secret_XXXX.json
3. Se abre el navegador, aceptás, y el script imprime los 3 valores para cargar como secrets
   de la Edge Function (Supabase > Edge Functions > Secrets).

Solo biblioteca estándar. No guarda nada en disco ni manda los valores a ningún otro lado.
"""
from __future__ import annotations

import base64
import hashlib
import http.server
import json
import secrets
import sys
import urllib.parse
import urllib.request
import webbrowser

SCOPE = "https://www.googleapis.com/auth/calendar.events"


def main() -> int:
    if len(sys.argv) != 2:
        print(__doc__)
        return 2
    with open(sys.argv[1], encoding="utf-8") as f:
        raw = json.load(f)
    client = raw.get("installed") or raw.get("web")
    if not client:
        raise SystemExit("El JSON no parece una credencial OAuth (falta 'installed').")
    client_id, client_secret = client["client_id"], client["client_secret"]

    verifier = secrets.token_urlsafe(64)
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).rstrip(b"=").decode()
    state = secrets.token_urlsafe(16)
    result: dict[str, str] = {}

    class Handler(http.server.BaseHTTPRequestHandler):
        def do_GET(self):  # noqa: N802
            q = dict(urllib.parse.parse_qsl(urllib.parse.urlparse(self.path).query))
            if q.get("state") == state:
                result.update(q)
            self.send_response(200)
            self.send_header("Content-Type", "text/plain; charset=utf-8")
            self.end_headers()
            self.wfile.write("Listo, ya podés cerrar esta pestaña y volver a la terminal.".encode())

        def log_message(self, *args):
            pass

    server = http.server.HTTPServer(("127.0.0.1", 0), Handler)
    redirect = f"http://127.0.0.1:{server.server_port}"
    url = "https://accounts.google.com/o/oauth2/v2/auth?" + urllib.parse.urlencode({
        "client_id": client_id, "redirect_uri": redirect, "response_type": "code", "scope": SCOPE,
        "access_type": "offline", "prompt": "consent", "state": state,
        "code_challenge": challenge, "code_challenge_method": "S256",
    })
    print("Abrí este link si no se abre solo:\n" + url + "\n")
    webbrowser.open(url)
    while "code" not in result and "error" not in result:
        server.handle_request()
    if "error" in result:
        raise SystemExit("Google devolvió error: " + result["error"])

    body = urllib.parse.urlencode({
        "code": result["code"], "client_id": client_id, "client_secret": client_secret,
        "redirect_uri": redirect, "grant_type": "authorization_code", "code_verifier": verifier,
    }).encode()
    with urllib.request.urlopen(urllib.request.Request("https://oauth2.googleapis.com/token", data=body), timeout=30) as r:
        tokens = json.load(r)
    if "refresh_token" not in tokens:
        raise SystemExit("Google no devolvió refresh_token. Quitá el acceso a la app en myaccount.google.com/permissions y reintentá.")

    print("Cargá estos 3 secrets en Supabase > Edge Functions > Secrets:\n")
    print(f"GOOGLE_CLIENT_ID={client_id}")
    print(f"GOOGLE_CLIENT_SECRET={client_secret}")
    print(f"GOOGLE_REFRESH_TOKEN={tokens['refresh_token']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
