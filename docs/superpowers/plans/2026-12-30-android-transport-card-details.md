# Android Transport Card — Pills, View Details & Source Link Implementation Plan

> **For agentic workers:** executed inline (superpowers:executing-plans) with TDD per task and MULTIPLE fresh-context whole-branch reviews at the end (owner asked for several rounds — "elephant/goldfish": re-review until clean, not a single pass).

**Goal:** Bring the Android "How to get there" (transport) option cards up to the standard of the app's other section cards — a full row of pills/badges, a comprehensive **View Details** modal reusing `ItemDetailSheet`, and a source hyperlink to the actual route — surfacing only data already in the transport payload (no invented data).

**Architecture:** All changes live in `feature/results` (one file, `sections/info/TransportLegParts.kt`, plus one new hand-authored strings file and tests). Reuse the existing shared kit: `InfoPill`/`Tone` for pills, `ItemDetailSheet` + `DetailContent`/`DetailRow` for the modal (its footer already renders a booking/source link via `rememberLinkOpener`), `ViewDetailsButton` + the `var detail by remember { mutableStateOf<DetailContent?>(null) }` host pattern used by `EventsParts`/`ActivitiesSection`, and `detailFacts(...)`.

**Tech Stack:** Kotlin, Jetpack Compose, Material3; existing design-system primitives; JUnit + Compose UI test (Robolectric) + a pure-logic JUnit test.

**Spec:** the owner's request — (1) all relevant pills/badges on each line item; (2) a View Details modal with very detailed, comprehensive route info reusing other sections' detail-modal components; (3) a source hyperlink to view the actual route; (4) creative/rigorous, no regressions, several independent review rounds; (5) merged to main and published.

## Global Constraints

- **Never invent data (hard rule):** surface only fields present in the payload. A missing price shows no figure (label-only), a missing currency is never assumed USD, a missing field is dropped (`detailFacts` drops null/blank). The source button is the real `booking_url` when it is http(s); otherwise a **clearly-labelled web search** ("Find routes online", mirroring `eventSearchUrl`/`events_find_online`) — a search, never presented as an authoritative source. Never fabricate an operator, duration, carbon figure or route URL.
- **Byte-identical default / independent deploy:** this is display-only; it reads existing model fields, changes no request field, no plan JSON, no cache key, no API. An empty/absent transport section renders nothing (unchanged). No backend dependency.
- **web↔Android parity note:** the web transport section is currently simpler (no detail modal, no source link). This deliberately makes Android's transport card richer, at the owner's explicit request; record it so the web can follow later. No Android behaviour already shared with web regresses.
- **i18n:** every new UI string in all 7 locales (en es de fr hi zh bn), hand-authored in a NEW file `feature/results/src/main/res/values*/strings_transport_detail.xml` (NEVER in `strings_web.xml`, so web-sync stays green). Key prefix `howto_` (the `transport_` prefix belongs to getting-around).
- **detekt/ktlint:** ktlint 1.8.0 (`ktlint_official`, max line 160); detekt CyclomaticComplexMethod threshold 20, NestedBlockDepth — keep helpers small and flat.
- **Commit trailers on every commit:** `Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>` + `Claude-Session: https://claude.ai/code/session_013dUbD3oFgua4ha1juqxLW6`. No model identifier in code/commits.
- **Verification (CI-gated, no local Android build):** ktlint 1.8.0 CLI at `/tmp/claude-0/s/921020004166/scratchpad/ktlint` + `awk 'length>160'` pre-push; unit/Compose tests and build verified by CI.

## Review Focus

- **booking_url that is not http(s)** (a `maps:` scheme, a bare domain, blank): the source button must fall back to the labelled search, never open a non-http(s) URL. (Task 2 test.)
- **A journey option with almost nothing** (only a mode, no price/duration/operators/stations): the card still renders (no empty pill row crash) and the modal still opens with just the facts it has. (Task 1 + Task 3 tests.)
- **Non-USD / missing-currency price in the modal fact:** shows the figure with its own currency, or label-only when currency is absent — never an assumed USD, consistent with the card chip. (Task 3 test.)
- **Add-to-plan from the modal vs the card:** both toggle the *same* `journeyPick` key, so selecting in the sheet and on the card are one selection, not two. (Task 3 test.)
- **A leg with multiple access-point modes** (train + bus, each with from/to stations): the modal lists them all without duplication and without nesting too deeply. (Task 3 test.)

---

### Task 1: Card pills

**Files:** Modify `feature/results/src/main/kotlin/io/github/rupakc/travelplanner/feature/results/sections/info/TransportLegParts.kt`; Test `feature/results/src/test/kotlin/io/github/rupakc/travelplanner/feature/results/sections/TransportSectionTest.kt`.

