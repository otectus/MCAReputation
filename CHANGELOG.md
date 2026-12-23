# Changelog

All notable changes to MCA: Reputation.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/); this project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.7.3] — 2026-12-23

Updates MCA Reborn compatibility through `7.7.6` (with forward support for `7.8.4+`/`7.8.5` village-merge and cross-dimension residency data), switches Forge assault detection to post-mitigation damage, fixes vanilla `ZombieVillager` cures, gossip decay reconciliation, repeat-credit overflow recovery, and `MCA: Mob Compatibility` bridged actor identity, and hardens MCA interaction-screen Standing button stacking and diagnostics. Save format (`4`), network protocol (`"5"`), and API version (`1`) are unchanged; no config key was added, renamed, or removed.

### Added
- **MCA village merge consolidation & `/mcareputation merge <from> <into>`:** automatically consolidates stored player standings, baselines, incidents, village titles, tier high-water marks, decay immunity, repeat-credit trackers, and operation receipts when MCA merges an absorbed village into a surviving village (persisting retired-to-surviving mappings in `mergedCommunities` only when present so untouched format-`4` saves stay byte-identical), and adds `/mcareputation merge <from> <into>` (permission level 3) for manual operator consolidation.
- **`/mcareputation debug integrations`:** ported to Forge 1.20.1 (permission level 2) to print the API version, all six `[integration]` companion switches (`quests`, `conversations`, `crime`, `corpses`, `kingdoms`, `townstead`), and registered core-incident authority claims.

### Compatibility
- **MCA Reborn `7.7.6` support (`[7.6,8)`):** updated the runtime MCA target to `7.7.6+1.20.1` and expanded `McaReflectProbeTest` across 13 MCA releases (`7.6.20` through `7.7.6`), adding soft version-gated reflection bindings for `Residency#getHome`, tracked home-village residency parameters, `VillageManager#iterator`, `VillageManager#resolveResidentVillage`, `VillageManager#hasUnreadableSavedData`, and `Village#absorbedVillageIds` (silently absent on older `7.6`/`7.7` builds).
- **MCA `7.6` → `7.7+` personality aliasing (`FacetDefinition`, `VillagerProfileResolver`, `ReputationContentValidator`):** strips optional `namespace:` prefixes from `personality_overrides` and automatically aliases renamed MCA `7.6` personality IDs (`grumpy` → `crabby`, `shy` → `introverted`, `lazy` → `relaxed`, `witty` → `upbeat`), rejecting conflicting weight collisions and logging reload validation warnings for aliased `7.6` keys and the retired `athletic` personality.
- **Canonical bridged actor identity (`CanonicalActorIds`):** resolves `MCA: Mob Compatibility`-bridged entities to one canonical character UUID across assaults, kills, rescues, cures, witnesses, self-defense windows, Standing screen villager opinions/profiles, and API queries (keeping raw-UUID read fallbacks for pre-`0.7.3` saves and zero compile-time dependency on Mob Compatibility).

