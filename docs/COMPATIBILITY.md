# Compatibility, Suite Bridges, and Ports

MCA: Reputation works completely standalone with **MCA Reborn**, and integrates cleanly with the rest of the MCA add-on suite and **Townstead**. No optional companion is required at startup or compile time, and removing one leaves your saved standing intact.

---

## MCA Reborn Compatibility

- **Only mandatory dependency:** **MCA Reborn** (`mca`).
- **One jar across 7.6 and 7.7+ (1.20.1 Forge):** MCA Reborn moved its root Java package from `net.mca` to `net.conczin.mca` in `7.7.1`. Rather than compiling against one version, MCA: Reputation resolves MCA classes and methods by name at runtime (`McaReflect`) across all supported roots (`forge.net.conczin.mca`, `forge.net.mca`, `net.conczin.mca`, `net.mca`).
- **No Architectury requirement:** MCA: Reputation contains zero Architectury code and does not declare it. Users on MCA 7.7+ (which dropped Architectury) are never blocked.
- **No mixins on Forge & NeoForge:** Even the **Standing** button on MCA's `InteractScreen` uses loader `ScreenEvent.Init.Post` / `ScreenEvent.Render.Pre` events rather than mixins, surviving MCA's sub-menu widget rebuilds safely.
- **Fail-safe latching:** If an unsupported MCA version breaks reflection, `McaCompat` logs one startup/session `ERROR`, switches MCA integration off cleanly, and keeps existing saved standing readable via `/mcareputation`.

---

## MCA Suite Bridges

All suite integrations are optional and ordered cleanly (`MCA` → `MCA: Reputation` → `MCA: Quests` / `MCA: Conversations` / `MCA: Crime` / `MCA: Corpses` / `MCA: Mob Compatibility` / `Runic Skills` / `Townstead` → `MCA: Kingdoms`) to prevent mod-sorting cycles.

### MCA: Quests (`mcaquests`)

- **Canonical standing authority:** When both mods are installed, MCA: Reputation owns the score, tier ladder, and titles; the Quest Journal's **[View Deeds]** button opens Reputation's Standing screen directly.
- **Named deeds:** Quest completions, failures, abandonments, project phases, project completions/failures, and situation resolutions record named deeds instead of anonymous deltas.
- **Restitution quests:** Quests can check for active incidents (`mcareputation:has_incident`) and formally mark deeds *atoned* (`mcareputation:resolve_incident`) alongside recording `restitution_completed`.
- **Automatic legacy migration:** Existing pre-Reputation shared village scores from Quests migrate once per eligible player into non-decaying baselines.
- **Safe removal fallback:** When `mirrorQuestsFallbackState = true`, Reputation mirrors score, high-water tier, and titles into Quests' own v2 store after every commit so uninstalling Reputation later preserves standing.
- **Known UI note:** MCA: Quests' Journal currently derives tier and next-tier labels from its legacy `mcaquests:default` ladder (which lacks negative rungs), so negative scores may display slightly differently in the Journal than on Reputation's Standing screen.

### MCA: Conversations (`mcaconversations`)

- **Deed gossip:** Villagers who witnessed or heard about a deed tell it in their own personality's voice using `gossipStory` / `gossipCandidate` (superseded or disproven deeds trigger corrections rather than stale stories).
- **Dialogue checks & topics:** Public standing and per-villager facet-aware opinion feed `trust` and `respect` checks (clamped to `±8`, nudging borderline checks without overriding 15-point check margins). You can ask *"What do people think of me around here?"* and apologise publicly (`public_apology`).
- **Age & availability checks:** Babies and toddlers are filtered via MCA's age stage so only appropriate villagers deliver civic assessments.
- **Config toggle:** `enableConversationsIntegration` gates dialogue deeds, gossip, and check biases, while `mcareputation:standing` loot conditions stay active independently.

### MCA: Crime (`mcacrime`)

- **Double-detection prevention (`CoreIncidentAuthority`):** Both mods watch villager harm. MCA: Crime claims `MCA_VILLAGER_ASSAULT` and `MCA_VILLAGER_KILL`, causing MCA: Reputation's native hooks for those kinds to stand down while Crime files the exact same canonical incident types (`villager_assaulted`, `villager_killed`) through the API.
- **Undeclared authority safeguard:** `coreAuthorityUndeclaredKinds` (default `ASSAULT_KILL_ONLY`) prevents older or undeclared authorities from suppressing the four newer core deeds (`villager_rescued`, `villager_cured`, `raid_repelled`, `player_killed_in_village`).
- **Lawful-combat exemptions (`CoreIncidentExemptions`):** Since `0.6.1`, `incident_exemptions_v1` lets Crime exempt lawful combat (such as defending yourself against a thief) even when Reputation's native assault/kill hooks are active.
- **Switching Crime off & safe integration probes (`0.7.1+`):** `enableCrimeIntegration = false` refuses `mcacrime:*`-sourced writes, but does not withdraw Crime's detection claim — disable Crime's own reputation setting if you want Reputation to resume detecting villager harm. Since `0.7.1`, companions can query `McaReputationApi.isIntegrationEnabled(@Nullable ResourceLocation source)` without constructing a server context, and null-server/null-argument `resolve(...)` calls return `DISABLED` or `INVALID` cleanly instead of logging NPE traces (`0.7.2` aligns Forge artifact versioning cleanly with `0.7.1` behavior).

