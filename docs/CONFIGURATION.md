# Configuration

MCA: Reputation uses two TOML configuration files, generated automatically on first launch in your instance's `config/` folder:

| File | Location | Authority | Reload Timing |
|---|---|---|---|
| **Common** | `config/mcareputation-common.toml` | **Server-authoritative.** On multiplayer servers, only the server's file is used; clients cannot override scores, detection, or limits. | Loaded at startup and updated automatically when the mod loader reloads server/common configs (via `ReputationConfigLifecycle`). |
| **Client** | `config/mcareputation-client.toml` | **Presentation only.** Controls buttons, toasts, action-bar text, and whether exact numbers are displayed. | Applied immediately on load/reload on the client. |

> [!TIP]
> For modpacks shipping pre-configured server defaults across new instances, include a configured `config/mcareputation-common.toml` in your pack (or place common/server defaults alongside your instance's `defaultconfigs/` workflow if your launcher/pack tool syncs `config/`).

Two guarantees hold for every setting:

1. **Turning a subsystem off never deletes saved data.** Disabling `enableScoreDecay`, `enableProfiles`, `enableReputation`, or any integration switch pauses behavior without wiping scores, deeds, titles, or profile evidence.
2. **Bounds can only tighten, never overflow.** Accessors clamp every config option against hard structural ceilings in `ReputationBounds` and `ReputationPolicy`.
3. **Enum config canonicalization (`0.6.6+`):** On `ModConfigEvent.Loading` and `ModConfigEvent.Reloading`, `ReputationConfigLifecycle.canonicalizeEnums` invokes `McaReputationConfig.canonicalizeEnumValues` to rewrite loader-inserted `Enum` instances or case-variant strings (such as `"bottom_right"`) in `[integration].coreAuthorityUndeclaredKinds` and `[display].reputationButtonCorner` into their exact uppercase constant names (e.g., `"ASSAULT_KILL_ONLY"`, `"TOP_RIGHT"`, `"BOTTOM_LEFT"`), preventing third-party config GUIs like **Jupiter** from flagging false `"missing entry"` errors while preserving valid choices.

---

## Common Config (`mcareputation-common.toml`)

### `[general]`

| Key | Default | Type / Range | Effect |
|---|---|---|---|
| `enableReputation` | `true` | boolean | Master switch. When `false`, no new incidents record, scores do not change, and decay freezes. Existing standing, titles, and deeds remain intact in the save. |
| `debugLogging` | `false` | boolean | Enables verbose `DEBUG` logging for MCA access failures, witness scans, dedupe refusals, and score math. Never logs per tick. |

### `[scoring]`

| Key | Default | Type / Range | Effect |
|---|---|---|---|
| `minimumScore` | `-1000` | int (`-1000000 … 0`) | Lower clamp on standing per community. Normalised automatically if accidentally set above `maximumScore`. |
| `maximumScore` | `1000` | int (`0 … 1000000`) | Upper clamp on standing per community. Guaranteed strictly above `minimumScore`. |
| `defaultVillageSearchRadius` | `128` | int (`16 … 512`) | Radius in blocks searched for a village when an action or `/mcarep ... here` has no direct home village. Never invents a community if none is within range. |
| `enableScoreDecay` | `true` | boolean | Enables linear decay per incident datapack rules. When `false`, reconciled communities freeze in place without catch-up decay on re-enable. *(Note: communities never queried/reconciled during a pause age in one step on their next read, because decay uses the world clock rather than a per-community pause log.)* |
| `enableTierTitles` | `true` | boolean | Grants a tier's `grants_title` reward the first time a player reaches its threshold. |

### `[core_events]`

| Key | Default | Type / Range | Effect |
|---|---|---|---|
| `enableCoreAssaultIncidents` | `true` | boolean | Automatically record `villager_assaulted` when a player harms an MCA villager. |
| `enableCoreKillingIncidents` | `true` | boolean | Automatically record `villager_killed` when a player kills an MCA villager. |
| `enableCoreRescueIncidents` | `true` | boolean | Automatically record `villager_rescued` when a player kills a hostile mob threatening an MCA villager. |
| `enableCoreCureIncidents` | `true` | boolean | Automatically record `villager_cured` when a player cures a zombie villager into an MCA villager. |
| `enableCoreRaidIncidents` | `true` | boolean | Automatically record `raid_repelled` when a player receives Hero of the Village after a raid victory. |
| `enableCorePvpIncidents` | `false` | boolean | Automatically record `player_killed_in_village` when a player kills another player near a village. Off by default so server duels stay private. |
| `rescueThreatWindowTicks` | `100` | int (`1 … 1200`) | Ticks after a mob last hit a villager during which killing that mob still counts as a rescue even if aggro dropped. |
| `rescueCoalesceTicks` | `6000` | int (`0 … 72000`) | Fixed bucket length (ticks) coalescing repeated rescues of the same villager by the same player (`0` disables bucketing). |
| `minimumIncidentDamage` | `1.0` | double (`0.0 … 1024.0`) | Minimum post-armour/absorption damage (on 1.20.1/1.21.1; post-shield `damageTaken` on Fabric 26.2) required to trigger an assault deed. |
| `attributeTamedDamage` | `true` | boolean | Attributes damage/kills caused by a player's tamed animal (`OwnableEntity`) to that owner. Projectiles and potions always attribute to their thrower/shooter. |
| `selfDefenseWindowTicks` | `100` | int (`0 … 6000`) | Ticks after a villager strikes a player during which retaliating counts as self-defence (`0` disables self-defence). |
| `selfDefenseMultiplier` | `0.25` | double (`0.0 … 1.0`) | Penalty multiplier applied to a self-defence assault, truncated toward zero (`-8 * 0.25 = -2`). |
| `assaultCoalesceTicks` | `200` | int (`1 … 24000`) | Sliding window in ticks grouping repeated blows against the same villager into a single assault deed (and matching a precursor assault when a killing follows). |

### `[witnesses]`

| Key | Default | Type / Range | Effect |
|---|---|---|---|
| `witnessRadius` | `24` | int (`1 … 128`) | Radius in blocks around an event scanned for living MCA villager witnesses (also used to ensure rescues happen near the threatened villager). Only runs when an event fires. |
| `maxWitnesses` | `32` | int (`1 … 32`) | Maximum witness UUIDs stored per incident (closest villagers first, tie-broken by UUID). |
| `requireWitnessLineOfSight` | `true` | boolean | Requires unobstructed sightlines before a bystander counts as a witness. |
| `minRumorDelayTicks` | `6000` | int (`0 … 1000000`) | Minimum deterministic delay in ticks (`6000` = 5 minutes) before a non-witness resident hears a rumour. |
| `maxRumorDelayTicks` | `48000` | int (`0 … 10000000`) | Maximum deterministic rumour delay (`48000` = 2 in-game days). Clamped upward to `minRumorDelayTicks` if set lower. |
| `enableVillagerOpinion` | `true` | boolean | Enables per-villager opinion derivation (`OpinionResolver`) from deeds that villager knows about. |
| `opinionHearsayPercent` | `50` | int (`0 … 100`) | Percentage weight of hearsay deeds and community baseline in a villager's personal opinion. |
| `opinionInvolvedPercent` | `150` | int (`100 … 300`) | Percentage weight of deeds where that villager was directly involved as a subject. |

### `[profiles]` *(0.6.0+ — Forge 1.20.1 & NeoForge 1.21.1)*

| Key | Default | Type / Range | Effect |
|---|---|---|---|
| `enableProfiles` | `true` | boolean | Master switch for recognition & social facets. When `false`, no new profile evidence is created, profile queries report `DISABLED`, stored payloads stay intact, and profile aging freezes via bounded policy epochs (`ProfileFreezeLog`) with no catch-up burst. |
| `enableRepeatCredit` | `true` | boolean | Enables anti-grind scaling schedules on commendable services. When `false`, future services award 100% credit, though window trackers still advance so toggling it back on does not invite instant farming. |
| `enableFacetOpinion` | `true` | boolean | Lets known social facets adjust a villager's personal opinion (weighted by their MCA personality if resolved). When `false`, observer views report `TraitBasis.DISABLED`. |
| `maxFacetOpinionAdjustment` | `25` | int (`0 … 100`) | Operator ceiling in opinion points on the combined facet term before selecting a tier check bias (`0` disables the term while keeping diagnostic reporting). |

### `[limits]`

| Key | Default | Type / Range | Effect |
|---|---|---|---|
| `maxIncidentsPerCommunity` | `64` | int (`1 … 64`) | Maximum retained incidents per player per community. Active contributing deeds, pinned deeds, live profile evidence, and recent negative deeds inside `receiptRetentionTicks` are never evicted; if full, new deeds refuse with `CAPACITY`. |
| `maxIncidentsPerPlayer` | `512` | int (`1 … 512`) | Maximum retained incidents across all communities for one player under the same safe eviction rules. |
| `receiptRetentionTicks` | `336000` | int (`0 … 100000000`) | Ticks (`336000` = 14 in-game days) a delivery receipt stays answerable (up to 512 receipts per player). `0` switches off the retention horizon. |
| `reconcileOnlineIntervalTicks` | `1200` | int (`20 … 72000`) | Ticks between background decay reconciliation sweeps for **online players only**. |
| `strictJsonValidation` | `false` | boolean | When `true`, any datapack validation error rejects the entire reload instead of skipping bad files (previously loaded definitions remain live either way). |

### `[integration]`

| Key | Default | Type / Range | Effect |
|---|---|---|---|
| `enableQuestsIntegration` | `true` | boolean | Accepts deed/resolution writes from `mcaquests:*`. Queries (`getScore`, tiers, titles) stay active even when `false`. |
| `enableConversationsIntegration` | `true` | boolean | Enables MCA: Conversations check biases, gossip candidates, and dialogue writes (`mcaconversations:*`). Does **not** disable `mcareputation:standing` loot conditions. |
| `enableCrimeIntegration` | `true` | boolean | Accepts civic writes from `mcacrime:*`. Does not revoke Crime's `CoreIncidentAuthority` claim (disable Crime's own setting too if you want Reputation to take back detection). |
| `enableCorpsesIntegration` | `true` | boolean | Accepts corpse looting and villager revival writes from `mcacorpses:*`. Off refuses them as `DISABLED`. *(0.6.5+)* |
| `enableKingdomsIntegration` | `true` | boolean | Accepts faction-sync effects from `mcakingdoms:*` (and `ultima_kingdoms:*`). *(0.6.1+)* |
| `enableUltimaKingdomsIntegration` | `true` | boolean | Deprecated alias for `enableKingdomsIntegration` kept for one release. If either switch is `false`, Kingdoms writes are refused. *(0.6.1+)* |
| `enableTownsteadIntegration` | `true` | boolean | Accepts deeds/resolutions from `townstead:*` (`building_raised`, `building_upgraded`, `spirit_tier_reached`). Off refuses them as `DISABLED` without queuing backlog. *(0.6.2+)* |
| `standingJournalMaxEntries` | `4096` | int (`256 … 1048576`) | Maximum unacknowledged journal entries retained for consumers like MCA: Kingdoms. Consumers further behind lapse with `GAP`. *(0.6.1+)* |
| `coreAuthorityUndeclaredKinds` | `ASSAULT_KILL_ONLY` | enum (`TRUST_LEGACY`, `ASSAULT_KILL_ONLY`, `IGNORE`) | Controls which `CoreIncidentKind`s an undeclared authority may suppress (`ASSAULT_KILL_ONLY` trusts only assault and kill, protecting rescue/cure/raid/PvP). |
| `mirrorQuestsFallbackState` | `true` | boolean | Mirrors score, high-water tier, and titles into MCA: Quests' fallback v2 store after every commit so uninstalling Reputation preserves progress. |
| `migrateLegacyQuestsData` | `true` | boolean | Enables one-time per-player import of legacy pre-Reputation MCA: Quests shared village scores at login. |