### Fixed
- **Post-mitigation assault & self-defense detection (`ReputationGameplayEvents`):** switched villager-harm detection from `LivingHurtEvent` to `LivingDamageEvent` (`EventPriority.LOWEST`, ignoring canceled events and zero-damage hits) so swings fully blocked or absorbed by armor, enchantments, resistance, or absorption no longer record phantom assaults or open self-defense windows.
- **Cross-dimension home village resolution (`CommunityResolver`, `ReputationGameplayEvents`, `ReputationNetwork`):** villagers travelling outside their home dimension now resolve to their actual home village via tracked home-village dimension/ID data, home bed `GlobalPos`, or a corroborated resident-roster match across loaded dimensions before falling back to the nearest village; village name metadata refreshes across dimensions through the server.
- **Pre-conversion vanilla `ZombieVillager` cure credit (`ReputationDeedEvents`):** curing a vanilla `ZombieVillager` whose immediate outcome is still a vanilla `Villager` before MCA's `SpawnQueue` converts it now credits `villager_cured` and deduplicates on the cured zombie's UUID so later conversion cannot double-credit.
- **Gossip decay reconciliation (`ReputationService`, `McaReputationApi`):** `gossipStory` and `gossipCandidate` now reconcile community decay through the publishing gate before reading incident contributions, preventing stale undecayed contributions in villager gossip.
- **Repeat-credit overflow recovery (`CreditWindowTrackers`):** `peek()` now checks live unexpired group/subject counts before reporting overflow, matching `consume()` so expired overflow latches no longer trigger staging mismatches or block `PLAYER_GLOBAL` credit after old windows expire.
- **Hostile `mcamobcompat_hostile` filtering on Standing requests (`ReputationNetwork`):** network context-entity validation now requires `isLivingSocialMcaVillager`, preventing hostile Mob Compatibility persons from being accepted as Standing screen context.
- **Standing button stacking, interaction hints, and screen probing (`ReputationClient`, `McaScreenCompat`):** listens to both `EntityInteractSpecific` and `EntityInteract` with 1-tick `(player, entity, hand)` deduplication; caches layout state on `InteractScreen` (zero steady-state per-frame allocations) and stacks the Standing button along the preferred corner edge to avoid overlapping late-added sibling buttons (such as `MCA: Crime`'s Prison button); caches the resolved villager field per screen class and confirms the extracted entity is an MCA villager.

### Changed
- **O(1) cached village-name lookup & unreadable MCA data diagnostics (`ReputationSavedData`, `ReputationService`, `ReputationCommand`):** replaced O(players) fallback scans for dissolved/unnamed village metadata with an in-memory O(1) index (non-persisted, keeping save format `4` unchanged), and added warnings in `/mcareputation debug standing` and `/mcareputation debug community` when MCA's `VillageManager` reports unreadable saved data.
- **Documentation (`docs/`):** updated `COMPATIBILITY.md`, `GETTING_STARTED.md`, `COMMANDS.md`, `PACK_AUTHORS.md`, `STANDING_AND_DEEDS.md`, and `manifest.json` for `0.7.3` (including `villager_killed` pinning accuracy, `1.21.1` datapack path notes, and `/mcarep debug integrations`).

## [0.7.2] — 2026-12-16

### Fixed
- Corrected the release version to `0.7.2` in the Forge 1.20.1 mod and API jars. Gameplay, the public API and saved data are unchanged from `0.7.1`.

## [0.7.1] — 2026-12-14

Eliminates `resolve()` NullPointerException log spam from server-free companion probes, reduces per-hit hot-path overhead in gameplay event hooks and core incident authority checks, and adds a dedicated read-only integration switch query to the API. Save format (`4`), network protocol (`"5"`), and API version (`1`) are unchanged; no config key was added, renamed, or removed.

### Added
- **`McaReputationApi.isIntegrationEnabled(@Nullable ResourceLocation source)`:** additive, read-only, server-free API query returning whether both the master switch (`isEnabled()`) and `source`'s companion switch (`[integration]`) allow writes. Replaces the need for companion bridges (such as `MCA: Crime`) to probe `McaReputationApi.resolve(...)` with a `null` server.

### Fixed
- **Null-server / null-argument `resolve()` log spam (`ReputationService.resolve`, `resolveWith`, `resolveBySelector`, `resolveBySelectorWith`, `resolveBound`, `resolveBoundWith`):**
  - Null `MinecraftServer` and null required arguments (`ctx`, `playerId`, `community`, `incidentId`, `status`, `source`) now return `ResolutionResult.Reason.DISABLED` (when Reputation is disabled) or `ResolutionResult.Reason.INVALID` cleanly before constructing `ServiceContext.of(server)` or calling `ctx.isServerThread()`.
  - Prevents `[MCA: Reputation] resolve() failed for player null incident null; nothing was written` + `NullPointerException` (`this.val$server` is null) spam when already-released companions (`MCA: Crime 0.9.x` / `1.0.0`) probe `McaReputationApi.resolve(null, null, null, null, IncidentStatus.ATONED, SOURCE)` from `CrimeReputationCompat.writesAccepted()`.
  - `McaReputationApi.gameTime(null)` now returns `0L` directly without raising and catching a `NullPointerException`.
  - Both `ReputationService.resolveBySelectorWith` overloads now catch unexpected failures and return `ResolutionResult.Reason.ERROR` to uphold the API's no-throw contract.

### Changed
- **Hot-path event & authority gate ordering (`ReputationGameplayEvents`, `ReputationDeedEvents`, `CoreIncidentAuthorities`):**
  - `CoreIncidentAuthorities.claims(...)` now checks `authority.declaredKinds()` / `undeclaredAllows(...)` **before** calling `authority.owns(kind)` or `authority.canDeliver(kind)` so authorities that declare only assault/killing are never queried on unrelated kinds (rescue, cure, raid, PvP).
  - `CoreIncidentAuthorities.isClaimed(CoreIncidentKind)` now reads `McaReputationConfig.coreAuthorityUndeclaredKinds()` directly instead of allocating a full `ReputationPolicy` snapshot on every damage/death event.
  - `ReputationGameplayEvents.onLivingHurt` / `onLivingDeath` and `ReputationDeedEvents.onThreatKilled` / `onVillagerCured` now filter out non-villager entities, below-threshold chip damage, and non-player damage before consulting `CoreIncidentAuthorities.isClaimed(...)`.

## [0.7.0] — 2026-12-13

Visual overhaul of the Standing screen, MCA interaction button, and milestone toasts with a custom 256×256 muted charcoal/slate-grey and weathered-parchment sprite atlas matching MCA: Conversations (with Stoneborn GUI text-shader compatibility), plus documentation updates covering 0.6.4–0.6.6 behavior and NeoForge parity. Save format (`4`), network protocol (`"5"`), and API version (`1`) are unchanged; no config key was added, renamed, or removed.

### Added
- **`StonebornButton` (`client/StonebornButton.java`):** nine-sliced slate-grey button widget with idle, hover/focused, and disabled states, optional leading 32×32 atlas icons (`LAUREL`, `CHEVRON_LEFT`, `CHEVRON_RIGHT`, `LEDGER`, `MEDALLION`, `QUILL`), and automatic label down-scaling when narrow.
- **Deterministic GUI atlas generator (`tools/generate_cinematic_reputation_textures.py`):** generates and `--check`-verifies both `assets/mcareputation/textures/gui/cinematic/reputation.png` and `assets/mcareputation/textures/gui/reputation.png`, enforcing zero blue-dominant pixels and 1-pixel icon cell padding (`tools/GenerateGuiTexture.java` is retained for historical reference).
- **`StonebornGuiThemeTest`:** JUnit verification for WCAG ≥ 4.5:1 contrast across charcoal-slate and parchment surfaces, Stoneborn GUI text-shader compatibility (`0xFF68513A` whitelist and disabled-text channel > 170), 256×256 atlas dimensions, zero blue-dominant pixels, and non-empty padded 32×32 icon cells.

### Changed
- **Standing screen & HUD visual overhaul (`GuiTextures`, `GuiPalette`, `ReputationScreen`, `SpriteButton`, `ReputationClient`):**
  - Replaced the vanilla container-style GUI with the 256×256 muted charcoal/slate-grey and weathered-parchment sprite atlas (`textures/gui/cinematic/reputation.png`, mirrored to `textures/gui/reputation.png`), matching MCA: Conversations' default cinematic palette.
  - Added a dimmed screen backdrop (`backdropDim`), a nine-sliced `48×48` charcoal-slate outer frame with pewter trim, an elevated title banner plaque (`titleBanner`) with leading Laurel icon and auto-scaled title, a `48×48` weathered-parchment deed-ledger well, thicker progress track/fill (`7 px`) and engraved separator rule (`3 px`), and matching scroller groove/thumb sprites.
  - Switched the Standing screen's `Done`, profile `Details` toggle (with Quill icon), and paging `SpriteButton` chevrons, as well as MCA's interaction-screen `Standing` button (with Laurel icon), to the matching nine-sliced slate-grey button chrome.
  - Updated `GuiPalette` and `ReputationScreen` text rendering to use shadowed ivory/light-grey ink (`0xFFE3DFD4` / `0xFFBDBAB1`) on dark charcoal surfaces and unshadowed dark ink (`0xFF302D29` / `0xFF68513A`, Stoneborn text-shader safe) inside the parchment deed well; adjusted panel height (`212` max), banner spacing (`height >= 232`), Deeds heading Ledger icon, and `Details` button width.
- **Milestone toast (`ReputationTierToast`):** replaced the vanilla toast texture with a custom `160×32` charcoal-slate plaque, `20×20` `MEDALLION` icon, shadowed title/body ink, and automatic horizontal scaling when long tier or village names exceed the toast width.
- **Documentation (`docs/`):** updated `COMMANDS.md`, `COMPATIBILITY.md`, `CONFIGURATION.md`, `FAQ.md`, `GETTING_STARTED.md`, `PACK_AUTHORS.md`, `PROFILES_AND_OPINIONS.md`, `README.md`, `STANDING_AND_DEEDS.md`, `TOWNSTEAD.md`, and `manifest.json` for `0.6.4`–`0.6.6` features and NeoForge parity (enum config canonicalization, `FakePlayer` filtering, `mcacorpses` fallback profiles and `corpses` toggle, `mcamobcompat` / `Runic Skills` notes, repeat-credit role-family synonyms, Townstead `0.8.x` wording, and adding `TOWNSTEAD.md` to `docs/manifest.json`).

## [0.6.6] — unreleased

Config files stay readable to config editors after the loader repairs them. Save format (`4`), network protocol (`"5"`), and API version (`1`) are unchanged; no config key was added, renamed or removed.

### Fixed
- **Jupiter "missing entry" warnings for `coreAuthorityUndeclaredKinds` and `reputationButtonCorner` (`McaReputationConfig.canonicalizeEnumValues`, `ReputationConfigLifecycle`):** when the loader inserted or repaired either enum setting (fresh install, upgrade from a file without the key, or a missing / wrong-typed value), it kept the default in memory as an `Enum` object while writing its name to disk, and Jupiter reported the key as missing until the next launch. Enum values are now held as their exact constant names after every config load and reload. A case variant the loader accepts (`"top_right"`), which Jupiter rejected on every launch, is rewritten as the constant's name (`"TOP_RIGHT"`) and keeps its meaning. A value that names no constant is still left to the loader's own warning and repair; every other key is untouched.
- The loader's one-time "Configuration file … is not correct. Correcting" message is expected after a fresh install or an upgrade that adds keys, and no longer leaves either enum setting in a state a config editor rejects; an unchanged second launch is clean.

### Added
- `ConfigEnumCanonicalizationTest`: fresh common and client files, older files keeping their custom values, case variants, wrong-type recovery, and unknown names left to validation.

## [0.6.5] — 2026-12-05

Bug fixes across repeat credit, policy snapshots, read-only stores, client UI, and feedback, plus full compatibility with the Runecraft RPG companion stack (`MCA: Corpses`, `MCA: Mob Compatibility`, `MCA: Quests`, `MCA: Conversations`, `MCA: Crime`, `MCA: Kingdoms`, `Townstead 0.8.x`, and `Runic Skills`). Save format (`4`), network protocol (`"5"`), and API version (`1`) are unchanged.

### Added
- **`enableCorpsesIntegration`** in `[integration]` (`true` by default): gates writes attributed to `mcacorpses:*`, matching the other companion toggles.
- **Conditional companion fallback profiles** (`CompanionFallbackProfiles`): when `mcacorpses:corpse_looted` or `mcacorpses:villager_revived` incident definitions are loaded without bundled profile JSONs, fallback profiles seed automatically during reload preparation (with zero warnings or extras when `mcacorpses` is absent).
- **`mods.toml` optional `BEFORE` dependencies** for `mcacorpses`, `mcamobcompat`, and `runicskills`, plus `ModpackCompatibilityTest` pinning `RunicSkills` API linkage, `"public"` visibility alias, `mcacorpses` fallback validation, and `mcamobcompat_hostile`.
- **Modpack / companion tests:** added `RepeatCreditSubjectResolutionTest`, `TitleReadOnlyTest`, `StandingButtonLayoutTest`, and `ModpackCompatibilityTest`, plus new regression cases in `FeedbackMergeTest`, `SnapshotIdentityTest`, `RequestThrottleTest`, `RequestPacingTest`, `McaReputationApiTest`, and `OptionalClassloadTest`.

### Changed
- **Public visibility compatibility alias:** `IncidentVisibility` now accepts `"public"` (case-insensitive) on datapack/JSON deserialization as an alias for `"village"` while continuing to serialize as `"village"`.
- **Hostile mob-compat proxy & FakePlayer filtering (`McaCompat`, `WitnessResolver`, `ReputationGameplayEvents`, `ReputationDeedEvents`):** excludes hostile raider persons marked with `mcamobcompat_hostile` from villager assault, killing, self-defense, witness, and rescue attribution; resolves `mcamobcompat:proxy` bridged Guard Villagers / Villager Recruits during rescue detection; filters `FakePlayer` automation actors out of crime attribution, cures, raids, PvP, login, and online reconciliation sweeps.
- **Registry hygiene:** replaced the anonymous `static` registration initializer in `McaReputationMod` with named `COMMUNITY_ARGUMENT`.
- **`/mcareputation validate` & `/mcareputation debug authorities`:** `validate` now validates the live profile registry bundle and includes lenient-mode sanitised profile problems from the latest reload; `debug authorities` also prints registered `CoreIncidentExemptions`.
- **Townstead text & docs:** relaxed hardcoded `Townstead 0.8.0` wording to `Townstead 0.8` across diagnostics locales and docs to reflect `0.8.0`/`0.8.1` compatibility.

### Fixed
- **Repeat-credit first deeds & global scope (`CreditWindowTrackers`, `PlayerReputationRecord`, `ReputationService`, `ReputationDeedEvents`):** first-ever deeds for a new player or new community under `subject_limit` policies now start at ordinal `0` (`100%` credit) rather than hitting `SUBJECT_MISSING`; `PLAYER_GLOBAL` reservations verify against global pre-consumption counts across communities without false staging-mismatch errors; `subjectKey` maps companion role-family synonyms (`beneficiary` ↔ `rescued`/`cured`/villager `subject`, `client` ↔ `giver`/villager `subject`).
- **Policy-snapshot consistency (`ReputationService`):** removed mid-transaction live `McaReputationConfig` reads from `commit`, `derive`/`applyTierTransition`/`publishReconcile`, `supersedeInternal`, `resolveWith`, `selectIncidentsWith`, `gossipStoryWith`, `villagerKnows`, `adjustBaseline`, and `importLegacyWith`.
- **Read-only store guards:** `TitleService` (`grantVillage`, `grantGlobal`, `revoke`), `ReputationGameplayEvents.recordAssault`, and `/mcareputation` mutating commands (`add`/`set`, `incident pin`, `title`, `community decay`, `debug profilemigration run`) now refuse cleanly without mutating memory or printing false `AUDIT` success messages when loaded saved data is read-only.
- **Feedback merging (`ReputationFeedback`):** same-tick opposite tier crossings (`stranger -> wary -> stranger`) settle cleanly to the net tier change instead of announcing phantom drops/promotions, and repeated milestone toasts within the same tick are deduplicated.
- **Unsolicited snapshot race (`SnapshotIdentity`, `RequestThrottle`, `ClientReputationData`, `RequestPacing`, `ReputationNetwork`):** server-pushed `openScreenWithSnapshot` now drops deferred server requests and clears stale client `outstanding`/`awaiting`/`parked` request state so delayed polling replies never overwrite pushed selections.
- **Client UI (`ReputationScreen`, `McaScreenCompat`, `ReputationClient`):** mouse wheel scrolling now captures only inside the ledger/scrollbar well; footer hides `0 of N` when `selectedCommunityIndex == -1`; the Standing button resolves the interacted villager entity directly on `InteractScreen` when exposed and avoids overlapping existing widgets.

## [0.6.4] — unreleased

Village names resolve from live MCA data across every write and read path instead of showing `"Village #<id>"` or raw community keys. Save format, network protocol and API generation are unchanged.

### Fixed
- Standing feedback (chat tier changes, action bar lines, and milestone toasts), the Standing screen, gossip candidates (`gossipStory`, `gossipCandidate`), raid deed subjects, and player-facing `/mcareputation` commands now resolve and cache actual MCA village names across all companion/API write paths (`record`, `deliver`, `deliverStandingEffect`, `deliverProfiled`, `recordSuperseding`, `setScore`, `addScore`, `resolve`), server-thread reads, and village renames.
- Blank or whitespace-only village names from MCA no longer mask a cached village name; unloaded or dissolved villages retain their last known cached name and fall back to `"Village #<id>"` only when neither MCA nor cached history has a name.
- Player-facing `/mcareputation` subcommands (`get` when empty, `history`, `add`/`set`, `title list`, `top`, `community decay`) now display the resolved village name instead of `<dimension>/<villageId>`.

## [0.6.3] — unreleased

The Standing button moves out from under MCA's villager information, and the latest MCA is verified. Save
format, network protocol and API generation are unchanged.

### Compatibility
- `McaReflectProbeTest` also replays MCA 7.7.1-beta.6 and 7.7.2 (latest, 2026-12-01); every member resolves unchanged.

### Changed
- The **Standing** button on MCA's interaction screen now sits in the **bottom-left** corner by default; in the top-left
  MCA's villager information covered it. Client setting `display.reputationButtonCorner` (`TOP_LEFT`, `TOP_RIGHT`,
  `BOTTOM_LEFT`, `BOTTOM_RIGHT`) moves it.