### MCA: Kingdoms (`mcakingdoms` / legacy `ultima_kingdoms`)

- **Durable Standing Journal (`StandingOutbox`):** Since `0.6.1` (save format `4`), every scored local standing change is appended to a persistent world journal. MCA: Kingdoms registers as a consumer (`mcakingdoms:factions`), polls batches (up to 1,024 entries), and acknowledges them after durable disk writes so crashes never lose or double-apply faction standing sync.
- **Rename continuity:** Automatically adopts `ultima_kingdoms:*` cursors for `mcakingdoms:*` consumers after Kingdoms' `0.1.1` rename.
- **Bounded retention & `GAP` recovery:** Retained journal entries are capped by `standingJournalMaxEntries` (`4096` default) so stalled or uninstalled consumers cannot grow the save forever. Inspect cursors with `/mcareputation standing consumers` and drop uninstalled consumers with `forget <id>`.
- **Integration switches:** Controlled by `enableKingdomsIntegration` (plus deprecated `enableUltimaKingdomsIntegration` ANDed with it for one release).

### MCA: Corpses (`mcacorpses`)

- **Loot & revival deeds (`0.6.5+`):** Accepts `mcacorpses:corpse_looted` and `mcacorpses:villager_revived` under `mcacorpses:*`, gated by `enableCorpsesIntegration` in `[integration]`.
- **Compatibility safeguards:** Accepts `"public"` as a datapack alias for `"village"` visibility so `mcacorpses:villager_revived` loads cleanly, and conditionally seeds `CompanionFallbackProfiles` during reload when `mcacorpses` incidents are present without bundled social profile JSONs.

### MCA: Mob Compatibility (`mcamobcompat`)

- **Hostile raider exclusion (`0.6.5+`):** Hidden MCA persons marked with `mcamobcompat_hostile` (Pillagers, Witches, Illagers) are excluded from core villager assault, killing, self-defense, witness, and rescue checks without importing any Mob Compatibility class.
- **Guard & recruit rescue attribution (`0.6.5+`):** `WitnessResolver` and `ReputationDeedEvents` follow `mcamobcompat:proxy` UUID links when resolving threatened entities so saving a bridged Guard Villagers guard or Villager Recruits recruit counts as rescuing their MCA villager person.

### Runic Skills (`runicskills`)

- **API linkage & ordering (`0.6.5+`):** Declared optional `BEFORE` `[0,)` in `mods.toml`, and `ModpackCompatibilityTest` pins all direct `CommunityResolver`, `McaReputationApi`, `ReputationTierChangedEvent`, and `ReputationTiers` entry points consumed by `runicskills`.

---

## Townstead (`townstead`) Integration

MCA: Reputation (`0.6.2+`) includes a dedicated optional adapter over **Townstead 0.8.x**'s (`0.8.0`, `0.8.1`) public `api.v1` contract (`com.aetherianartificer.townstead.api.v1`). See [Townstead Integration & Diagnostics](TOWNSTEAD.md) for the full contract and upstream notes.

| Area | How it works with Townstead 0.8.x |
|---|---|
| **Townstead's three deeds** | Townstead submits `townstead:building_raised` (`+6`), `townstead:building_upgraded` (`+4`), and `townstead:spirit_tier_reached` (`+10`) under `townstead:deeds` when a player reports a building or spirit milestone. |
| **Readable deed lines & gossip** | Because Townstead 0.8.x submits deeds with no subject slot and raw building IDs, MCA: Reputation renders them as readable localized lines (*"Helped establish the village's Bakery"*, *"Helped improve the village's Butchery"*, *"Helped the village grow into its next stage (...)"*) using `buildingType.<id>` with humanized fallbacks. Overriding those incident definitions in a datapack cleanly bypasses this rule. |
| **Chronicles & Political Standing** | Townstead reads Reputation incidents for its Chronicles and computes its own political standing (`hearts / 10 + Townstead deed points + Reputation standing / 10`, integer division). Reputation never writes back into political standing or MCA hearts. |
| **Rebirth behaviour** | Starting a new Townstead life clears MCA hearts and Townstead's own ledger, but **preserves your MCA: Reputation history and standing** (keyed by player UUID; Townstead 0.8.x publishes no rebirth event). |
| **Dialogue screen note** | Townstead's custom dialogue screen does not host the **Standing** button; use the **Open Standing** keybind or `/mcareputation get here`. |
| **Switch & diagnostics** | `enableTownsteadIntegration` refuses `townstead:*` writes as `DISABLED` without queuing backlog. Run `/mcareputation debug townstead` to inspect binding state, `api.v1` capabilities, session intake tallies, and Townstead events vs. accepted deeds. |

