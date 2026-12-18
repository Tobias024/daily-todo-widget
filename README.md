# Daily todo widget

App Android personal con widget de pantalla de inicio que reemplaza el tablero *Daily todo* de Notion.
Offline-first: todo se guarda en Room y se sincroniza con Supabase (Postgres) cuando hay red.

**Stack:** Kotlin · Jetpack Compose (app) · Jetpack Glance (widget) · Room · WorkManager · supabase-kt · Supabase Auth + RLS.

## Qué hace

| | |
|---|---|
| App | Tablero Kanban (To do / Doing / Done) y vista agrupada por prioridad. Crear, editar y borrar tareas con título, estado, prioridad (Must/Should/Could/Won't), talle (XS–XL), fecha, hora opcional y notas. |
| Widget | Tareas de hoy y vencidas que no están en Done, agrupadas por estado, con chip de prioridad en color, talle y hora. Orden: prioridad (Must primero) y después hora. |
| Check | Toca el check → Done (queda tachada en un grupo *Done* hasta fin del día); otro toque → To do. |
| Navegación | Tocar el título abre la tarea en la app; **+** abre la carga de una tarea nueva; ⟳ fuerza una sync. |
| Recordatorios | Notificación a la hora de la tarea (si tiene hora y no está en Done). Se reprograman al reiniciar el teléfono. |
| Actualización | El widget se redibuja en cuanto cambia la base local (Flow de Room) y cada 30 min. Lista con scroll, redimensionable (mínimo 4x2), con la estética terminal. Muestra la hora de la última sync. |

### Estética

Versión 2: estilo terminal tipo Breeze-dark / Konsole, con los mismos tokens de diseño que [Mobile-File-system](https://github.com/Tobias024/Mobile-File-system) (rama `feature/terminal-gallery`): paleta azulada oscura, **JetBrains Mono** en toda la app, esquinas chicas (4/6/10 dp) y ventana translúcida que deja ver apenas el fondo de pantalla. Es siempre oscura (reemplaza el tema claro/oscuro de la v1). El widget usa la misma paleta con la monoespaciada del sistema, porque Glance no admite fuentes propias.

<p><img src="app/src/test/snapshots/images/app.dailytodo.ui_ScreenshotTest_kanban.png" width="32%" /> <img src="app/src/test/snapshots/images/app.dailytodo.ui_ScreenshotTest_porPrioridad.png" width="32%" /></p>

Las capturas se generan sin dispositivo con Paparazzi: `./gradlew recordPaparazziDebug`.

### Arquitectura

```
UI (Compose) ─┐                         ┌─ SyncWorker (WorkManager, requiere red)
Widget (Glance)┼─> TaskRepository ─> Room ┤     push: filas dirty (incl. tombstones) -> upsert
Notificaciones┘     (única escritura)      └─    pull: filas con synced_at >= cursor -> merge
```

- **Cola offline:** cada cambio se escribe en Room con `dirty = 1`; los borrados son *tombstones* (`deleted = 1`). WorkManager corre la sync cuando vuelve la red (con backoff exponencial).
- **Conflictos:** last-write-wins por `updated_at` (lo fija el cliente). El pull incremental usa `synced_at`, que fija siempre el servidor por trigger, así no depende del reloj del teléfono.
- **Sesión:** la sesión de Supabase Auth se guarda cifrada con AES-256-GCM y una clave del **Android Keystore** (`SecureSessionManager`). Sin red, la sesión guardada sigue habilitando la app.
- **Claves:** `SUPABASE_URL` y `SUPABASE_ANON_KEY` se leen de `local.properties` o de variables de entorno al compilar y se inyectan en `BuildConfig`. Ninguna está en el repo.

```
app/src/main/java/app/dailytodo/
  domain/        Task (entidad), enums, TaskRules (orden, filtro del widget, agrupación)
  data/local/    Room: AppDatabase, TaskDao, Converters
  data/remote/   supabase-kt, RemoteTask (DTO), SecureSessionManager, KeystoreCipher
  data/          TaskRepository, SyncStatusStore (última sync + cursor)
  sync/          SyncEngine (push/pull), SyncWorker + SyncScheduler
  notify/        ReminderScheduler (AlarmManager), ReminderReceiver, BootReceiver
  widget/        TaskWidget (Glance), acciones, receiver
  ui/            Compose: tablero, edición, login, tema
supabase/migrations/0001_tasks.sql   tabla, trigger y políticas RLS
supabase/migrations/0002_gcal_sync.sql  sync con Google Calendar (pg_cron, pg_net, Vault)
supabase/functions/gcal-sync/        Edge Function de la sync con Calendar
scripts/import_notion_csv.py         migración desde Notion
```

## 1. Crear el proyecto de Supabase

1. En <https://supabase.com/dashboard> → **New project** (región cercana, p. ej. São Paulo).
2. **SQL Editor** → pegá el contenido de [`supabase/migrations/0001_tasks.sql`](supabase/migrations/0001_tasks.sql) → **Run**.
   Crea `public.tasks`, el trigger de `synced_at` y las políticas RLS (cada usuario solo ve sus filas).
   (Con la CLI: `supabase link --project-ref <ref>` y `supabase db push`.)
3. **Tu cuenta:** la creás desde la app la primera vez (*¿No tenés cuenta? Crear una*), con cualquier email tuyo y una contraseña nueva (mínimo 6 caracteres). Si el proyecto tiene activada la confirmación de email (viene así por defecto), te llega un mail: tocá el link y volvé a la app a iniciar sesión. Si el link termina en una página que no carga (`localhost`), no importa: la cuenta queda confirmada igual.
   Alternativa sin mail: **Authentication → Users → Add user → Create new user** marcando *Auto Confirm User*.
4. Opcional, una vez creada tu cuenta: **Authentication → Sign In / Providers** → desactivá *Allow new users to sign up* para que nadie más se registre en tu proyecto (aunque se registren, RLS les impide ver tus tareas).
5. **Project Settings → API Keys**: copiá la **Project URL** y la **anon / publishable key**.
   ⚠️ Nunca uses la `service_role` / secret key en la app ni en el script.

## 2. Cargar las claves

```bash
cp local.properties.example local.properties   # local.properties está en .gitignore
```

Completá `sdk.dir`, `SUPABASE_URL` y `SUPABASE_ANON_KEY`. Alternativa (CI, etc.): exportarlas como variables de entorno con esos mismos nombres; `local.properties` tiene prioridad.

## 3. Migrar desde Notion (una sola vez)

1. En Notion, en la base *Checklist del día*: **⋯ → Export → Markdown & CSV** y descomprimí el `.csv`.
   Columnas esperadas: `Tarea, Estado, Prioridad, Talle, Fecha, Notas`.
2. Variables (o un `.env` a partir de `.env.example`, que git ignora):

```bash
cp .env.example .env    # completar
python3 scripts/import_notion_csv.py ~/Downloads/Checklist.csv --env-file .env --dry-run   # revisar
python3 scripts/import_notion_csv.py ~/Downloads/Checklist.csv --env-file .env            # importar
```

- Importa solo las tareas que **no** están en Done.
- Inicia sesión con tu usuario, así las filas pasan por RLS con tu `user_id`.
- Entiende estados en inglés/español (`To do`, `Not started`, `In progress`, `Done`, …), prioridades con emoji (`🔴 Must`) y fechas tipo `December 15, 2026 3:00 PM`, `15/12/2026`, `2026/12/15` o `16 de diciembre de 2026` (en rangos toma el inicio). Lo que no reconoce lo avisa y lo deja vacío.
- Es idempotente: re-ejecutarlo actualiza en vez de duplicar.
- Borrá el CSV y el `.env` cuando termines; `*.csv` y `.env` están en `.gitignore`.

Tests del parser (sin red, con datos ficticios): `python3 scripts/tests/test_import_notion_csv.py`.

## 4. Compilar e instalar el APK

Requisitos: JDK 17+ y Android SDK 35 (o Android Studio, que trae ambos).

```bash
./gradlew testDebugUnitTest      # tests de las reglas (orden, filtro del widget)
./gradlew assembleDebug          # -> app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

O en Android Studio: *Open* → carpeta del repo → ▶ Run. El workflow de GitHub Actions compila el APK en cada push y lo deja como artefacto (sin claves: para uso real compilá localmente con tu `local.properties`).

En el teléfono:
1. Abrí la app, iniciá sesión y aceptá el permiso de **notificaciones**.
2. Para que los recordatorios lleguen al minuto exacto en Android 14+: *Ajustes → Apps → Daily todo → Alarmas y recordatorios* → permitir. Sin ese permiso se usan alarmas inexactas (pueden llegar unos minutos tarde).
3. Mantené presionado el inicio → **Widgets** → *Daily todo · Hoy* (4x2, redimensionable).

## 5. Sincronización con Google Calendar (opcional)

Reemplaza la sincronización hecha por IA con un proceso determinístico, **por polling** (sin webhooks):

```
Google Calendar ──(pg_cron cada 5 min → Edge Function gcal-sync: events.list + syncToken)──▶ tasks
tasks ──(trigger AFTER INSERT/UPDATE → pg_net → gcal-sync {task_id})──▶ Google Calendar
```

| Tarea | Evento |
|---|---|
| Título | Título (las tareas en Done llevan `✓ ` adelante) |
| Fecha sin hora | Evento de día completo |
| Fecha + hora | Evento con duración según talle: XS 15 min, S 30, M 1 h, L 2 h, XL 4 h (sin talle: 30 min) |
| Notas | Descripción |
| Borrada o sin fecha | Se borra el evento |

- **Calendar → ToDo:** eventos nuevos (desde ayer en adelante) se importan como tareas To do; cambios de título, fecha, hora o descripción y borrados se aplican a la tarea vinculada. Si ya existe una tarea con el mismo título y fecha (p. ej. creada por la sincronización anterior), se vincula en vez de duplicarla. Los eventos **recurrentes no se importan**. Prioridad, talle y estado se manejan solo en el ToDo.
- **Conflictos:** gana el cambio más reciente (`updated` del evento contra `updated_at` de la tarea).
- **Sin loops:** cada tarea guarda `gcal_event_id` y `gcal_fingerprint` (hash de los campos sincronizados en el último sync). El trigger solo llama a la función si el hash cambió, y lo que escribe la sincronización deja el hash al día. Los eventos creados desde tareas usan un id derivado del uuid de la tarea, así que reintentos o llamadas simultáneas no duplican eventos.
- **Seguridad:** la función se autentica con un secreto aleatorio generado en Vault (`gcal_sync_secret`), que comparten pg_net y la función; nunca sale de la base.

Código: [`supabase/functions/gcal-sync/`](supabase/functions/gcal-sync) · SQL: [`supabase/migrations/0002_gcal_sync.sql`](supabase/migrations/0002_gcal_sync.sql) · tests del mapeo: `deno test supabase/functions/gcal-sync/`.

### Puesta en marcha

En un proyecto nuevo: correr `0002_gcal_sync.sql`, desplegar la función con `supabase functions deploy gcal-sync` (usa `supabase/config.toml`, sin verificación JWT) y guardar su URL en Vault:

```sql
select vault.create_secret('https://<REF>.supabase.co/functions/v1/gcal-sync', 'gcal_sync_url');
```

Credenciales de Google (una sola vez):

1. [Google Cloud Console](https://console.cloud.google.com/) → proyecto nuevo → **APIs y servicios → Biblioteca** → habilitar **Google Calendar API**.
2. **Pantalla de consentimiento de OAuth**: tipo *Externo*, completá lo mínimo y agregá tu email como usuario de prueba. Después **Publicar app** (*En producción*): en modo *Prueba* el refresh token vence a los 7 días. Como es de uso personal no hace falta verificarla (Google muestra un aviso de app no verificada: *Avanzado → Ir a…*).
3. **Credenciales → Crear credenciales → ID de cliente de OAuth → App de escritorio** → descargá el JSON.
4. `python3 scripts/google_oauth_setup.py ~/Downloads/client_secret_XXXX.json` → aceptás en el navegador y el script imprime `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` y `GOOGLE_REFRESH_TOKEN`.
5. Supabase → **Edge Functions → Secrets** → cargá esos 3 valores. Opcionales: `GCAL_CALENDAR_ID` (por defecto `primary`; se recomienda un calendario dedicado), `GCAL_TIMEZONE` (por defecto `America/Argentina/Buenos_Aires`), `GCAL_IMPORT_DAYS_BACK` (por defecto `1`), `GCAL_USER_ID` (solo si hay más de un usuario).
6. **Apagá la sincronización por IA** para que no compitan.

En los 5 minutos siguientes corre el primer ciclo: sube las tareas con fecha y trae los eventos. Estado y último error: tabla `gcal_sync_state`; respuestas de cada llamada: `select * from net._http_response order by id desc limit 10;`.

## Criterios de aceptación: cómo verificarlos

| Criterio | Prueba |
|---|---|
| Tarea creada en la app aparece en el widget en < 5 s | Crear una tarea con fecha de hoy → volver al inicio. El widget lee de Room y se actualiza al instante; no depende de la red. |
| Tachar en el widget se refleja en la app y en Supabase | Tocar el check → la app la muestra en Done; en Supabase *Table Editor → tasks* cambia `status` a `DONE` tras la sync. |
| Sin conexión todo sigue andando | Modo avión → crear/editar/tachar. La barra de la app muestra "N en cola". Al volver la red, WorkManager sincroniza solo y la hora de *Sync* se actualiza en app y widget. |
| El repo no contiene claves ni datos reales | `local.properties`, `.env`, `*.csv` (salvo el fixture ficticio de tests) y keystores están en `.gitignore`. |

## Fuera del MVP

iOS, tableros compartidos.

## Licencia

[GPL-3.0](LICENSE). La fuente JetBrains Mono se distribuye bajo la [SIL Open Font License 1.1](licenses/JetBrainsMono-OFL.txt). Cualquiera puede usar, modificar y redistribuir la app; las versiones modificadas que se distribuyan tienen que publicarse con la misma licencia y su código fuente.
