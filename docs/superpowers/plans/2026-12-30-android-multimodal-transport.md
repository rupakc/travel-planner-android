# Android Multi-Modal Transport — Port Plan

> **For agentic workers:** execute task-by-task with superpowers:executing-plans; TDD per task (RED→GREEN→commit). CI (`android.yml`) is the compile/test/lint gate — no local Android build in this environment. Pre-push net: ktlint 1.8.0 CLI + `awk 'length>160'` line-length check.

**Goal:** Bring the Android app to parity with the web multi-modal transport feature (choose flights/trains/buses/car; a "How to get there" results section; transport in My Plan, trip cost, Compare and Discover).

**Architecture:** Client-only port — the backend already serves the full contract in prod (`transport_modes` request field, `transport` stream section, `/api/config` `features.multimodal_transport`, Compare/Discover transport). Additive & backward-compatible: a null/empty `transportModes` must keep every request, cache key and screen byte-identical to today.

**Tech Stack:** Kotlin, Jetpack Compose, Material3, Hilt, kotlinx.serialization (`TravelJson`), Retrofit/OkHttp, multi-module.

**Spec:** `travel-planner` repo `docs/superpowers/specs/2026-12-30-multimodal-transport-design.md` (APPROVED) + the web client contract (shipped on `main`).

## Global Constraints
- C1. **Never invent data.** Prices/durations are live or labelled estimate (`price.basis`); never an unlabelled guess; no booking without a real URL.
- C2. **7 locales** (en es de fr hi zh bn). `de/fr/hi/zh/bn` are generated from web keys via `tools/web-sync` + `config/i18n/web-keys/<module>.json`; `es` + `en` hand-written. CI runs `scripts/check-web-sync.sh` against the pinned `web.sha`. **Until the web strings are on the pin, hand-write all 7** (no web-key mappings) to keep `check-web-sync` + `MissingTranslation` green. Use a distinct string prefix (`howto_`/`journey_`), NOT `transport_` (taken by getting-around).
- C3. **Additive contracts.** New model fields are optional with today's default; `transportModes` omitted when null (`TravelJson` `explicitNulls=false`); unknown JSON tolerated (`Lenient*`, `RawBacked`).
- C4. **Module rule.** Edit only the module you own; a shared-API addition (`core:*`) is its own commit titled `core: …`; never rename/remove shared APIs.
- C5. **Commit trailer** on every commit: `Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>` + `Claude-Session: https://claude.ai/code/session_013dUbD3oFgua4ha1juqxLW6`. No model identifier in code/commits. PR body ends with the Claude Code footer.
- C6. **Mode set:** `flight|train|bus|car`. `wantsFlights(modes)` = null/empty OR contains `flight` (mirror web `transportModes.js`). "mixed" is never sent; it only appears as a response option `mode`.
- C7. **Elephant-goldfish review** per phase branch before merge (fresh-Opus whole-branch review + one TDD fix pass).

## Review Focus (input classes the tasks' own tests may not exercise)
- Default request (null `transportModes`) must serialize/cache-key identically to today — characterization test.
- Ground-only (`["train"]`) must suppress the Flights section AND not leave it stuck "loading" (`wantsFlights` applied to initial statuses + progress count + section list).
- A `transport` section with `options: []` (static seed) and with an `{error}` payload must render without crashing (empty = heading + station hints only; error never replaces shown options).
- Non-USD or missing transport price → unknown/listed, never $0 or false "under budget"; `per=party` vs `person`; `live`→published, else estimate.
- Feature flag off → picker hidden AND modes dropped from a restored saved form before the request is built.
- Compare: exactly one getting-there row (flight unless ground-only); `price_covers=party` caveat.

---

## Phase A1 — Request field + mode picker + flag  (branch `claude/transport-a1-mode-picker`)

**Shippable:** users pick modes; the field threads into search/compare/discover requests; picker gated on the flag; default behaviour unchanged (flights still answer; no section yet).

