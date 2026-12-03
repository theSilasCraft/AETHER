# Optional friends/social backend

AETHER's friends system is local-first and works without a server: add/remove friends, groups,
favourites, notes, requests, blocking, privacy flags and search are persisted in
`config/friends.json`. The launcher also exposes an optional HTTP contract for a backend that
the user owns. No backend is bundled, and no credential is embedded.

## Configuration

Settings → Privacy / Friends:

- **Backend URL** — base HTTPS URL, e.g. `https://social.example.com`
- **Backend token** — bearer token issued by that backend

Both values are user-supplied and stored locally. Do not put them in source control.

## Contract used by `social` / `friends` clients

The client sends authenticated JSON requests with `Authorization: Bearer <token>`:

| Method | Path | Purpose |
|---|---|---|
| GET | `/v1/friends` | list accepted friends and presence |
| POST | `/v1/friends/requests` | send a request (`{"name": "..."}`) |
| GET | `/v1/friends/requests` | incoming/outgoing pending requests |
| POST | `/v1/friends/requests/{id}/accept` | accept |
| POST | `/v1/friends/requests/{id}/reject` | reject |
| DELETE | `/v1/friends/{id}` | remove |
| POST | `/v1/friends/{id}/block` | block |
| GET | `/v1/presence` | own presence and privacy flags |
| PUT | `/v1/presence` | publish presence/status visibility |
| POST | `/v1/messages` | optional private message |

The exact payload types are represented by the records in `social` and `friends`. A backend
must authenticate users itself, enforce authorization on every friendship/message operation,
rate-limit requests, avoid logging tokens and return stable error codes. AETHER does not
provide account identity or a hosted database for this feature; the Microsoft/Minecraft
identity is separate from any social backend identity.

## Privacy defaults

- Status sharing and incoming requests are enabled by default but can be disabled locally.
- Blocking removes the friend from the visible active list and is persisted.
- Reports, if configured by a backend, must go to that backend/operator; AETHER has no central
  moderation service and must not imply one exists.

## Failure behaviour

If the backend URL is empty or unreachable, the local friend list remains usable and the UI
reports that sync is unavailable. It does not silently drop local data or pretend a request was
delivered. This is why the feature is documented as **local-first with optional backend**,
not as a finished hosted social network.