## [0.6.2] — unreleased

Townstead 0.8.0 compatibility, first stage. Townstead already files three deeds into this mod — a
building established, a building upgraded, a village spirit tier reached — and tells this mod's incidents
in its own Chronicles. This release makes that partnership readable, switchable and diagnosable from this
side without taking any of it over: Townstead keeps its producer, its projection and its political
standing. Save format, network protocol and API generation are unchanged; nothing in an existing world is
reset, rewritten or backfilled. The full contract, including what still needs Townstead to change, is in
[docs/TOWNSTEAD.md](docs/TOWNSTEAD.md).

### Added

- **`enableTownsteadIntegration`** in `[integration]` (default on). Every write and resolution attributed
  to the `townstead` namespace is gated by it, as the other companions' writes are by theirs. Off refuses
  them as `DISABLED` and keeps no receipt or queue, so turning it back on pays nothing out for the time it
  was off; standing already earned stays, and no other companion's switch is touched.
- **An optional Townstead adapter** (`compat/townstead`). The typed half is compiled against Townstead's
  public `api.v1` through a compile-only jar extracted from the published 0.8.0 artifact and pinned by
  SHA-256 (`libs/api/`, `verifyTownsteadApi`, `extractTownsteadApi`); it is loaded by name only once
  Townstead is installed, and no other class names a Townstead type. At each server start one line reports
  what the installed Townstead offers — village queries, events, world settings, Chronicles, politics —
  each with a reason when unusable; a Townstead without `api.v1` (0.7.x) is reported as unsupported and
  everything else runs as before. Event subscriptions are taken per world and closed when the server
  stops. The adapter only reads: it registers no deed producer and no Chronicle projection.
- **`/mcareputation debug townstead`** (permission 2): versions and API generation, binding state,
  ownership, the switches in effect, each capability with its reason, Townstead's systems in this world,
  every Townstead write this session by outcome (applied, no public incident, duplicate, suppressed by the
  switch, disabled, capacity, invalid, failed — a contained failure is never reported as a rejection), the
  last accepted and last refused deed, Townstead's own building and spirit events beside the deeds
  accepted, the village under the executor matched by exact id, and the current political and rebirth
  policy.
- **Readable Townstead deed lines.** Townstead's display text expects a player and a building in the
  slots this mod fills with deed subjects, and it files no subjects, so its lines read " raised a  for the
  village". While Townstead 0.8.0's own definitions are loaded, its three deeds are rendered from their
  stored context instead ("Helped establish the village's Bakery"), with the building's
  `buildingType.<id>` label resolved on each client and a readable fallback for a type a datapack has
  removed. Under Townstead's own gossip phrases the `building` argument is that label too. The stored id
  is never localised; a pack that overrides the definition keeps its own text.
- `mods.toml` declares Townstead as an optional `BEFORE` companion with the family's Townstead range:
  Townstead consumes this mod, so it orders after it, and this mod reads Townstead only once a server
  exists.
- **MCA 7.7.1-beta.5** joins `mca_probe_versions`: it is the MCA build Townstead 0.8.0 pins.
- Tests: the switch on every gated path; the presentation rule and every condition that retires it; the
  intake tally; absence, Townstead without `api.v1`, a failed binding, revision 1 and 2, partial facade
  failure, and exactly one set of subscriptions per world; `TownsteadBindingProbeTest`, which checks the
  published Townstead jar's hash and MCA pin, that the vendored api.v1 classes are byte-identical to the
  release, and that every api.v1 member the adapter links resolves against it; and isolation checks that
  only `compat/townstead/v1` names a Townstead type and that the adapter names no client class.

### Not in this release

These need Townstead to publish a contract first (docs/TOWNSTEAD.md lists them): verified contributor
attribution and producer recovery for its deeds, a faithful Chronicle projection with Reputation's
knowledge rules, credit for aid, donations, commissions and training, a political policy that drops
Townstead's own deed points, life-scoped standing across a Townstead rebirth, and a Standing entry in
Townstead's dialogue screen (the released screen cannot safely host one). Townstead's deed definitions
declare no social profile, and no compatibility datapack adds one: those deeds are credited by report, and
frozen profile evidence would carry that guess forever. A new Townstead life keeps the account's standing.

## [0.6.1] — unreleased