**Files (core:, own commit):**
- `core/model/.../search/TravelSearchRequest.kt` — add `@SerialName("transport_modes") val transportModes: List<String>? = null` (mirror `optimizations`).
- `core/model/.../search/SearchKey.kt` — `searchKey()` adds `normSet(transportModes)?.takeIf { it.isNotEmpty() }`; null leaves keys unchanged.
- `core/model/.../search/OtherSearch.kt` — `DiscoveryRequest.transportModes` (same).
- `core/model/.../config/ClientConfig.kt` — `FeaturesDto`: `@SerialName("multimodal_transport") val multimodalTransport: LenientInt = null`, `@SerialName("live_transit") val liveTransit: LenientBoolean = false`.
- `core/domain/.../server/JourneyFlags.kt` — `multimodalTransport = (f.multimodalTransport ?: 0) >= 1`.
- `core/common` — add pure `wantsFlights(modes: List<String>?): Boolean` (or in `core:model`); used by A2 too.

**Files (feature:search):**
- `core/domain/.../search/SearchForm.kt` — `SearchForm.transportModes`; `buildSearchRequest` sets it, dropping modes when the flag is off.
- `feature/search/.../components/TripOptionFields.kt` — new `TransportModePicker` (chips flight/train/bus/car, no default, `FlowRow`+`TpChip`, tids `search.transport-<id>`), modelled on `InterestChips`; placed before the serendipity dial.
- `feature/search/.../known/KnownSearchContent.kt` — mount the picker (gated on a `SearchUiState` flag beside `tripTypeEnabled`).
- `feature/search/.../SearchViewModel.kt` — expose `multimodalTransport` flag from `journeyFlags.flags()`.
- `feature/search/.../SavedSearchForm.kt` — persist `transportModes`.

**Tests (TDD):**
- `TravelSearchRequestTest`: default omits `transport_modes` from JSON (characterization); set `["train"]` serializes `"transport_modes":["train"]`.
- `SearchKeyTest`: null modes → same key as before; `["train","bus"]` vs `["bus","train"]` → same key (normalised set).
- `WantsFlightsTest`: null/empty/`["flight"]`→true; `["train"]`→false; `["train","flight"]`→true.
- `ClientConfig`/`JourneyFlags` decode: `multimodal_transport:1`→true, `0`/absent→false.
- `TransportModePicker` (Robolectric): renders 4 chips, toggles, emits selected list; hidden when flag off (host gate test).
- `buildSearchRequest`: flag off drops modes.

---

## Phase A2 — Transport section model + "How to get there" card  (branch `claude/transport-a2-section`)

**Shippable:** the transport section renders on Results; ground-only suppresses Flights cleanly.

**Files (core:, own commits):**
- `core/model/.../section/Transport.kt` (new) — `TransportData : SectionData` with `modes, notes, source, legs:List<TransportLeg>`. `TransportLeg(from,to,accessPoints,options)`; `TransportOptionJourney(mode,summary,duration,durationMinutes,transfers,operators,price:TransportPrice,bookingUrl,source,carbonKg,carbonBasis, raw):RawBacked`; `TransportPrice(amount:Double?,currency:String,per:String,basis:String)`; `Station(...)`. Lenient serializers; everything optional except documented guarantees.
- `core/model/.../section/SectionId.kt` — `TRANSPORT("transport", staticBacked=true, optional=true)`.
- `core/model/.../stream/SectionDecoder.kt` — decode branch.
- `core/common` — `wantsFlights` applied in `core/model/.../search/SearchResultsState.kt` `initialStatuses()` + progress count.
- `core/ui/.../SectionScaffold.kt` `titleRes()`; `core/designsystem/.../theme/SectionAccent.kt` hue.

**Files (feature:results):**
- `feature/results/.../sections/ResultsSection.kt` enum; `SectionRegistry.kt` (loadingMessages, `SectionContent`); new `TransportSection.kt` + `info/TransportLegParts.kt` (per-leg heading `from → to`; option card: mode icon, summary|mode, duration, Direct/N transfers, price chip estimate(amber `≈ CUR N · Estimated`)/live(green `CUR N · Live`), `≈ carbonKg kg CO₂e`, operators ` · `; nearest-station rows; notes italic). Empty options → heading + station hints only.
- `feature/results/.../ResultsStateBuilder.kt` — `optionalShown` includes transport when `legs` non-empty; encode branch; flights suppressed when `!wantsFlights`.
- `feature/results/.../WorkspaceTab.kt` — place in the Discover tab after Flights.
- `core/domain/.../results/SectionArrangement.kt` `ResultsTextFilter` branch.

