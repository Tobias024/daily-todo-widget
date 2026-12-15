#!/usr/bin/env python3
"""
Migración de una sola vez: importa a Supabase las tareas NO terminadas de un CSV exportado
de Notion ("Checklist del día": columnas Tarea, Estado, Prioridad, Talle, Fecha, Notas).

Usa solo la biblioteca estándar. Inicia sesión con tu usuario (no usa la service_role key),
así que las filas quedan con tu user_id y pasan por Row Level Security.

Uso:
    export SUPABASE_URL=... SUPABASE_ANON_KEY=... SUPABASE_EMAIL=... SUPABASE_PASSWORD=...
    python3 scripts/import_notion_csv.py export.csv --dry-run   # muestra qué importaría
    python3 scripts/import_notion_csv.py export.csv             # importa

Es idempotente: el id de cada tarea se deriva de (título, fecha), así que re-ejecutarlo
actualiza en vez de duplicar. Las variables también se pueden poner en un archivo .env
(ignorado por git) y pasarlo con --env-file.
"""
from __future__ import annotations

import argparse
import csv
import json
import os
import re
import sys
import unicodedata
import urllib.error
import urllib.request
import uuid
from dataclasses import dataclass
from datetime import date, datetime, time, timezone

STATUS_MAP = {
    "to do": "TODO", "todo": "TODO", "por hacer": "TODO", "not started": "TODO", "sin empezar": "TODO", "pendiente": "TODO",
    "doing": "DOING", "in progress": "DOING", "en curso": "DOING", "en progreso": "DOING", "haciendo": "DOING",
    "done": "DONE", "hecho": "DONE", "completado": "DONE", "completada": "DONE", "listo": "DONE", "complete": "DONE", "terminado": "DONE",
}
PRIORITY_WORDS = [("must", "MUST"), ("should", "SHOULD"), ("could", "COULD"), ("wont", "WONT"), ("won t", "WONT")]
SIZES = ["XS", "S", "M", "L", "XL"]
MONTHS = {
    "january": 1, "february": 2, "march": 3, "april": 4, "may": 5, "june": 6, "july": 7, "august": 8,
    "september": 9, "october": 10, "november": 11, "december": 12,
    "enero": 1, "febrero": 2, "marzo": 3, "abril": 4, "mayo": 5, "junio": 6, "julio": 7, "agosto": 8,
    "septiembre": 9, "setiembre": 9, "octubre": 10, "noviembre": 11, "diciembre": 12,
}
NAMESPACE = uuid.UUID("6f1c2a52-6d8e-4c39-9b8f-0c7d3c1b9a10")


def _norm(s: str) -> str:
    """minúsculas, sin acentos/emoji/puntuación, espacios simples."""
    s = unicodedata.normalize("NFKD", s or "").encode("ascii", "ignore").decode().lower()
    return re.sub(r"\s+", " ", re.sub(r"[^a-z0-9: ]", " ", s)).strip()


def parse_status(raw: str) -> str | None:
    n = _norm(raw)
    if not n:
        return "TODO"
    return STATUS_MAP.get(n)


def parse_priority(raw: str) -> str | None:
    n = _norm(raw)
    for word, code in PRIORITY_WORDS:
        if re.search(rf"\b{word}\b", n):
            return code
    return None


def parse_size(raw: str) -> str | None:
    tokens = re.findall(r"[A-Za-z]+", raw or "")
    for tok in tokens:
        if tok.upper() in SIZES:
            return tok.upper()
    return None


def _parse_time(s: str) -> time | None:
    m = re.search(r"(\d{1,2}):(\d{2})\s*([ap]\.?\s*m\.?)?", s, re.I)
    if not m:
        return None
    h, mi = int(m.group(1)), int(m.group(2))
    ampm = (m.group(3) or "").lower().replace(".", "").replace(" ", "")
    if ampm == "pm" and h < 12:
        h += 12
    if ampm == "am" and h == 12:
        h = 0
    return time(h, mi)


def parse_date(raw: str) -> tuple[date | None, time | None]:
    """Acepta los formatos que exporta Notion (inglés o español, ISO, d/m/a); en rangos toma el inicio."""
    s = (raw or "").split("→")[0]
    s = re.sub(r"\(.*?\)", "", s).strip()  # "(GMT-3)"
    if not s:
        return None, None
    t = _parse_time(s)
    d: date | None = None
    if m := re.search(r"(\d{4})[-/](\d{1,2})[-/](\d{1,2})", s):
        d = date(int(m.group(1)), int(m.group(2)), int(m.group(3)))
    elif m := re.search(r"(\d{1,2})/(\d{1,2})/(\d{4})", s):
        d = date(int(m.group(3)), int(m.group(2)), int(m.group(1)))  # d/m/a (Argentina)
    else:
        n = _norm(s)
        if m := re.search(r"([a-z]+) (\d{1,2}) (\d{4})", n):  # December 15 2026
            mon = MONTHS.get(m.group(1))
            if mon:
                d = date(int(m.group(3)), mon, int(m.group(2)))
        if d is None and (m := re.search(r"(\d{1,2}) (?:de )?([a-z]+) (?:de )?(\d{4})", n)):  # 15 de diciembre de 2026
            mon = MONTHS.get(m.group(2))
            if mon:
                d = date(int(m.group(3)), mon, int(m.group(1)))
    if d is None:
        raise ValueError(f"fecha no reconocida: {raw!r}")
    return d, t


