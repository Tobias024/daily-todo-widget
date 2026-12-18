// Cliente mínimo de Google Calendar API v3 (fetch, sin SDK).
import type { GEvent } from "./mapping.ts";

const API = "https://www.googleapis.com/calendar/v3";

export class GoogleError extends Error {
  constructor(readonly status: number, body: string) {
    super(`Google ${status}: ${body.slice(0, 300)}`);
  }
}

export async function accessToken(clientId: string, clientSecret: string, refreshToken: string): Promise<string> {
  const res = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      client_id: clientId, client_secret: clientSecret, refresh_token: refreshToken, grant_type: "refresh_token",
    }),
  });
  if (!res.ok) throw new GoogleError(res.status, await res.text());
  return (await res.json()).access_token;
}

export class Calendar {
  constructor(private token: string, private calendarId: string) {}

  private url(path = "") {
    return `${API}/calendars/${encodeURIComponent(this.calendarId)}/events${path}`;
  }

  private async call(method: string, url: string, body?: unknown): Promise<Response> {
    const res = await fetch(url, {
      method,
      headers: { Authorization: `Bearer ${this.token}`, "Content-Type": "application/json" },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    if (!res.ok) throw new GoogleError(res.status, await res.text());
    return res;
  }

  /** Página de events.list: con syncToken trae solo lo cambiado (incluye borrados). */
  async list(params: { syncToken?: string; pageToken?: string }) {
    const q = new URLSearchParams({ maxResults: "250", showDeleted: params.syncToken ? "true" : "false" });
    if (params.syncToken) q.set("syncToken", params.syncToken);
    if (params.pageToken) q.set("pageToken", params.pageToken);
    const res = await this.call("GET", `${this.url()}?${q}`);
    return await res.json() as { items?: GEvent[]; nextPageToken?: string; nextSyncToken?: string };
  }

  /** Crea con id fijo; si ya existe (409, incluso borrado) lo actualiza. Idempotente. */
  async upsert(id: string, ev: GEvent): Promise<string> {
    try {
      await this.call("POST", this.url(), { ...ev, id });
    } catch (e) {
      if (!(e instanceof GoogleError) || e.status !== 409) throw e;
      await this.call("PATCH", this.url(`/${encodeURIComponent(id)}`), ev);
    }
    return id;
  }

  /** Actualiza un evento existente (p. ej. importado del calendario, con id ajeno). */
  async patch(id: string, ev: GEvent): Promise<void> {
    await this.call("PATCH", this.url(`/${encodeURIComponent(id)}`), ev);
  }

  async delete(id: string): Promise<void> {
    try {
      await this.call("DELETE", this.url(`/${encodeURIComponent(id)}`));
    } catch (e) {
      if (e instanceof GoogleError && (e.status === 404 || e.status === 410)) return; // ya no estaba
      throw e;
    }
  }
}
