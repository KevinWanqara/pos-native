# Wanqara POS Native (prototype)

Native Android POS in Kotlin + Jetpack Compose. It mirrors the commerce POS of
`wanqara-10-front` (same login validations, same sale math, same payload to
`POST v2 /pos/sales`) and prints through the `Printers-Wanqara20-Android` app with the
same `wanqaraprintermobile:` URLs the web uses.

Target: low-end devices (4 GB RAM), Android 11+ (`minSdk 30`, `targetSdk 36`).

- Web ↔ native function map: [`docs/FUNCTION_MAP.md`](docs/FUNCTION_MAP.md)

## Build and run

1. Open the folder in Android Studio (same AGP/Kotlin/Gradle as the printers app).
2. Optional: set the backend host and printers app package in `local.properties`:
   ```
   POS_API_HOST=system.wanqara.org
   PRINTER_APP_PACKAGE=com.printerswanqara.release
   ```
   Defaults: `system.wanqara.net` and `com.printerswanqara.release`. Environment variables
   with the same names also work. The app talks to `https://<POS_API_HOST>/api/v1/`.
3. Build variants:
   - `debug` for development (`com.wanqara.posnative.debug`).
   - `staging` for device performance tests: minified like release, signed with the debug key.
     `./gradlew assembleStaging` → `app/build/outputs/apk/staging/`.
   - `release` needs your own signing config.
4. Unit tests: `./gradlew testDebugUnitTest` (sale math against backend fixtures, cart,
   payments, login validation, print URLs).

## Login

The web reads the company from its subdomain. The native app asks for it in the
first field: a 13-digit RUC (checked with `tenants/verify-ruc`, like the printers app) or
the subdomain (for example `miempresa`). It is sent as the `X-tenant` header.

## Flow

Login → subsidiary selection (like the web SubsidiarySelector: auto-selects when there is only one) → cash register check / opening →
POS (products + sale) → payment → save → print ticket through the printers app.

Sale options live in the ⋮ button next to the product search (also in the sale header):
saved sales, save this sale, quote mode, general discount and surcharge, reprint / PDF of
the last sale, change subsidiary, log out. A long press on a product opens its info
(images, SKUs, description, stock per warehouse).

Clients: "Ingresa Cédula o RUC" + Enter opens the quick client form, which looks the
identity up in the company's records and the SRI registry
(`POST /general/cadastres/identity`) and applies the web's rules. The person button
opens the "Personas" list.

Hardware keyboard: F1 focuses the product search, F4 goes to payment; on the payment
screen F4 adds cash, then finishes the sale. Escape goes back. The key hints are not
drawn, since phones have no F keys.

## Why it should be faster than the web POS on 4 GB devices

Test speed with the `staging` build. `debug` builds run Compose without R8 and with
debug checks, and are several times slower; they are not representative.

- No WebView: Compose lists (`LazyVerticalGrid`) only compose visible cards. Compose BOM 2025.08 (Compose 1.9, faster lazy lists and text).
- Product card quantity badges read one entry of a state map, so adding a product redraws only that card.
- Baseline profile (`app/src/main/baseline-prof.txt` + ProfileInstaller): the POS code
  is compiled ahead of time on first launch instead of running interpreted/JIT.
- API responses are decoded straight from the network stream on an IO thread, and the
  product pages (40 per request instead of the web's 100) are mapped on a background thread: the main thread only swaps lists.
- The cart recalculates only the line that changed (15-decimal math), not every line.
  The web recalculates every detail and persists the whole `posStore` to encrypted
  localStorage on every change.
- Search: loaded products are filtered on each keystroke while the request runs;
  scanner codes are matched against the cart and loaded products before any request.
- First catalog page per category is cached and painted instantly, then refreshed.
- Product images are decoded at thumbnail size (192 px) in RGB_565, with a 15 % memory
  cache and a 64 MB disk cache.
- Only the server fields the POS uses are parsed; `raw` objects are kept only where the
  sale payload needs them. Subsidiary `image.base64` is dropped at login.
- No DI framework, no navigation library, no `material-icons-extended`; R8 on `staging`
  and `release`.

## Theme

Always the light Wanqara theme (BLUE_THEME), whatever the device theme: force-dark is
off and text styles carry no color, so button text keeps the button's content color.

## Status

Prototype for device testing. See "Not ported yet" at the end of
`docs/FUNCTION_MAP.md` for what is missing.