Replace the plain `TransportMetaLine` text + plain carbon text with a single `FlowRow` of `InfoPill`s: Duration (Tone.Neutral, the `duration` string), Transfers (`howto_direct` → Tone.Success when `transfers == 0`, else "N `howto_transfers`" Tone.Neutral), the existing Price chip, and Carbon ("≈ {kg} {howto_carbon_unit}", Tone.Neutral). Operators stay as the existing muted single line. No pill renders when its datum is absent.

- [ ] Test: a card for an option with `duration="3h 20m"`, `transfers=0`, `carbonKg=12.0` shows "3h 20m", the Direct label, and "≈ 12 …" — and an option with only a mode shows none of them and does not crash.
- [ ] Implement, ktlint, commit.

### Task 2: Route source URL (pure)

**Files:** Modify `TransportLegParts.kt` (add internal pure fun `transportRouteUrl(option, leg): String`); Test NEW `feature/results/src/test/kotlin/io/github/rupakc/travelplanner/feature/results/sections/TransportRouteUrlTest.kt`.

`transportRouteUrl` returns `option.bookingUrl` when it is http(s) (via `safeHttpUrl`); otherwise a Google search URL built from mode + from + to, URL-encoded (e.g. `https://www.google.com/search?q=train+from+Paris+to+Lyon`). Pure, deterministic, no Android types.

- [ ] Test (plain JUnit): http(s) `bookingUrl` is returned as-is; a non-http(s) `bookingUrl` and a null one both yield the encoded search URL containing the mode and both endpoints; the result is always http(s).
- [ ] Implement, ktlint, commit.

### Task 3: View Details modal + source link + strings

**Files:** Modify `TransportLegParts.kt` (add `@Composable journeyDetail(option, leg): DetailContent`, a `ViewDetailsButton` + `var detail` host + `ItemDetailSheet` in `TransportOptionCard`); NEW `feature/results/src/main/res/values{,-es,-de,-fr,-hi,-zh,-bn}/strings_transport_detail.xml`; Test `TransportSectionTest.kt`.

`journeyDetail`: title = `summary` ?: route-by-mode; subtitle = "from → to"; accent = transport accent; rows = Facts(Mode [localized `howto_mode_*`], Duration, Transfers, Price [figure + Live/Estimated + per], Carbon) via `detailFacts`, Chips(Operators) titled `howto_t_operators`, Bullets(nearest stations, one readable line per mode/side) titled `howto_t_stations`. `bookingUrl = transportRouteUrl(option, leg)`; `bookingLabel = howto_view_route` when a real http(s) `booking_url` exists, else `howto_find_online`. The card gets a `ViewDetailsButton` beside Add-to-plan; `detail?.let { ItemDetailSheet(content = it, isSelected = actions.isSelected(planItem), onAddToPlan = { actions.onToggle(planItem) }, onDismiss = { detail = null }) }`.

New strings (all 7 locales): `howto_view_route`, `howto_find_online`, `howto_f_mode`, `howto_f_duration`, `howto_f_transfers`, `howto_f_carbon`, `howto_t_operators`, `howto_t_stations`, `howto_per_person`, `howto_per_party`, `howto_mode_train`, `howto_mode_bus`, `howto_mode_car`, `howto_mode_mixed`. Reuse `detail_f_price`, `detail_view`, `detail_view_a11y`, `detail_book`, `detail_close`, `howto_live`, `howto_estimated`, `howto_direct`, `howto_transfers`, `howto_carbon_unit`.

- [ ] Test: tapping "View details" opens a sheet showing the route (from→to), operators, and a nearest-station line; the sheet shows a "View route" button when `booking_url` is http(s).
- [ ] Test: with no `booking_url`, the sheet's source button reads "Find routes online".
- [ ] Test: Add-to-plan inside the sheet toggles the same pick the card toggles (single selection).
- [ ] Implement, ktlint (+ line-length), commit.

## Final

- Update the `TransportJourneyOption` KDoc in `core/model/.../section/Transport.kt` (currently says `bookingUrl`/segments "are not rendered (web parity)") to reflect that Android now renders them in the detail sheet.
- Update `docs/Feature-Parity.md` in the **web** repo only if a transport parity row exists for detail/source (note Android-ahead); otherwise leave for the parity sweep.
- Multiple fresh-Opus whole-branch reviews (owner requirement): review → fix Critical/Important each RED→GREEN + green suite → re-review with a fresh context → repeat until a review returns clean. Minors to the ledger.
- Merge to main when CI is green and reviews are clean (owner standing authorization); the Android merge publishes the APK.