A durable **standing journal** for companion mods that keep a political standing of their own (the
first consumer is MCA: Kingdoms' faction layer). Every scored change to a player's local standing is
now appended to a world-saved journal. A registered consumer reads the journal in order and
acknowledges what it has applied, so a crash or restart cannot lose or double-count a change.

**Numbers that moved:** the save format goes `3` → `4`. An existing world migrates automatically on
first load: v4 adds an empty journal, and existing scores are never replayed into it. A 0.6.0 jar
opening a v4 world loads nothing, writes nothing and leaves the file untouched, so downgrading needs
the backup taken before the upgrade. The network protocol (`"5"`) and `getApiVersion()` (`1`) are
unchanged; every addition is additive.

### Added

- **Standing journal API.** `registerStandingConsumer`, `unregisterStandingConsumer`,
  `pollStandingChanges`, `ackStandingChanges` and `flushStandingChanges` on `McaReputationApi`, with the
  records `StandingConsumer`, `StandingEnvelope`, `StandingDelivery`, `StandingDeliveryBatch`,
  `StandingRegistration`, `StandingAckResult` and `CaptureResult`. A consumer starts at the current
  journal tail, captures each envelope as `READY`, `IGNORED`, `UNMAPPED` or `FAILED`, and polls at most
  1,024 entries at a time. Entries every consumer has acknowledged are trimmed at save, and a save
  keeps no more than `[integration] standingJournalMaxEntries` (default 4,096) entries in any case: a
  consumer further behind than that lapses, its next poll reports `GAP`, and it resumes from the oldest
  entry kept (API.md, "Standing journal"). Without the bound, a consumer that stalled, or whose mod was
  removed after registering once, would have held every later change in the save for the life of the
  world. `flushStandingChanges` saves only when the journal or a cursor has changed.
- **`/mcareputation standing consumers [forget <id>]`** shows the journal's size and every consumer
  cursor (permission 2), and drops the cursor of a consumer whose mod is gone for good (permission 3).
- **`standingBaselines(server)`**, a read-only snapshot of every canonical local standing for explicit
  migration tools. It creates no records, reconciles no decay and fires no events.
- **`deliverStandingEffect(...)`**, one companion-owned effect on one community with a durable receipt.
  The operation key is scoped by producer namespace, player and community, so a retry never applies
  the effect twice and no other community changes.
- **`CoreIncidentExemptions`** (capability `incident_exemptions_v1`): a companion registers a
  per-incident `PASS`/`EXEMPT` query for villager assault and killing, consulted by this mod's own
  detector after a deed is attributed to a player. MCA: Crime 0.7.5 already probes for exactly this
  class (its thief-combat exemption); until now every combined start logged that the capability was
  missing. Default `PASS`, bounded and idempotent registration, throwing providers contained.
- **`enableCrimeIntegration` and `enableKingdomsIntegration`** in `[integration]`, so writes
  attributed to `mcacrime` and to MCA: Kingdoms (`mcakingdoms`, or `ultima_kingdoms` from its pre-rename
  jar) can be switched off from this side like Quests' and Conversations' already could. Earlier 0.6.1
  builds called the Kingdoms switch `enableUltimaKingdomsIntegration` and matched only `ultima_kingdoms`,
  which stopped gating anything once Ultima Kingdoms was renamed; that name is still read, and either
  switch off refuses.
- **API jar read model.** `reputation/TitleScope`, `ReputationTiers`, `ReputationTierSet` and
  `ReputationTier` are now exported in the compile-only api jar: `ReputationTitleGrantedEvent#scope()`
  already returned `TitleScope`, and MCA: Quests derives its ladder answers from the tier types, so a
  consumer can now compile against the jar alone. The `apiJar` task is reproducible (no entry timestamps, fixed entry order), so a rebuild from unchanged sources yields the same hash and consumers' pins survive it.
- **`McaReflectProbeTest`** replays the MCA binding manifest (`McaReflect.MANIFEST`) against every jar
  in `mca_probe_versions`, each in its own class loader — the same check the sibling add-ons run.
- `mods.toml` now declares `mcacrime` and `mcakingdoms` (plus, for one release, the pre-rename
  `ultima_kingdoms`) as optional `BEFORE` companions (range `[0,)`, never a launch blocker), so the
  dependency graph reads the same from either direction.
- **A renamed journal consumer resumes where it stopped.** The first registration of `mcakingdoms:factions`
  adopts the cursor and captures of `ultima_kingdoms:factions`. When the new id already has a cursor of its
  own, the two are not merged (that could deliver entries twice): an old cursor with nothing left to
  acknowledge is forgotten, and one still holding unacknowledged entries is kept with a warning, so pending
  history is never erased just to tidy the consumer list; it lapses under the retention bound (reported as
  a gap) or an operator forgets it.

### Fixed

- The Standing button on MCA's villager screen survives MCA's widget rebuilds: `InteractScreen` clears
  and rebuilds its widgets on every sub-menu change, which dropped the button after the first
  Interact → Back. It is now re-placed on the next render when missing, still without a mixin.
- **The standing screen no longer sticks on the previous village on a dedicated server** (2026-09-30
  audit, `AUDIT.md`). The server used to drop any snapshot request arriving within 10 ticks of the
  last, while the client paces the same 10 ticks on its own clock; network jitter or a server below
  20 TPS put an honestly paced request inside the window, nothing replied, and the screen kept the old
  village's tier and progress. The newest request inside the window is now deferred to its end and
  answered then (`network/RequestPacing`); the cost bound of one answer per player per 10 ticks is
  unchanged.
- **"View Deeds" from the Quests Journal opens on the village it names.** The client used to send its
  own unnamed request after the server-pushed snapshot, and the reply replaced the named village with
  the one the player was standing in or their best one.
- **Decay is published by whichever read observes it first.** `matches` (behind MCA: Quests' gates,
  MCA: Conversations' conditions and the `mcareputation:standing` loot condition), the profile queries
  and `/mcareputation top` aged a ledger and saved the result without publishing it, so mirrors, the
  standing journal and the scoreboard never saw that step and the next sweep had nothing left to
  report. They now reconcile through the publishing path first.
- **`getScore`, `getScoreOrZero`, `getTierId` and `getCheckBias` report the current, decayed score**,
  the number the standing screen and `getSnapshot` show. They returned the stored value from before
  decay, so MCA: Quests' Journal and tier gates and MCA: Conversations' check biases could disagree
  with the screen.
- `ReputationService.reconcileCommunity` no longer ages a ledger when called off the server thread.
- `runClient` and `runServer` in a development checkout no longer crash in MCA Reborn's own mixin:
  the run configurations now remap MCA's refmap, as MCA: Quests' and MCA: Conversations' already did.
  Development runs only; the jar is unchanged.

### Changed

- Live API reads (`getScore`, `getScoreOrZero`, `getTierId`, `getCheckBias`, `matches`, the profile
  queries) bring the community's decay up to date through the publishing path before answering, on the
  server thread, exactly as `getSnapshot` and the opinion queries already did. No signature changed.
- `/mcareputation debug standing` also prints what the player's client was last sent (community,
  score, tier, next threshold, request stamp, age), so a wrong stored value can be told from a display
  that is behind it.
- The world file is written to a temporary file, flushed to disk and atomically moved into place.
  The journal cursor only advances after that write succeeds.
- Milestone titles for tiers crossed by one change are granted after the change is recorded, rather
  than inside the tier transition.

## [0.6.0] — 2026-09-16

Public **profiles**: what a village knows you *for*, as distinct from how much it likes you. Standing
answered one question — how welcome are you here. This release adds the second one — what are you
known for here — and keeps the two apart on purpose: a celebrated hero and an infamous murderer can
be equally well known while sitting at opposite ends of the standing ladder.

The work follows `docs/MCA_Reputation_0.6.0_Phase_1_Implementation_Plan.md`. Nothing about scalar
standing, its ladder, its decay, or its screen changed meaning; profile evidence is a second channel
with its own authored lifetimes, its own clock, and its own freeze rules.

**Numbers that moved:** the network protocol goes `"4"` → `"5"` (NeoForge `"5"` → `"6"`) — a client
and server must run matching versions of this mod, same as any earlier protocol bump. The save format
goes `2` → `3`; an existing world migrates automatically on first load, and the migration is
idempotent. `McaReputationApi.getApiVersion()` is **unchanged** (Forge stays at `1`, NeoForge at `2`):
every profile operation is additive, so a companion that already compiles against this API keeps
working untouched.

### Added

- **Recognition and facets.** Recognition is how widely known you are in one village — non-negative,
  on its own tier ladder, with no conversion from standing, because two opposing deeds that cancel
  each other's standing still both make you *more* widely known. Facets are what you are known for:
  seven ship (reliability, bravery, compassion, lawfulness, generosity, mercy, violence), each with an
  authored range that decides whether zero is a real balance or simply nothing observed. Neither is
  spendable currency: a facet value exists only as the aggregate of evidence frozen onto deeds you
  actually did.

- **Incident profiles and credit policies, both datapack-authored.** An incident definition's new
  optional `social_profile` field names the profile that says what that kind of deed is socially worth:
  how much recognition it creates, which facets it evidences, how long each lasts, and how an apology,
  atonement, forgiveness, or disproof affects it per channel. A credit policy is the anti-grind half —
  an explicit, finite, non-increasing percentage schedule per repeat-credit group, with an optional
  second ceiling on one beneficiary, so a tenth rescue of the same villager is worth less than the
  first. Only a `commendable` profile may be discounted: repetition never makes harm cheaper. The
  quantities a deed was worth are **frozen onto the accepted deed**, so editing a pack changes future
  deeds and never rewrites what a player already did. Schemas, bounds, and every shipped number are in
  [DATAPACK.md](DATAPACK.md).

- **A knowledge-filtered villager view.** What one villager knows you for is aggregated from the deeds
  *that villager* knows about — filtered per deed through the existing witness and rumour rules before
  anything is summed, never as a discount over the village's own vector, which would leak the shape of
  evidence they never learned. Their reading of it is theirs too: a resolved MCA personality can weight
  a facet up or down within the pack's authored bound, an unresolved one falls back to the authored
  default, and a villager who has heard nothing is a real, empty answer rather than the village's view
  in disguise.

- **The Standing screen says it.** Two compact header lines — how well known you are here, and what
  for — plus a **Details** button beside the village arrows that expands one pane of up to eight traits
  with their evidence counts. It is a real, keyboard-reachable button, starts collapsed every time the
  screen opens, and expanding it sends nothing: the details arrived with the standing. A facet's
  direction is always a word, never a colour alone, and zero on a one-sided facet reads as "known both
  ways" rather than as its opposite. When the screen was opened from a villager, that villager's own
  view is shown beneath the village's. Five states are told apart instead of blurred into a zero:
  unreadable store, read-only store, migration still running, incomplete legacy history, and a genuine
  stranger — an incomplete import never reads as "nobody knows you".

- **Eight new config keys.** COMMON `[profiles]`: `enableProfiles`, `enableRepeatCredit`,
  `enableFacetOpinion`, `maxFacetOpinionAdjustment`. CLIENT `[profiles]`: `showRecognition`,
  `showKnownFor`, `showObserverProfile`, `showExactProfileValues`. The split is deliberate — a client
  preference can never change what the server records. Turning profiles off deletes nothing: stored
  evidence is retained and its clock freezes. See [CONFIG.md](CONFIG.md).

- **Four debug subcommands**, all at the existing permission level 2: `/mcareputation debug profile
  <player> <community>` (capabilities, availability, raw subunits beside the public integer, per-facet
  evidence, payload origins, suppressed credit decisions, and a bounded explanation computed for a
  neutral observer — read strictly read-only, so a diagnostic cannot age the evidence it prints);
  `debug credit <player> <community>` (the repeat-credit windows, peeked without consuming);
  `debug profileincident <player> <community> <incident>` (all four channel quantities, so a faded deed
  and a discounted one are distinguishable); and `debug profilemigration [run <budget>]` (coverage and
  quarantine, with one explicitly mutating branch).

- **API: nine profile operations on `McaReputationApi`** — `profileCapabilities`, `getProfileDetailed`,
  `inspectStoredProfile`, `getVillagerProfileDetailed` (UUID and entity), `matchesProfile`,
  `matchesSpeakerProfile` (community-scoped and entity), and `deliverProfiled` — plus twelve immutable
  types in `api/profile/`, the `ReputationProfileChangedEvent` on the FORGE bus (published for an
  accepted deed that carried live evidence, and for a reconciliation pass that moved profile evidence
  and nothing else), and five new `ReputationCapabilities.FEATURE_*` strings
  (`profile_snapshot_v1`, `speaker_profile_v1`, `repeat_credit_v1`, `profiled_delivery_v1`,
  `profile_change_v1`), advertised only while the feature is actually live. Every answer is a
  `ProfileQueryResult`, never a convenience zero: "no recognition here" and "we cannot say" are
  different facts, and an authored gate that reads a zero fallback eventually admits a player on the
  strength of a disabled feature. Registering a core incident authority now also logs an overlapping
  claim once per kind, at debug, from registration rather than from inside the damage path. Details in
  [API.md](API.md).

### Changed

- **Network protocol version bumped to 5.** A 0.5.x client cannot join a 0.6.0 server and vice versa.
  The profile panes ride on the existing selected-community detail with per-field bounds and a byte
  budget over the pair; over budget, both panes degrade to their state fields rather than travelling.
  Every label crosses the wire already resolved, because a client holds the facets and ladder it
  shipped with rather than the ones the world is running. Paging, throttling, and the selection
  guarantees are untouched.

- **Save format bumped to 3, migrating automatically on first load.** The structural half is
  deterministic and moves no score: every retained public deed whose definition names a profile gets an
  unenriched stub and starts its profile clock. Reconstructing what those stubs stood for is a separate,
  resumable, budgeted pass, because the content it needs comes from the datapack reload. See
  [MIGRATION.md](MIGRATION.md).

- **`getOpinionBias` answers from the canonical resolved opinion.** Where a profile answer exists, the
  rung is picked from the villager's facet-aware final opinion rather than their scalar one — one term,
  replaced rather than added to, and still hard-clamped to ±8, which holds under the maximal facet term
  exactly as under none. With profiles disabled, unpublished, or unresolvable the pre-0.6.0 answer is
  returned unchanged, and the villager-opinion switch gates both.

- **Acceptance is staged before anything is written.** The profile payload and the credit reservation
  for a deed are computed while nothing is mutated, then applied inside the one canonical mutation that
  accepts it; the receipt lands after that, and the publication after the receipt. A synchronous
  listener can no longer see an accepted deed with no receipt behind it, and a producer that re-delivers
  from inside the event gets a duplicate rather than a second deed.

- **Every write path refuses a read-only store.** A store latched read-only by a future save format
  used to accept a mutation, apply it in memory, and never persist it. Delivery, plain recording,
  supersession, resolution, receipt filing, decay-immunity changes, the administrative set/add, and a
  non-dry-run legacy import now all refuse, retryably, before anything is created. A dry-run import
  still answers, because it writes nothing by definition.

- **`ReputationContext`** is the read half of the transaction seam (`policy()`, `now()`, `data()`),
  made public so one policy snapshot and one evaluation time can be handed down to the profile and
  credit calculators instead of each of them re-reading the config and the clock. Writing stays
  package-private and nothing from it enters the API jar.

### Fixed

- **Admission and eviction now use the configured receipt retention.** The whole-player cap sweep
  passed the *default* receipt horizon rather than the one an operator actually configured, so on a
  tuned server the preflight and the pruning it authorised disagreed about which records were still
  protected. Both halves now read one snapshot, which also carries the new rule that a record holding
  live profile evidence is never pruned to make room.

- **A refused supersession is no longer visible to consumers.** Rolling one back restores the whole
  lifecycle, rather than two scalar fields while the story revision and update clock had already moved
  on.

- **Refusals no longer grow the store.** A deed refused for capacity, or for being unwitnessed and not
  retained, no longer creates the player and community records it declined to write to.

### Known limitation

An interval of **per-community** decay immunity that no query observed ages in one step the next time
anything reads that community, in the profile channel exactly as it already does for the scalar score.
The global switches (master, decay, `enableProfiles`) do not behave that way — those intervals are
recorded as bounded policy epochs and subtracted, so a disabled month is never paid out as a catch-up
burst. Per-community immunity is deliberately left out of that log: one protected village must not
freeze every other village's profile aging.

## [0.5.0] — 2026-9-8

There was no 0.4.1 release; the API-jar work below shipped as part of this one instead, alongside a
reliability pass on how a deed is detected, delivered, retained, and displayed.

The pass follows a source-based review (`docs/MCA-Reputation-0.4.1-Implementation-Plan.md`) of how this
mod's contracts hold up when MCA: Crime, MCA: Quests, and MCA: Conversations are all installed. **Splitting
the claim as that review asks:** everything below is something this mod now does correctly *on its own* —
recording, deduplicating, reconciling, superseding, and displaying a deed the same way regardless of who
else is installed. It is not a claim that the four-addon interaction is now fully correct: Crime's typed
delivery outcomes, pre-link resolution queueing, NPC-offender filtering, and assault-to-killing parity
through its own detection path; Quests' optional-delta preservation and bound restitution targets; and
Conversations' incident-bound amends and status-aware acknowledgment all still need a companion patch to
adopt the seams this release adds. Until each does, install all four and only Reputation's own half of the
handshake is guaranteed. Runtime and built-jar certification against those companions is likewise out of
scope for this entry; see [PRODUCTION_TESTS.md](PRODUCTION_TESTS.md).

**Numbers that moved:** the network protocol goes `"3"` → `"4"` (NeoForge `"4"` → `"5"`) — a client and
server must run matching versions of this mod, same as any earlier protocol bump. The save format goes
`1` → `2`; an existing world migrates automatically, once, the first time it loads, and the migration is
idempotent (running it again is a no-op). `McaReputationApi.getApiVersion()` is unchanged (Forge stays at
`1`, NeoForge at `2`) — nothing that already compiles against this API needs to change, and the new
capability query below is the additive alternative to bumping it.

### Added

- **`apiJar` Gradle task** produces `build/libs/mcareputation-<version>-api.jar`, a compile-only
  artifact containing the `api` package plus a named read-model slice of classes (the `community`
  and `incident` key/enum types) intended for sibling add-ons such as MCA: Conversations. It is for
  sibling add-ons to compile against and must never be shipped inside another mod — MCA:
  Reputation is the only thing that supplies these classes at runtime, and a bundled copy is a
  duplicate-class error, not a fallback. Classes outside `api/` are a read model of the current
  shape of these types, not a stability promise. The new `verifyApiJar` check, wired into `build`,
  fails if an exported class goes missing or a resource leaks into the jar.

- **Capability negotiation.** `McaReputationApi.capabilities(server)` returns a `ReputationCapabilities`
  snapshot: the API version, whether the mod/decay/opinion features are enabled, a set of feature strings
  (`ReputationCapabilities.FEATURE_*` — standing-change envelopes, effective authority, duplicate identity,
  supersede, occurrence time, receipts, delivery, read-only lookup, speaker query, bound resolution, title
  sync, ladder high-water, gossip story), which `CoreIncidentKind`s this mod is still detecting itself, and
  who claims the rest. A companion can ask what this build supports instead of assuming a version number
  implies a feature set.

- **Per-kind detection authority (previously all-or-nothing).** `CoreIncidentAuthority` gains
  `declaredKinds()` (which `CoreIncidentKind`s a companion actually detects), `canDeliver(kind)` (whether
  it can file one right now), and `onServerStopped()`. A companion that declares its kinds is honoured
  exactly for those; one that claims detection without declaring anything falls under the new
  `coreAuthorityUndeclaredKinds` config (`TRUST_LEGACY` / `ASSAULT_KILL_ONLY` / `IGNORE`), default
  **`ASSAULT_KILL_ONLY`** — honouring only villager assault and killing, the two kinds that existed before
  a companion could declare kinds at all. The four positive deeds added in 0.4.0 (rescue, cure, raid,
  optional PvP) are no longer silently suppressed by an authority that has never heard of them.
  `/mcareputation debug authorities` reports the effective per-kind picture: claimed/native, claimant,
  declared-or-legacy, `canDeliver`, and an unavailable reason where one applies.

- **Recoverable delivery.** `McaReputationApi.deliver(IncidentDelivery)` pairs a request with an operation
  identity and returns a `DeliveryOutcome` carrying a typed `ReceiptOutcome` (`APPLIED`, `DUPLICATE`,
  `ACCEPTED_NO_PUBLIC_INCIDENT`, `REFUSED_DISABLED`, `REFUSED_INVALID`, `REFUSED_CAPACITY`). Strictly
  read-only lookups — `findReceipt`, `findIncident`, `receiptFloor` — never create a record, a community,
  or a reconciliation, so a companion can check "did this already happen" without side effects. Receipts
  are kept per player (capped at 512, retained for `receiptRetentionTicks`, 14 in-game days (336000
  ticks) by default) so an operation can be told apart from a genuinely new one even after the deed that produced it
  has been pruned from the visible ledger. A ledger that has nothing left to evict now refuses a new deed
  with `Reason.CAPACITY` instead of silently dropping older history to make room.

- **One accounting seam for superseding.** `McaReputationApi.recordSuperseding(request, SupersedeSpec)` is
  the seam the native assault-then-killing fold now goes through, and the one a future Crime path is meant
  to share, so there is exactly one implementation of "this deed replaces that one" rather than two that
  can disagree.

- **Speaker-aware queries and bound resolution.** `selectIncidents`/`resolveBySelector` gain overloads that
  take a `SpeakerContext`, so "does this villager know about it" can be answered for a specific speaker
  instead of the community at large; the existing speaker-less overloads now fail closed (return nothing)
  if a query asks `knownToSpeaker` without one, instead of silently ignoring the condition.
  `resolveBound(server, player, community, incidentId, status, source, operationKey)` resolves one exact
  incident idempotently, keyed by operation.

- **Title consistency.** Village-scoped title grants now reach registered mirrors the way global grants
  already did, and revocations do too, through two new additive `ReputationMirror` defaults
  (`mirrorTitleRevoked`, `mirrorTitleState`) and a `TitleSnapshot` type. `globalTitles(server, player)`
  reads a player's global titles without needing a community record to exist. `highWaterTierId(...)` takes
  the ladder as a parameter instead of always answering for the default ladder. A jump that crosses several
  tiers at once (an admin `/mcareputation set`, for instance) grants every newly-crossed milestone title
  once, while publishing a single standing-change notification for the actual destination tier.

- **Gossip with a sense of what changed.** `McaReputationApi.gossipStory(...)` returns a `GossipStory`: an
  incident's status, a semantic revision number that moves only on resolution or supersession (never on
  ordinary decay), and correction context for a story that needs walking back. The existing
  `gossipCandidate(...)` path is untouched, so an existing Conversations adapter keeps its current
  baseline behaviour.

