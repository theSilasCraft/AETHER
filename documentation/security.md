# Security and privacy

## Credentials

- AETHER never asks for a Microsoft password. Authentication uses Microsoft's OAuth 2.0
  device-code flow. The user approves the code in Microsoft's own browser page.
- A public Microsoft client ID is built in, so sign-in needs no setup. It is the public
  client ID used by the official Minecraft Launcher: an identifier, not a secret, and not tied
  to a user. A custom Entra application ID can be set instead and is stored in
  `config/aether.json`; no client secret exists in the project. For a dedicated distribution,
  register an Entra app and set its ID in Settings → Accounts.
- Access and refresh tokens are stored in `accounts.enc` using AES-256-GCM with a random 96-bit
  IV. The client ID that issued a session is stored with that account, so changing or clearing
  the global default does not invalidate existing sessions. The key is generated locally in `.aether-key`. On POSIX systems both files are restricted
  to owner read/write (`0600`); on Windows they inherit the user profile ACL.
- Tokens are never written to logs. The game-command logger redacts `--accessToken`.
- The CurseForge API key is stored in the user configuration and sent only to the official
  CurseForge endpoint. It is not written to the source tree.
- Optional friends/social backend tokens are supplied by the user; there is no bundled
  credential or hidden endpoint.

**At-rest limitation:** the AES key is stored next to the vault. This protects against casual
file inspection and accidental backups, not a local attacker who can read the user's whole
profile. For stronger protection, integrate the macOS Keychain / Windows Credential Manager /
libsecret. That is a documented hardening step, not a claim already made.

## Downloads and files

- Every Mojang artifact and mod file with a published hash is verified before being moved into
  place. A missing expected hash fails closed for required artifacts.
- `.part` files are removed after failures and cancellation.
- Zip extraction rejects absolute paths, `..` traversal and entries that escape the target
  directory (`ZipSafety`).
- Installation paths are built from sanitized IDs and fixed roots, not raw user input.
- JSON parsing is strict, depth-limited and rejects non-finite numbers; corrupt config falls
  back to defaults instead of executing anything.
- Mod metadata and project descriptions are untrusted text and are rendered, never evaluated.

## Network

- All HTTP goes through the shared `Http` client with a descriptive User-Agent, timeouts,
  bounded retries and sanitized error messages.
- TLS is handled by the JDK; no certificate validation is disabled.
- API credentials are never sent to third-party hosts.
- Modrinth/CurseForge downloads honor the platform's download URL. If a project restricts
  downloads, AETHER links to the official project page rather than bypassing it.

## Behaviour boundaries

AETHER explicitly does **not** implement anti-cheat bypasses, unauthorized exploitation,
hidden-information ESP, base finding, or automation that gains an unfair advantage. The block
highlight styles only the block the player is already targeting. Cosmetics are appearance-only.
The friends system is local-first and does not scrape or upload contact data.

## Reporting

If you find a security issue in this deliverable, treat it as sensitive: do not open a public
issue containing tokens, account identifiers or exploit details. Provide a minimal reproduction
and the affected module to the project owner privately.