- **Older Townstead (`0.7.x`):** Launches cleanly inside `[0.7.5,0.9)`; the adapter reports Townstead as `UNSUPPORTED` (no `api.v1`) and stays inactive.
- **No social profiles on Townstead deeds:** Townstead 0.8.x's three deeds do not author `social_profile` (since building credit is by reporter rather than verified builder), so they move standing without adding profile evidence.

---

## Multi-Version & Loader Port Notes

| Aspect | 1.20.1 Forge (Canonical) | 1.21.1 NeoForge | 26.2 Fabric |
|---|---|---|---|
| **Current Mod Version** | `0.7.3` *(Stoneborn/parchment Standing UI since `0.7.0`)* | `0.7.3` | `0.5.0` *(in-repo Fabric port)* |
| **Loader & Java** | Forge `47.4.10+` · Java 17 | NeoForge `21.1.249+` · Java 21 | Fabric Loader `>=0.19.5` · Java 25 |
| **Mandatory Deps** | MCA Reborn `[7.6,8)` (probed through `7.7.6`) | MCA Reborn `[7.7,8)` (audited `7.8.5`) | MCA Reborn `>=8.1.11`, Fabric API, Forge Config API Port `>=26.2.1` |
| **API / Wire / Save Format** | API v1 · Protocol `"5"` · Save Format `4` | API v2 · Protocol `"6"` · Save Format `4` | API v3 · Wire Gen `5` (config handshake) · Save Format `2` |
| **Public Profiles (`0.6.0`)** | Yes | Yes | Not yet |
| **Standing Journal (`0.6.1`)** | Yes | Yes (parity) | Not yet |
| **Townstead 0.8.x (`0.6.2`)** | Yes (runtime-checked on Forge) | Adapter built from source; **no published NeoForge Townstead 0.8.x yet** (0.7.6 reports unsupported) | Not yet |
| **Button Corner Config (`0.6.3`)** | Yes (`BOTTOM_LEFT` default) | Yes (`BOTTOM_LEFT` default) | Not yet (`TOP_LEFT`) |
| **Mixins** | None | None | **1 mixin** (`ServerPlayerMixin`) for `enableTabListTier` |
| **Save File Location** | `<world>/data/mcareputation.dat` | `<world>/data/mcareputation.dat` | `<world>/data/mcareputation/reputation.dat` (`LegacyLedgerDiscovery` auto-copies legacy Forge saves) |

### Port-specific highlights

- **1.21.1 NeoForge (`MCAReputation_1.21.1`):**
  - **API v2:** Companion mods on 1.21.1 must compile against the NeoForge `apiJar` because events extend NeoForge's `Event` instead of Forge's.
  - **Full `0.6.4`–`0.6.6` feature parity:** Mirrors Forge `0.6.4` (live and cached MCA village names across writes, reads, commands, feedback, and gossip), `0.6.5` (`enableCorpsesIntegration`, `"public"` visibility alias, `CompanionFallbackProfiles`, `mcamobcompat_hostile` & `mcamobcompat:proxy` handling, `FakePlayer` filtering, repeat-credit and policy-snapshot fixes, read-only store guards, feedback merging, collision-avoiding Standing button, and `Runic Skills` optional ordering), and `0.6.6` (`McaReputationConfig.canonicalizeEnumValues` enum config canonicalization).
  - **Durable saves:** Overrides NeoForge's async `SavedData.save` with synchronous `DurableDataWriter` atomic temp-file writes so journal cursors never outrun disk commits.
  - **Extra diagnostic:** Includes `/mcareputation debug integrations` listing live toggles including `quests`, `conversations`, `crime`, `kingdoms`, `corpses`, and `townstead`.
  - **Companion availability:** Quests, Conversations, Crime, Mob Compatibility, Corpses, and Runic Skills run on 1.21.1 NeoForge; Townstead 0.8.x and MCA: Kingdoms do not have published 1.21.1 NeoForge jars yet.
- **26.2 Fabric (`MCAReputation_26.2`):**
  - **API v3 & configuration handshake:** Uses Fabric's configuration-phase handshake (`WIRE_GENERATION = 5`). Fabric companion ports (`MCA: Quests`, `MCA: Conversations`) must build against the Fabric API v3 jar; no Fabric build of `MCA: Crime` exists yet (`enableCrimeIntegration` exists as a forward-compatible config key).
  - **Event timing differences:** Fatal hits do not fire `AFTER_DAMAGE` (cosmetic only on the superseded assault record); zombie villager cures stage for 1 tick after `MOB_CONVERSION` (capped at 64 pending / 40 ticks) and search loaded levels; raids without a resolvable `Raids#getId` are skipped with a debug line.
  - **Keybind lang key:** Uses `key.category.mcareputation.main` instead of `key.categories.mcareputation`.
  - **Moving a Forge world to Fabric:** On first world start, `LegacyLedgerDiscovery` automatically copies `<world>/data/mcareputation.dat` to `<world>/data/mcareputation/reputation.dat`, leaving the original file untouched as a rollback and creating a `.relocated` marker.
