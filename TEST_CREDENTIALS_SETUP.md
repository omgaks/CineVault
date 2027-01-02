# Private test build credentials (b8 onward)

Private Universal test builds (for example b8) need working online services to test automatic classification, artwork and subtitle search. This guide covers the provider accounts, credential types, which restrictions each provider actually supports, and the exact GitHub secret names. **Production credentials stay untouched.** Never paste a secret value into chat, an issue, a commit, a log or a screenshot.

## Important: what "restricted" can and cannot mean here

Anything compiled into an APK can be extracted by whoever holds the file. A test key therefore protects production by being **separate** (it can be revoked or regenerated without touching the production app) and by being delivered **privately and encrypted**, not by being secret inside the APK. None of the four providers below offers Android-app or package-name restrictions for its key.

| Provider | Account | Credential CineVault uses | Separate test credential? | Supported restrictions | If it leaks |
|---|---|---|---|---|---|
| TMDB | Free account at themoviedb.org, then request API access (Settings › API) | **API Read Access Token** (v4 bearer; CineVault's `TMDB_TOKEN`) | Practical route: a **separate TMDB account** for testing (the token belongs to the account's API application) | None for domain or app. TMDB rate-limits by IP, not key | Regenerate in Settings › API |
| OMDb | Free key requested at omdbapi.com (email confirmation) | **API key** (`apikey` parameter) | Request a **second free key** with a different email | None. The free tier is limited to 1,000 requests a day | Request a new key and stop using the old one |
| OpenSubtitles | Free account at opensubtitles.com | **API consumer key** (`Api-Key` header) from Profile › API consumers › New consumer | **Yes**: create a separate consumer named, for example, "CineVault test" | None for domain or app. Usage is tracked per consumer, and downloads are limited per account | Delete that consumer and create a new one |
| SubDL | Free account at subdl.com | **API key** from the account's API page | Not confirmed whether more than one key per account is possible; use a **separate account** if separation is needed | None found. Provider daily call limit applies | Regenerate from the API page, if offered, or retire the account |

Optional: **Fanart.tv** personal API key (`FANART_API_KEY`) improves artwork variety but is not required for these tests. The same separation advice applies.

## GitHub secrets (repository › Settings › Secrets and variables › Actions)

Add these **new** secrets. Do not rename or reuse the production ones (`TMDB_TOKEN`, `OMDB_API_KEY`, `FANART_API_KEY`, `OPENSUB_API_KEY`, `SUBDL_API_KEY`), which only the production workflow reads.

| Secret name | Value |
|---|---|
| `TEST_TMDB_TOKEN` | TMDB API Read Access Token (the long token, not the 32-character v3 key) |
| `TEST_OMDB_API_KEY` | OMDb API key |
| `TEST_OPENSUB_API_KEY` | OpenSubtitles test consumer's API key |
| `TEST_SUBDL_API_KEY` | SubDL API key |
| `TEST_FANART_API_KEY` | *(optional)* Fanart.tv personal key |

## How the private test workflow will use them

- **Scope:** only the private test-build workflow reads the `TEST_` secrets, and only on the owner-triggered private branch. Each secret is written into the build's temporary `local.properties` and never printed.
- **Missing key:** that service is reported in the app as "isn't set up in this build (no API key)". The build does not fail.
- **Delivery:** the APK is delivered encrypted and privately as before. Public Actions artifacts are never used for a plaintext APK.
- **After testing:** revoke or regenerate the test keys whenever a test APK is retired or might have been shared.

## Checking a test build without exposing keys

After installing, open a film and use Subtitle Studio's search. The status line reports per provider whether the key is missing, refused, busy, failing, or returned no results. Library posters and genres appearing show that TMDB works. Settings › Diagnostics › Session records outcomes only, never keys.