### `[visibility]`

| Key | Default | Type / Range | Effect |
|---|---|---|---|
| `enableScoreboardObjective` | `false` | boolean | Maintains a `dummy` scoreboard objective showing each online player's standing with their current village. Only adopts or removes objectives bearing this mod's marker; never touches pre-existing custom objectives. |
| `scoreboardObjectiveName` | `"mcareputation"` | non-blank string | Name of the managed scoreboard objective. |
| `enableTabListTier` | `false` | boolean | Appends `[Tier]` after each online player's tab-list display name (stacking with existing prefixes/suffixes). *(Requires `ServerPlayerMixin` on Fabric 26.2.)* |
| `displayRefreshIntervalTicks` | `100` | int (`20 … 1200`) | Ticks between online-player display sweeps so walking between villages updates scoreboard/tab-list displays promptly. |

---

## Client Config (`mcareputation-client.toml`)

### `[display]`

| Key | Default | Type / Range | Effect |
|---|---|---|---|
| `showReputationButton` | `true` | boolean | Shows the **Standing** button on MCA's villager interaction screen. |
| `reputationButtonCorner` | `BOTTOM_LEFT` | enum (`TOP_LEFT`, `TOP_RIGHT`, `BOTTOM_LEFT`, `BOTTOM_RIGHT`) | Corner placement of the **Standing** button on MCA's interaction screen (`BOTTOM_LEFT` avoids MCA's top-left villager info; `0.6.5+` automatically shifts away from colliding buttons). *(0.6.3+; fixed `TOP_LEFT` on Fabric 26.2 0.5.0)* |
| `showChangeActionBar` | `true` | boolean | Displays routine standing changes on the action bar. |
| `showTierToasts` | `true` | boolean | Displays a toast the first time you reach a new highest tier in a village. |
| `showNegativeTierMessages` | `true` | boolean | Prints a quiet chat message when your standing drops into a lower tier. |
| `mergeChangeNotifications` | `true` | boolean | Combines same-tick standing updates across villages into one action-bar line instead of overwriting with only the newest. |
| `showExactScore` | `true` | boolean | Shows exact numeric standing scores and points-to-next-tier. Set `false` for tier names and qualitative progress only. |
| `showIncidentDeltas` | `true` | boolean | Shows numeric contribution numbers next to deeds in the Standing screen. |
| `showVillagerOpinion` | `true` | boolean | Shows the interacted villager's personal opinion beneath the village tier when opening the screen from a villager. |

