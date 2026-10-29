# Smart Cat Feeder

A personal cat feeder still in development. An ESP32 runs the feeder, a FastAPI service stores schedule presets and sends commands, and an Android app is the remote control.

The Android interface works, and it is not a finished design. There are no screenshots here on purpose.

The phone never talks to the ESP32. It calls FastAPI. FastAPI talks to the feeder over MQTT. PostgreSQL stores the schedule library. The ESP32 keeps the last active schedule on the board, so a feeding time can still be recognized if the backend or the Internet is down. A scheduled slot currently logs that it would feed. The motor and the water pump have not been verified from the app.

## What is in place

- Schedule presets with 1–3 feeding slots. Each slot has a time and 1–3 food compartments. At most one preset is active. Creating a preset does not activate it.
- Manual feed, water, and stop from the app. Water is limited to 1–30 seconds. Feed and water are rate-limited on the server.
- English and Bulgarian. English is the default. The first launch asks for a language, and Settings can change it later. Schedule names stay as typed.
- The phone build calls `https://smartcatfeeder.duckdns.org` and sends the access key from encrypted preferences. There is no login screen.

## Not finished

- The Android screens are an early layout.
- Physical dispensing and pumping have not been confirmed.
- The `emulator` build still points at `http://10.0.2.2:8002/`, and Compose does not publish port 8002.
- The board's restored clock does not include time it spent powered off.
- Backups, feeding history, sensors, and notifications are not part of this version.

## Stack

| | |
| --- | --- |
| Android | Kotlin, Jetpack Compose. Open the `android/` folder in Android Studio. |
| Backend | Python, FastAPI, PostgreSQL, SQLAlchemy, Alembic. |
| Device | ESP32 firmware in `firmware/cat_feeder_controller/`. |
| Messaging | Eclipse Mosquitto. The API uses the Paho MQTT client. |
| Server | Docker Compose. Caddy and DuckDNS stay in a separate repository. |

## How it connects to the infrastructure server

Caddy and DuckDNS are not in this repository. Clone [D14m0nDS/InfrastructureServer](https://github.com/D14m0nDS/InfrastructureServer) separately and start it before this stack. That project also serves FormulaTracker. Do not add a second Caddy or DuckDNS service here.

```mermaid
flowchart LR
  phone[Android phone]
  caddy[Caddy]
  api[cat-feeder-api]
  db[(PostgreSQL)]
  mqtt[Mosquitto]
  esp[ESP32]

  phone -->|HTTPS and X-API-Key| caddy
  caddy -->|cat-feeder-api:8000| api
  api --> db
  api -->|mqtt:1883| mqtt
  esp -->|LAN address:1883| mqtt
```

On the server, Caddy's site `smartcatfeeder.duckdns.org` reverse-proxies to `cat-feeder-api:8000`. Caddy does not ask for a password on this hostname. FastAPI checks the `X-API-Key` header. FormulaTracker uses Caddy basic auth; this app does not.

The API container joins the external Docker network `reverse-proxy` with the alias `cat-feeder-api`. On that same Compose project network it reaches PostgreSQL as `db:5432` and Mosquitto as `mqtt:1883`. PostgreSQL and Mosquitto stay off `reverse-proxy`.

Published ports:

| Port | Who | Exposure |
| --- | --- | --- |
| 443, and 80 for certificates | Caddy, in the infrastructure project | Public HTTPS for `smartcatfeeder.duckdns.org` |
| none | FastAPI and PostgreSQL | Container network only |
| 1883 | Mosquitto, bound to `0.0.0.0:1883:1883` | LAN IPv4 only. No TLS. The ESP32 uses the Docker host's LAN address, port 1883. |

Do not publish the API or the database on the host, and do not forward port 1883 on the router.

`GET /health` is public and returns `{"status":"ok"}`. `/docs` stays off unless `CATFEEDER_EXPOSE_DOCS=true`. Leave that unset on the server.

## Run the stack

Prerequisites: Docker Desktop with Compose V2, and the infrastructure project already running so the `reverse-proxy` network exists. The database volume is external:

```powershell
docker network create reverse-proxy
docker volume create cat-feeder-system_postgres-data
```

Skip those two commands if they already exist. Copy `.env.example` to `.env` and replace the placeholders. The API key must be at least 32 characters. `MQTT_USERNAME` is `catfeeder-api`. Copy `MQTT_PASSWORD` from the gitignored `mosquitto/config/mqtt.local.env` on the server.

```powershell
docker compose up -d --build
```

When only Python code changed, rebuild the API image. Recreating the container without `--build` can leave the old code running:

```powershell
docker compose up -d --build --no-deps api
```

Recreating the API can publish a schedule sync. Do that in a planned window. Do not call feed or water just to test the deploy.

Run Alembic inside the API image. The host does not need its own Alembic install, and PostgreSQL is not published on the host:

```powershell
docker-compose run --rm --no-deps -v "${PWD}/backend:/app" -w /app api alembic upgrade head
```

## Android

The `phone` variant is the one that matches the server:

`https://smartcatfeeder.duckdns.org/`

Put the same API key in the app's Settings screen. It is stored in encrypted preferences, not in the APK. The key can still be extracted from the phone.

The `emulator` variant is not usable against the current Compose file, because it still targets port 8002 and that port is not published.

## ESP32

Copy `firmware/cat_feeder_controller/secrets.h.example` to `secrets.h` in the same folder. Set the Wi-Fi details, the Docker host's LAN address, and the `catfeeder-device` password. `secrets.h` is gitignored. The broker port is `1883`.

MQTT reconnect waits between attempts and does not block the local schedule check.

## API

Schedule and device routes require `X-API-Key`. A missing or wrong key returns 401.

| Route | Purpose |
| --- | --- |
| `GET /health` | Public liveness check. |
| `POST /schedule` | Create an inactive preset. |
| `GET /schedule` | List presets. |
| `GET /schedule/active` | Read the active preset. 404 when none is active. |
| `GET /schedule/{id}` | Read one preset. |
| `PUT /schedule/{id}` | Change the name and slots. |
| `DELETE /schedule/{id}` | Delete a preset. |
| `POST /schedule/{id}/activate` | Make this the only active preset. |
| `POST /schedule/{id}/deactivate` | Clear the active flag. |
| `POST /device/feed` | Ask for 1–3 compartments. |
| `POST /device/water` | Run the pump for 1–30 seconds. |
| `POST /device/stop` | Stop the current action. |
| `GET /device/status` | Ask the ESP32 for its current status and wait for the reply. |

A successful HTTP response means the backend accepted the request. It does not mean food or water was dispensed.

## MQTT

Anonymous clients are rejected. Two accounts are defined in `mosquitto/config/acl`:

| Account | Read | Write |
| --- | --- | --- |
| `catfeeder-api` | `catfeeder/device/command-result`, `catfeeder/device/status` | `catfeeder/device/commands` |
| `catfeeder-device` | `catfeeder/device/commands` | `catfeeder/device/command-result`, `catfeeder/device/status`, `catfeeder/device/telemetry` |

`mosquitto/create-mqtt-passwords.ps1` creates the gitignored password files. It does not print the passwords. Do not run it on the live broker unless you mean to rotate both passwords. After a rotation, update `.env` and `secrets.h`, then reload the broker in a planned window.

## Secrets

Do not commit `.env`, `firmware/cat_feeder_controller/secrets.h`, `mosquitto/config/mqtt.local.env`, or `mosquitto/config/passwords`. The DuckDNS token and Caddy account email stay in the infrastructure project's `.env`.