- **Standing screen: pagination and richer deed lines.** The community list pages at up to 64 per page,
  with the true total community count carried alongside so the screen can say how many pages there are.
  Each deed line now carries a visibility label (private / witnessed / village-known), the deed's original
  value versus what it currently counts for (with a faded or superseded marker when they differ), and the
  villager-opinion line clears the moment the selected community changes instead of describing the
  previous one for a moment.

- **Three new debug subcommands**, all permission level 2: `/mcareputation debug receipts <player>
  [community]` (receipt count against the cap and retention horizon, and the receipts themselves);
  `/mcareputation debug supersede <player> <community>` (every superseded record for that player/community
  and what absorbed it); `/mcareputation debug quarantine` (what the last save load had to hold back, and
  whether the store is currently read-only because it was written by a newer format).

### Changed

- **Network protocol version bumped to 4.** A 0.4.x client cannot join a 0.5.0 server and vice versa.

- **Save format bumped to 2, migrating automatically on first load.** For every retained incident that
  still carries a dedupe key, a receipt is synthesised that returns that incident's own ID on replay.
  Existing `superseded_by` links are marked terminal. A decay-immune community needs no stored freeze
  clock: the reconciliation gate already advances its clock on every pass without ageing it, so nothing
  catches up on decay it never actually owed. Nothing is invented for history that was already pruned
  before the upgrade, and running the migration a second time is a no-op. A save written by a future
  format is preserved untouched and opened read-only rather than silently rewritten.