@dataclass
class Row:
    title: str
    status: str
    priority: str | None
    size: str | None
    due_date: date | None
    due_time: time | None
    notes: str
    fecha_raw: str

    def to_payload(self, now_iso: str) -> dict:
        return {
            "id": str(uuid.uuid5(NAMESPACE, f"{self.title}|{self.fecha_raw}")),
            "title": self.title,
            "status": self.status,
            "priority": self.priority,
            "size": self.size,
            "due_date": self.due_date.isoformat() if self.due_date else None,
            "due_time": self.due_time.strftime("%H:%M") if self.due_time else None,
            "notes": self.notes,
            "completed_at": None,
            "created_at": now_iso,
            "updated_at": now_iso,
            "deleted": False,
        }


def read_rows(path: str) -> tuple[list[Row], list[str]]:
    """Devuelve (filas a importar, avisos). Las tareas en Done se descartan."""
    rows, warnings = [], []
    with open(path, newline="", encoding="utf-8-sig") as f:  # Notion exporta con BOM
        reader = csv.DictReader(f)
        cols = {(c or "").strip(): c for c in reader.fieldnames or []}
        missing = {"Tarea", "Estado"} - cols.keys()
        if missing:
            raise SystemExit(f"Faltan columnas en el CSV: {', '.join(sorted(missing))}. Encontradas: {list(cols)}")
        get = lambda r, k: (r.get(cols.get(k, k)) or "").strip()
        for i, r in enumerate(reader, start=2):
            title = get(r, "Tarea")
            if not title:
                continue
            status = parse_status(get(r, "Estado"))
            if status is None:
                warnings.append(f"línea {i}: estado {get(r, 'Estado')!r} desconocido, se importa como To do")
                status = "TODO"
            if status == "DONE":
                continue
            prio_raw, size_raw = get(r, "Prioridad"), get(r, "Talle")
            priority, size = parse_priority(prio_raw), parse_size(size_raw)
            if prio_raw and priority is None:
                warnings.append(f"línea {i}: prioridad {prio_raw!r} desconocida, queda vacía")
            if size_raw and size is None:
                warnings.append(f"línea {i}: talle {size_raw!r} desconocido, queda vacío")
            fecha_raw = get(r, "Fecha")
            try:
                d, t = parse_date(fecha_raw)
            except ValueError as e:
                warnings.append(f"línea {i}: {e}, queda sin fecha")
                d, t = None, None
            rows.append(Row(title, status, priority, size, d, t, get(r, "Notas"), fecha_raw))
    return rows, warnings


def _request(method: str, url: str, headers: dict, body) -> bytes:
    req = urllib.request.Request(url, method=method, data=json.dumps(body).encode(), headers={"Content-Type": "application/json", **headers})
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            return resp.read()
    except urllib.error.HTTPError as e:
        raise SystemExit(f"{method} {url.split('?')[0]} -> HTTP {e.code}: {e.read().decode(errors='replace')}")


def login(base: str, anon: str, email: str, password: str) -> str:
    out = _request("POST", f"{base}/auth/v1/token?grant_type=password", {"apikey": anon}, {"email": email, "password": password})
    return json.loads(out)["access_token"]


def upload(base: str, anon: str, token: str, payload: list[dict]) -> None:
    headers = {"apikey": anon, "Authorization": f"Bearer {token}", "Prefer": "resolution=merge-duplicates,return=minimal"}
    for i in range(0, len(payload), 500):
        _request("POST", f"{base}/rest/v1/tasks?on_conflict=id", headers, payload[i:i + 500])


def load_env_file(path: str) -> None:
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                k, v = line.split("=", 1)
                os.environ.setdefault(k.strip(), v.strip().strip('"').strip("'"))


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("csv", help="CSV exportado de Notion")
    ap.add_argument("--dry-run", action="store_true", help="no sube nada, solo muestra el resultado")
    ap.add_argument("--env-file", help="archivo KEY=VALUE con las variables SUPABASE_*")
    args = ap.parse_args(argv)
    if args.env_file:
        load_env_file(args.env_file)

    rows, warnings = read_rows(args.csv)
    for w in warnings:
        print(f"AVISO {w}", file=sys.stderr)
    now_iso = datetime.now(timezone.utc).isoformat()
    payload = [r.to_payload(now_iso) for r in rows]
    print(f"{len(payload)} tareas no terminadas para importar.")
    if args.dry_run:
        for p in payload:
            print(f"  [{p['status']:<5}] {p['priority'] or '-':<6} {p['size'] or '-':<2} {p['due_date'] or '':<10} {p['due_time'] or '':<5} {p['title']}")
        return 0

    try:
        base = os.environ["SUPABASE_URL"].rstrip("/")
        anon = os.environ["SUPABASE_ANON_KEY"]
        email, password = os.environ["SUPABASE_EMAIL"], os.environ["SUPABASE_PASSWORD"]
    except KeyError as e:
        raise SystemExit(f"Falta la variable de entorno {e.args[0]}")
    token = login(base, anon, email, password)
    upload(base, anon, token, payload)
    print("Listo.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