**Tests:** section decode (static empty-options, AI, error, mixed/car option, missing fields); `SearchResultsReducer` ground-only marks FLIGHTS not-shown not stuck-loading; `ResultsStateBuilder` shows transport only with non-empty legs; Compose render of one leg (estimate + live + carbon + transfers).

---

## Phase A3 — My Plan + trip cost  (branch `claude/transport-a3-plan-cost`)

**Shippable:** a transport option is a selectable plan item and enters trip cost with correct money semantics.

**Files:**
- `core/model/.../plan/PlanSelections.kt` — `transport: List<...>` beside `gettingAround` (count, `SelectionKeys.TRANSPORT`, `ALL`, decode/encode). Stored item `{from,to,...option}`.
- `core/model/.../plan/PlanItem.kt` — new `JourneyItem` (NOT `TransportItem`, taken); `isSelected`/`toggle` branches. Toggle identity `from|to|mode|summary` (matches the section; raise the web `planHelpers` `from|to|mode` mismatch).
- `core/domain/.../plan/TripCost.kt` — `CostKind.TRANSPORT`, `ledger.transport` after activities: `per=party`→amount as-is, `person`→×travellers (+`children_full_price`); non-USD/missing→`no_price`; `live`→PUBLISHED else AGENT; label `"A–B by mode"`. `core/domain/.../plan/PlanCost.kt` `CostCategory`/`categoryOf`; `core/ui/.../money/Money.kt`.
- Plan-category listings: `feature/plan` `SelectionGroups.kt`, `SelectionViews.kt`, `export/PlatformExport.kt`, `detail`/`myplan` VMs; `core/domain/.../export/PlanShareText.kt`; `feature/share/.../ShareScreen.kt`; `feature/trips/.../EditPlanRules.kt`/`EditPlanScreen.kt`.
- Carbon: parity = **do not** send transport to `/carbon/trip` (web sends neither); leave `CarbonRequests.kt` unless a test shows otherwise.

**Tests:** `PlanSelectionsTest` round-trip incl. `transport`; `TripCostTest` new fixture cases (ported from web `tripCost.test.js:175+`): per-person ×travellers, per-party as-is, non-USD unknown, live vs estimate basis, missing price unknown.

---

## Phase A4 — Compare + Discover transport  (branch `claude/transport-a4-compare-discover`)

**Shippable:** Compare shows one getting-there row (transport when ground-only); Discover shows `transport_label`.

**Files:**
- `core/model/.../search/OtherSearch.kt` — `CompareSummary.transport {mode,priceUsd,currency,priceCovers,basis,durationMinutes,source,perPersonUsd?}`; `CompareEstimate.transportUsd`; `DiscoveredDestination.transportLabel`; make `flightDurationHours/Label` nullable (ground-only nulls them).
- `core/domain/.../search/Compare.kt` — `CompareRow.TRANSPORT` (MIN on `priceUsd`); `bestByRow`; show flight XOR transport (mirror web `visibleRows`: flight if any done column has a flight or none has transport, else transport).
- `feature/search/.../compare/CompareContent.kt` — picker in `CompareForm`; row title "Cheapest transport / person", cell price|dash + Estimate badge + `mode · duration · per person, each way`; `compareMadeOf` transport/transportDaily/transportStay.
- `core/domain/.../search/Discover.kt` — `toDiscoveryRequest` passes modes; `applyDiscoveredDestination` copies modes into the known form (fix the web gap).
- `feature/search/.../discover/DiscoverContent.kt` — picker in form; render `transportLabel` where `flightDurationLabel` is.
- Compare/Discover VMs: pass the `multimodalTransport` flag.

**Tests:** `CompareTest` one-getting-there-row rule (flight default, transport ground-only); transport best = MIN priceUsd; `transportUsd` doubling (×2 round trip, ×1 one-way) decode; Discover decode with null flight-duration + `transport_label`; Compose compare row + discover label.

---

## Per-phase close-out
Each phase: branch → TDD tasks → push → CI green (build + emulator-smoke) → fresh-Opus whole-branch review → one TDD fix pass for Critical/Important → squash-merge (owner standing authorization: green CI + quality bar) → the merge publishes an APK on main. After A4, flip `docs/Feature-Parity.md` transport rows Android ⏳→✅ (web repo) and mark Tier B/C + iOS still pending.