- **Decay immunity and the master/decay toggles now hold on every path**, not only some of them: score
  reads, snapshots, opinion queries, incident selection, and admin commands all route through one
  policy-aware reconciliation gate. Turning decay back on after a pause never runs a burst of catch-up
  decay for the time it was off.

- **Standing predicates (the `mcareputation:standing` loot condition and generic queries) no longer depend
  on `enableConversationsIntegration`.** That toggle now only affects what Conversations itself reads.
  `getVillagerOpinionDetailed(...)` distinguishes a genuine zero opinion from one that's `DISABLED`,
  `UNSUPPORTED`, or `UNRESOLVED` — the existing `getVillagerOpinion` overloads are unchanged and delegate
  to it.

- **Scoreboard objective ownership is proven before it is touched.** An existing objective with this mod's
  name is only adopted when its criteria is `dummy` and its display name carries this mod's own marker;
  otherwise it is left alone and a refusal is logged once. Disabling the feature now removes only the
  objective this mod created, where previously there was no removal path at all.

### Fixed

- **Duplicate delivery now reports the incident it already produced,** instead of a bare refusal with no
  way to recover the original ID — `ReputationResult.duplicate(...)` carries it, matching a fix already
  present on the NeoForge branch.

- **A superseded (folded) incident can no longer regain a contribution.** Fold → resolve → reconcile →
  reload → reconcile again leaves its contribution at zero at every step, including after a save/load
  cycle, which previously was not exercised together.

- **A backdated deed is aged before it is announced.** A deed delivered late for an occurrence in the past
  now has its decay applied before any mirror, toast, or tier notification fires for it, instead of
  showing its full un-aged value for a moment.

- **Quiet decay no longer goes silent for mirrors while going loud for toasts, or the reverse.** Every
  semantic standing change — deed, resolution, supersede, decay, admin action, import, reload, migration —
  now publishes exactly one `StandingChange` envelope; decay and reload are marked quiet, so they reach
  mirrors and the displayed tier without a toast, and never register as a first-time tier celebration.

## [0.4.0] — unreleased

Four new automatic deeds (villagers rescued from threats, villagers cured from zombification, raid
victories, and player kills — the last off by default), per-villager opinion derived from what each
villager knew, standing display options (scoreboard objective and tab-list tier visibility), and
three new admin commands for auditing and control. The network protocol bumps to version 3; the save
format is unchanged and forward-compatible.

### Added