### `[profiles]` *(0.6.0+ — Forge 1.20.1 & NeoForge 1.21.1)*

| Key | Default | Type / Range | Effect |
|---|---|---|---|
| `showRecognition` | `true` | boolean | Displays your recognition tier (`Known here: ...`) in the Standing screen header. |
| `showKnownFor` | `true` | boolean | Displays up to three dominant social traits (`Known for: ...`) in the Standing screen header. |
| `showObserverProfile` | `true` | boolean | Shows what the interacted villager knows you for and how many deeds they heard/saw/experienced. |
| `showExactProfileValues` | `false` | boolean | Displays numeric recognition/facet values and observer facet adjustments alongside descriptive words. |

---

## Practical Preset Combinations

- **Quests-only standing (no automatic villager penalties):**
  Set `enableCoreAssaultIncidents = false` and `enableCoreKillingIncidents = false` so standing moves strictly through quests, projects, situations, and rescues/cures.
- **No decay (permanent civic memory):**
  Set `enableScoreDecay = false` so deeds keep their full value indefinitely (or until resolved).
- **Immersion mode (hide raw numbers):**
  In `mcareputation-client.toml`, set `showExactScore = false`, `showIncidentDeltas = false`, and `showExactProfileValues = false` — villagers and the Standing screen describe everything in tiers and qualitative traits.
- **Harsher, faster-spreading villages:**
  Raise `witnessRadius` (e.g., `48`), lower `minRumorDelayTicks` (e.g., `1200`), and lower `selfDefenseMultiplier` toward `0.0` or set `selfDefenseWindowTicks = 0`.