- **Four new automatic incidents:** `villager_rescued` (+6, witnessed, decays), `villager_cured`
  (+15, witnessed, no decay), `raid_repelled` (+20, village-wide, decays), and `player_killed_in_village`
  (−12, witnessed, decays; off by default because it is not always the village's business).
  Hooked in `ReputationDeedEvents` with anti-farm dedupe keys in `DeedKeys`; config keys
  `enableCoreRescueIncidents`, `enableCoreCureIncidents`, `enableCoreRaidIncidents`,
  `enableCorePvpIncidents`, `rescueThreatWindowTicks` (100 ticks), `rescueCoalesceTicks` (6000
  ticks). New `CoreIncidentKind` constants for compatibility claims.

- **Per-villager opinion:** A villager's personal standing with a player, derived from incidents that
  villager knows about (through witnessing or hearing) weighted by how they found out. Stored never,
  computed from the village ledger on demand; configured by `enableVillagerOpinion` (true),
  `opinionHearsayPercent` (50), `opinionInvolvedPercent` (150). The standing screen shows one extra
  line when opened from a villager, toggled by client config `showVillagerOpinion`. API:
  `McaReputationApi.getVillagerOpinion(...)` and `getOpinionBias(...)`.

- **Standing visibility:** A scoreboard objective and a tab-list tier suffix, both off by default.
  Configured by `enableScoreboardObjective`, `scoreboardObjectiveName` (default "mcareputation"),
  and `enableTabListTier`; refreshed every `displayRefreshIntervalTicks` (100 ticks). Shows the
  standing in the player's current village, or their best-known one using the same selection rule as
  the standing screen.

- **Admin commands:** `/mcareputation export [player]` (permission 3; writes a timestamped JSON
  snapshot), `/mcareputation top <community> [limit]` (permission 2, default 10, max 50), and
  `/mcareputation community <community> decay <on|off|status>` (permission 3 for on/off, 2 for
  status; toggled communities never decay).

- **Datapack condition and advancement trigger:** `mcareputation:standing` loot condition for gating
  loot and advancement criteria; `mcareputation:tier_reached` advancement trigger for noticing
  standing milestones. Both documented in `DATAPACK.md`.

### Changed

- **Network protocol version bumped to 3.** 0.3.0 clients cannot join 0.4.0 servers and vice versa.

### Notes

- Save format unchanged (FORMAT_VERSION still 1); 0.3.0 saves load without migration, and a 0.4.0
  world's optional `decayImmune` list is dropped silently by 0.3.0 on its next save.

## [0.3.0] — unreleased

Three things: the standing screen now looks like part of the game, it now shows the standing you
actually have, and MCA: Crime can finally be installed alongside this mod without the two of them
charging the same punch twice.

The screen was drawn entirely with flat `fill()` rectangles in a violet scheme of its own — a poor fit
for a screen the player reaches one click from MCA's own interaction screen, and not what §28.2 asks
for when it says to use MCA's visual language rather than a visually unrelated menu. Nothing about
what it *says* changed with the redraw: the same server-authoritative snapshot, the same fields, the
same empty states.

What it said was wrong for a different reason, and a player found it before we did: *"no matter what I
do I have '25 more to acquaintance' and my rank is 'stranger'."* The number was not stuck — the screen
was reading a different village from the one their deeds were written to, and answering honestly about
a place they had never been. That is the Fixed section below, and `DIAGNOSIS.md` carries the full
pipeline trace, the alternatives that were ruled out, and the evidence for each.

The compatibility half is the core-incident authority handshake below. It is a small API and a large
consequence: it is the difference between the two mods being usable together and not.

### Changed

- **The standing screen is drawn from textures, in vanilla's container idiom.** A new sheet at
  `assets/mcareputation/textures/gui/reputation.png` supplies the panel frame, the sunken well the
  deed ledger sits in, the progress track and its fill, the scroller channel and thumb, the section
  rule, and the selector arrow faces. The frame is pixel-identical to vanilla's own container GUI —
  every colour was sampled from the 1.20.1 client jar rather than eyeballed, including the detail
  that the four corners are not alike: where the light and dark bevels meet, vanilla steps the
  outline out by one pixel and leaves a single face-coloured pixel in the notch. The generator that
  produces the sheet, `tools/GenerateGuiTexture.java`, is committed alongside it, so the art can be
  re-derived and reviewed rather than edited blind.
- **Every sprite is nine-sliced, so the panel still shrinks to fit.** §28.2's small-GUI-scale rules
  rule out a fixed-size container texture, so corners are copied and edges repeat instead. When the
  panel gets short enough that the ledger's heading would be written over the tier line, the heading
  and its rule are dropped rather than overlapped.
- **The community selector uses arrow sprites instead of the literal characters `<` and `>`,** which
  is the one part of a Minecraft screen that never looks native. The new `SpriteButton` overrides
  only the label step of vanilla's button rendering, so the frame, the hover, focus and disabled
  states, the click sound and resource-pack compatibility remain vanilla's own. Each button keeps a
  translatable message for narration and reuses it as a tooltip, since it no longer has a caption.
- **Two text colours, both vanilla's.** Fifteen inline hex literals became `0x404040` and
  `0x7F7F7F`, the pair vanilla labels its container screens with. That also settles §28.4 outright:
  with a neutral palette there is no polarity left to encode in colour, so the sign, status and
  wording on each deed's meta line carry it alone rather than merely reinforcing a hue.
- **The header and the deed ledger are wrapped once when the screen opens,** rather than
  re-measured on every frame. It is cheaper, but the point is that the drawn height and the height
  the scrollbar is scaled against were previously two separate walks over the same data and could
  drift apart; now there is one.
- The scroller channel is reserved beside the ledger whether or not it overflows. Reserving it only
  when needed is circular — the wrap width would depend on the wrap — and put the measured and drawn
  heights in disagreement for exactly the lists sitting on the boundary.

### Fixed

- **The standing screen showed "Stranger — 25 more to Acquaintance" for players who had earned
  standing.** Asked for a snapshot with no village named, the server picked whichever village was
  nearest the player's feet and detailed that one; a village with no record is answered with a
  synthesised floor-tier detail, so a player standing anywhere within the 128-block search radius of
  a village they had never dealt with was shown a score of zero however much standing they had
  elsewhere. The write key (the home village of the villager a deed was about) and the read key (the
  nearest village to the player) are answers to two different questions.

  Where you are now wins only when you have a history there; otherwise the reply details the standing
  you actually have; and "you are a stranger here" is reserved for a village you explicitly asked
  about, or for a player who genuinely has no standing anywhere. The decision has a name and a home
  of its own, `SnapshotSelection`, so it can be tested and printed rather than being three lines
  inside a packet handler. No packet shape changed and the protocol version is unmoved.

- **With one village on record, there was no way to reach it from an unknown one.** The selector
  arrows were drawn only when the community *list* held more than one entry, but the detailed
  community need not be in that list at all. One real village plus the village you are standing in is
  two destinations; the arrows now appear, and cycling forward from an off-list selection enters the
  list at the front instead of skipping its first entry. `SelectorMath` holds both decisions as pure
  functions.

### Added

- **`/mcareputation debug standing [<player>] [<community>]`** — everything the standing pipeline
  believes about one player, in one screenful: the raw stored score and baseline, the incident count,
  the active tier and its threshold, the next tier and the exact remaining amount, which store is
  being read, which community the screen would open on and whether the player has a record there,
  the registered mirrors, the integration toggles, and the MCA binding status.

  This is the deliverable half of the bug above. Two opposite faults — a stored number that never
  moves, and a stored number the screen is not reading — produce the same sentence out of a player,
  and until now telling them apart needed a source checkout. The "screen would select" line beside
  the "standing in / has record" line is the pair whose disagreement *is* the fault.

- **Full compatibility with MCA: Crime**, through a core-incident authority handshake.

  This mod detects two deeds entirely by itself — harming an MCA villager and killing one — and MCA:
  Crime detects the same two. Two mods watching the same `LivingHurtEvent` and both filing an assault
  do not produce a disagreement, they produce two penalties for one punch, and neither mod can prevent
  that from its own side. There was no supported way for either to stand down, so the integration was
  unbuildable: MCA: Crime's adapter has been written against
  `McaReputationApi.registerCoreIncidentAuthority` for a version, and until now that method did not
  exist. Installing both mods meant either double-counted villager harm or no integration at all.

  A companion now claims one or more `CoreIncidentKind`s and this mod stands down from detecting them,
  while continuing to own everything downstream — the claimant files the same incident type through
  `record`, so the ledger, scores, decay, gossip and witnesses are byte-for-byte what they would have
  been. `McaReputationApi.hasExternalAuthority` reports whether a claim is currently held, and
  `/mcareputation debug authorities` answers the question an operator actually has, which is "why have
  villager assaults stopped appearing in the ledger".

  Three decisions in it are worth stating, because each has a silent failure mode on the other side:

  - **Ownership is asked per event, not read once at registration.** A companion's detection is
    normally conditional on its own config; a one-time flag would let an operator switch that config
    off and silently disable villager detection in *both* mods, with nothing in either log to connect
    it to. Asking every time means detection returns here on the very next event, no restart.
  - **A claimant that throws is treated as not claiming,** so detection stays with this mod. The risk
    of that direction is a duplicate, which is visible in the ledger the moment it happens; the risk
    of the other is a deed recorded by nobody. A silent loss is worse than a loud duplicate.
  - **Withdrawal is by handle, not by `unregister(authority)`.** Companions commonly register an
    anonymous implementation, and an equality-based removal works right up until a config reload leaks
    a claim nothing can withdraw — which would suppress this mod's detection permanently.

  Additive to API version 1: `getApiVersion()` deliberately does **not** move, because a bridge
  written against the original version neither calls this nor is affected by it, and bumping it would
  make every existing bridge refuse an API it is still fully compatible with.

- **The scroller can be dragged,** and clicking the bare channel takes it to the pointer, as
  vanilla's own lists do. The mapping from a pointer position back to a scroll offset lives in
  `ScrollMath` next to the one that paints the thumb, so the two cannot part company.

### Fixed

- **The scroller no longer creeps away from the pointer as it is dragged.** `ScrollMath.thumbY`
  truncated, so wherever the division landed just under an integer the thumb repainted one pixel
  above where it had been grabbed. It rounds now. This surfaced from asserting the round trip
  through the new drag mapping, not from the re-skin itself.
- **The scroller thumb can no longer be taller than the track it runs in.** Its sixteen-pixel floor,
  there to keep it grabbable, could exceed the available track at punishing GUI scales and produce a
  negative offset.

### Notes

- 244 automated tests, including a round-trip assertion between the scrollbar's paint and drag
  mappings.
- The frame was verified against the one vanilla actually ships by regenerating it at
  `container/generic_54.png`'s own dimensions and diffing, but the screen has not yet been looked at
  in a running client. [PRODUCTION_TESTS.md](PRODUCTION_TESTS.md) still governs a tag.

## [0.2.1] — unreleased

A crash fix. MCA Reborn `7.7.1-alpha.2` renamed its base package from `net.mca` to `net.conczin.mca`,
which moved the Forgix-relocated Forge classes from `forge.net.mca.*` to `forge.net.conczin.mca.*`.
MCA kept the mod id `mca`, so Forge accepted the pairing and the server started — then died on the
first `LivingHurtEvent`.

### Fixed

- **MCA: Reputation no longer crashes servers running MCA 7.7.1 or newer.** 0.2.0 linked against
  `forge.net.mca.*` at compile time, so on 7.7.1 the first villager-or-mob damage event threw
  `NoClassDefFoundError: forge/net/mca/entity/VillagerEntityMCA` out of `McaCompat` and took the
  server tick loop with it — reproducible with `/kill` on any mob. MCA is now resolved by name at
  runtime, and one jar supports MCA 7.6 through 7.7.1+.
- **The compat layer actually fails safe now.** Every method already claimed to, but the
  `instanceof` guard sat *outside* the `try/catch`, and class resolution happens at exactly that
  instruction — which is why a package rename became a crash rather than a degrade. The type test is
  now inside the guarded region, and `LinkageError` is caught ahead of `Throwable` throughout.
- **An unsupported MCA now degrades instead of dying.** A linkage failure trips a one-shot latch that
  disables MCA integration for the session and logs a single error naming the detected MCA build and
  the supported package roots — rather than re-throwing once per damage tick. Standing already in
  the save stays intact and readable with `/mcareputation`.

### Added

- **A startup self-test.** Common setup resolves MCA once and logs one line — either
  `MCA integration active: mca <version> (package root <root>)`, or an error naming exactly which
  members failed to resolve. It checks against the MCA actually installed, which compiling against a
  pinned version cannot do, and it is the first thing to look for in a bug report.

### Changed

- MCA is no longer a compile-time dependency (`runtimeOnly` in `build.gradle`), so reintroducing an
  MCA `import` is now a compile error rather than a test failure. `OptionalClassloadTest` asserts the
  stronger rule that replaced spec §11's old one: *nothing* imports MCA, not even `compat`.

## [0.2.0] — unreleased

A full-tree review before first release: score-integrity fixes, command and interface repairs,
config that does what it says, and the transaction finally under test. 0.1.0 was never published;
0.2.0 is the version that ships.

Compatibility is unchanged from the table below (MC 1.20.1, Forge 47.x, MCA `7.6`–`7.7`), except the
optional companions: the Journal's **[View Deeds]** link needs **MCA: Quests 1.2.0+**, and villager
gossip about deeds plus the standing topic need **MCA: Conversations 1.2.0+**. Older companions keep
working; those features simply are not offered.

### Fixed

**Score integrity**

- Pruning near the score ceiling can no longer silently change a score: the baseline now holds fold
  overflow beyond the visible clamp, and survives a save/load cycle without being re-clamped.
- `/mcareputation set` lands exactly on its target whatever the ledger sums to, using the ledger's
  true unclamped contribution instead of "score minus baseline".
- An unwitnessed villager killing no longer *refunds* a witnessed assault's penalty — the
  assault fold rolls back whenever the killing carries no public weight (unwitnessed-retained,
  duplicate, or refused).
- A throwing add-on listener can no longer make a committed transaction report `ERROR`; every event
  post inside the commit — including tier-title grants — is contained.
- Decay respects `enableScoreDecay` on the resolve and administrative paths, and every read path
  (community list, deed list, dedupe refusals) reconciles decay before reporting a number.
- The tier high-water mark seeds from the tier a player already stood in, so dipping below your
  starting tier and climbing back is not a fake first-time milestone.
- A dry-run legacy import writes nothing — previously it permanently marked the player migrated and
  made the real import impossible. Real imports now post `ReputationChangedEvent` and tier
  transitions (with imported high-water suppressing re-celebration) and write the documented
  `legacy_balance` ledger line.
- The `EXPIRED` incident status is actually assigned by reconciliation, and no longer blocks a
  later genuine apology.
- Cap enforcement can no longer stall on one all-pinned community, and its pruning marks the save
  dirty. The load path enforces the same ledger/dedupe/high-water bounds as the write path.

**Commands**

- Community arguments are a real Brigadier argument type. An unquoted `minecraft:overworld/3` was
  previously unparseable, and the string-typed argument swallowed player names — making
  `/mcareputation get <player>` unreachable. `here` and player forms now disambiguate at parse time.
- The `/mcarep` alias redirects to the registered tree instead of an orphan node, so clients get
  tab-completion; bare `/mcareputation` and `/mcarep` print usage.
- `history` and `incident list` accept community and limit on the self forms (§24: the player
  argument is optional).
- `title grant … global` grants globally instead of silently doing nothing and reporting
  "unchanged"; the bare form resolves the executor's village.

**Interface**

- The standing screen can no longer wedge on "Asking around…": requests are paced client-side to
  match the server's rate limit (the newest wish parks and flushes), and an unanswered request times
  out into the retryable empty state. Fast community cycling can no longer desynchronise the header
  from the footer.
- Titles and tier descriptions cross the wire as resolved text, so dedicated-server clients render
  "Honored" instead of a raw id — network protocol bumped to 2.
- Feedback is buffered per community: one village's tier label can no longer be computed from
  another village's score. A downward tier crossing shows the numeric change alongside the subdued
  message, and a non-milestone climb gets a quiet acknowledgement (`feedback.tier_up`).
- A truncated deed list says "showing N of M"; scrollbar and mouse wheel agree at the boundaries;
  all per-world static state is cleared on server stop.

**Content and config**

- `villager_killed` no longer ships pinned — pinned shipped content made the storage caps
  permanently unenforceable, and pruning folds weight so the score survives either way.
- The two `mcaquests:*` tier titles now ship with definitions here, so a standalone install renders
  their names.
- `enableQuestsIntegration`, `enableConversationsIntegration`, and `mergeChangeNotifications` had
  zero call sites; all three are wired and their documentation matches their behaviour.
- Validation distinguishes errors from advice: strict reloads refuse only genuine errors, an
  over-limit tier bias is an error (the runtime clamps it), and malformed tags or gossip variables
  are caught with the exact file and field.

### Added

- `McaReputationApi.registerImportProvider` / `unregisterImportProvider` — the supported §32.2
  registration path, so companions stay off internal packages — and
  `McaReputationApi.openReputationScreen`, which backs MCA: Quests' Journal **[View Deeds]** link
  (§29.7) with a fresh snapshot ahead of the push.
- The transaction test seam and suites: `ReputationServiceTest` (ordering, dedupe, containment,
  clamp exactness, imports), `CommandTreeTest`, `RequestThrottleTest`, `FeedbackMergeTest`,
  `FeedbackPresentationTest`, `ScrollMathTest`, and a two-way `LangParityTest` — 241 tests in all.

## [0.1.0] — unpublished

The initial development build: a public memory and civic consequence layer for MCA Reborn villages.
Superseded by 0.2.0 before any release was tagged.

### Compatible versions

| Mod | Version |
|---|---|
| Minecraft | `1.20.1` |
| Forge | `47.4.10+` (metadata range `[47,)`) |
| MCA Reborn | `7.6`–`7.7` — built against `7.7.0-beta.2`, verified against `7.6.20` |
| MCA: Quests | `1.1.0+` (optional) |
| MCA: Conversations | `1.1.0+` (optional) |

### Added

**Standing**

- Per-player, per-village public standing, keyed by a dimension-aware `CommunityKey`. Two players in
  one village have separate reputations; the same village id in two dimensions never collides.
- A nine-rung default tier ladder from Infamous to Revered. The positive half is exactly the thresholds
  MCA: Quests already shipped (0 / 25 / 75 / 150 / 300), so no existing world changes meaning; the
  negative half is additive below zero.
- Earned titles, per village or global. Tier titles stay earned if standing later falls — a title
  records something you did, not where you currently stand.
- A celebratory toast the first time you reach a new best tier with a village, tracked by a high-water
  mark so oscillating around a threshold does not replay it. Falling to a lower tier gets a subdued
  message instead.

**Deeds**

- A structured, bounded incident ledger that explains the score rather than duplicating it. Score is
  always recomputable from a baseline plus the retained contributions, and a corrupted cached value is
  repaired on load rather than trusted.
- Fifteen shipped incident types covering assault, killing, quests, projects, situations, promises,
  apology, and restitution.
- Decay: a deed can fade toward zero over days. Computed from a monotonic age counter, so `/time set`
  into the past never returns contribution a player already lost.
- Resolution: a deed can be apologised for, atoned for, forgiven, or disproven. The penalty softens and
  the record stays. Only a strictly stronger resolution takes effect, so a repeatable restitution quest
  cannot pay twice.
- Pruning that discards history in the order it stops mattering, folding any remaining weight into the
  baseline first — so trimming a full ledger never changes the player's score.

**Witnesses and rumour**

- Witness resolution on the event itself, over a bounded box of loaded entities, sorted
  deterministically before the cap so one scene always yields the same set.
- A crime nobody saw has no public consequence. The shipped killing definition keeps it as hidden,
  zero-contribution history; the world remembers even when the village does not.
- Rumour spread by hashing each (incident, villager, community) triple into its own fixed delay. No
  stored pairwise knowledge, no save growth, no tick cost — and once a villager knows something they
  cannot un-know it.

**Automatic detection**

- Villager assault and killing, attributed through direct hits, projectiles, thrown potions, and
  optionally tamed animals. Repeated hits coalesce into one deed; a killing absorbs the assault that
  preceded it so the pair totals the killing's figure rather than stacking.
- Self-defence reduces the penalty rather than waiving it, when the villager demonstrably struck first.
- Nothing else is inferred. Trades, gifts, entering a village, curing, generic mob kills, sleeping,
  marriage, and block placement all earn nothing, deliberately.

**Interface**

- A standalone Standing screen: community, tier, progress, titles, and a scrollable list of what the
  village remembers. Reached from a Standing button on MCA's interaction screen, from an unbound
  keybind, or from MCA: Quests' Journal.
- Merged action-bar feedback, so a quest granting three rewards produces one line rather than three
  that overwrite each other.
- `en_us` localization throughout. Polarity is never conveyed by colour alone.

**Server surfaces**

- The `/mcareputation` command tree (alias `/mcarep`): query, history, adjust, incidents, titles, tiers,
  validation, migration, and debug. Self-queries need no permission; every mutation is audit-logged.
- A dedicated network channel at protocol version 1. Clients cannot send a score, delta, title,
  incident, witness, or village id that the server trusts; snapshot requests are rate limited and every
  payload is bounded before encoding.
- Datapack-driven incidents, tier ladders, and titles, with atomic reload and cross-definition
  validation that reports every problem at once with the exact file and field.
- A stable public Java API and five Forge events, plus a `ReputationMirror` sink and a
  `LegacyImportProvider` seam for add-ons.

### Compatibility

- **Works standalone.** MCA Reborn is the only requirement.
- **No Architectury dependency.** MCA 7.6 declares it itself and 7.7 dropped it; this mod contains no
  Architectury reference, so a 7.7 user who removed it is not blocked.
- **No mixins.** The one place a mixin was a candidate — the Standing button on MCA's interaction
  screen — uses Forge's screen-init event instead, so there is no MCA-internal signature to drift
  against.
- **One binary for MCA 7.6 and 7.7.** Every consumed signature was verified byte-identical across
  `7.6.20` and `7.7.0-beta.2`; the one known drift is consumed through `Object#toString()`.
- Legacy `mcaquests` tier and title datapack paths are still loaded, and `mcaquests:default` is aliased
  to the canonical ladder.
- Pre-Reputation MCA: Quests standing is imported once per eligible player as a non-decaying baseline.
  See [MIGRATION.md](MIGRATION.md) for the policy and its honest limitations.

### Notes

- 163 automated tests cover the pure domain: community keys, score arithmetic, decay, awareness,
  resolution, pruning, dedupe, persistence and its corruption containment, packet bounds, the shipped
  content, and the optional-classloading seam.
- Not yet production-verified. [PRODUCTION_TESTS.md](PRODUCTION_TESTS.md) records the matrix that must
  pass before a release is tagged; compilation and unit tests are explicitly not sufficient.

[0.2.0]: https://github.com/otectus/MCAReputation/releases/tag/v0.2.0
