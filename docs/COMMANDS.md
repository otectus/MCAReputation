# Commands

Root command: **`/mcareputation`** (alias **`/mcarep`**).

Running `/mcareputation` with no arguments prints a short usage hint. Self-queries need **no elevated permission** (`0`); inspecting another player, mutating data, validating packs, or running diagnostics requires permission level **2** (`gamemaster`), and destructive or server-wide retention actions require level **3** (`admin`). Every score, incident, and title mutation writes an **AUDIT** line to the server log recording who ran it, the target, the community, old/new values, and the reason.

---

## Community Argument Syntax

Every `<community>` argument accepts either:

- **`<dimension>/<villageId>`** — e.g., `minecraft:overworld/3` or `minecraft:the_nether/1` (tab-completed from known villages in the store).
- **`here`** — resolves the nearest MCA village within `defaultVillageSearchRadius` (`128` blocks by default) around the executor.

> [!NOTE]
> Bare village integers (such as `3`) are rejected on purpose: MCA Reborn numbers villages per dimension, so an unqualified number is ambiguous when villages exist in multiple dimensions.

---

## Player Queries (Permission 0)

Players can inspect their own standing and loaded tier ladders without operator permissions. Passing `[player]` requires **permission 2**.

![Chat printout of /mcareputation get and /mcareputation tiers displaying all nine standing levels from Infamous to Revered](/screenshots/docs/mca-reputation/reputation-tiers-command.webp "Inspect current village standing and full ladder thresholds using /mcareputation get and tiers.")

| Command | Permission | Arguments & Defaults | Effect |
|---|---|---|---|
| `/mcarep get [community]` | `0` | `community`: defaults to `here` | Prints your score, tier name, and recorded deed count in that village. Returns the score. |
| `/mcarep get <player> [community]` | `2` | `community`: defaults to `here` | Prints another player's standing in that village. |
| `/mcarep list [player]` | `0` (self) / `2` (other) | `player`: defaults to self | Lists every community where the player holds a record, with score and tier. |
| `/mcarep history [community] [limit]` | `0` | `community`: defaults to `here`; `limit`: `1–64` (default `10`) | Prints recent deeds with display text, incident type, status, current contribution, pinned tag, and short UUID. |
| `/mcarep history <player> [community] [limit]` | `2` | `community`: defaults to `here`; `limit`: `1–64` (default `10`) | Prints recent deeds for another player. |
| `/mcarep incident list [community]` | `0` | `community`: defaults to `here` | Lists up to `20` recent incidents for yourself in that village. |
| `/mcarep incident list <player> [community]` | `2` | `community`: defaults to `here` | Lists up to `20` recent incidents for another player. |
| `/mcarep title list [player]` | `0` (self) / `2` (other) | `player`: defaults to self | Lists all global and village-scoped titles held by the player. |
| `/mcarep tiers [ladder]` | `0` | `ladder`: defaults to `mcareputation:default` | Lists every tier in the ladder with its minimum score threshold and trust/respect biases. |

---

## Score, Incident & Title Management (Permission 2)

| Command | Permission | Arguments | Effect |
|---|---|---|---|
| `/mcarep add <player> <amount> [community] [reason]` | `2` | `amount`: `-1000000 … 1000000`; `community`: default `here`; `reason`: optional text | Adds `amount` to the player's non-decaying baseline in that village and audit-logs the reason. |
| `/mcarep set <player> <amount> [community] [reason]` | `2` | `amount`: `-1000000 … 1000000`; `community`: default `here`; `reason`: optional text | Sets the player's effective standing in that village to `amount` (adjusting baseline) and audit-logs the reason. |
| `/mcarep incident add <player> <type> [community]` | `2` | `type`: incident ResourceLocation; `community`: default `here` | Records a new incident of `<type>` for `<player>` using a unique command dedupe key. |
| `/mcarep incident resolve <player> <incident> <status>` | `2` | `incident`: full UUID; `status`: `active`, `apologized`, `atoned`, `forgiven`, `disproven`, or `expired` | Resolves an existing incident (automatically locates its owning community) and adjusts its contribution per its resolution multipliers. |
| `/mcarep incident pin <player> <incident> <pinned>` | `2` | `incident`: full UUID; `pinned`: `true` or `false` | Pins or unpins an incident so cap-based pruning cannot evict it. |
| `/mcarep title grant <player> <title> [global\|community]` | `2` | `title`: title ResourceLocation; scope defaults to `here` unless `global` or a community is given | Grants a global or village-scoped title to `<player>`. |
| `/mcarep title revoke <player> <title> [global\|community]` | `2` | `title`: title ResourceLocation; scope defaults to `here` unless `global` or a community is given | Revokes a global or village-scoped title from `<player>`. |

---

## Administration, Migration & Standing Journal (Permission 2–3)

| Command | Permission | Arguments | Effect |
|---|---|---|---|
| `/mcarep top <community> [limit]` | `2` | `limit`: `1–50` (default `10`) | Reconciles all players with records in `<community>` and ranks the highest scores. |
| `/mcarep validate` | `2` | — | Runs `ReputationContentValidator` across all loaded incidents, tier ladders, titles, facets, recognition ladders, profiles, and credit policies (including any lenient-mode sanitised profile problems from the latest reload), listing errors and advisory warnings with exact IDs. |
| `/mcarep reload` | `2` | — | Delegates to vanilla `/reload` (executed at permission level `4`) so reputation datapacks reload with all server packs. |
| `/mcarep migrate status [player]` | `2` | `player`: defaults to self | Shows registered legacy import providers and which migration markers exist on the player's record. |
| `/mcarep migrate run <players> [--dry-run]` | `2` | `players`: target selector (e.g., `@a`); `--dry-run`: optional | Runs (or previews) legacy MCA: Quests import for matching players, bypassing login eligibility heuristics (`force = true`). Idempotent per player. |
| `/mcarep community <community> decay status` | `2` | `community`: explicit key or `here` | Checks whether score and profile decay are `on` or `off` (immune) in that village. |
| `/mcarep community <community> decay on\|off` | `3` | `community`: explicit key or `here` | Enables or freezes decay immunity for all players in that village. |
| `/mcarep export [player]` | `3` | `player`: optional single player | Writes a JSON export (`format`, `mod_version`, `exported_at`, `data`) synchronously to `<world>/mcareputation/export-YYYYMMDD-HHmmss[-player].json`. |
| `/mcarep standing consumers` | `2` | — | Shows the standing journal size, tail, trimmed index, retention bound, and every registered/dormant consumer cursor (e.g., `mcakingdoms:factions`). *(0.6.1+; not in Fabric 26.2 0.5.0)* |
| `/mcarep standing consumers forget <consumer>` | `3` | `consumer`: ResourceLocation ID | Permanently drops a departed consumer's journal cursor so retained entries can trim at next save. *(0.6.1+; not in Fabric 26.2 0.5.0)* |

---

## Diagnostic (`debug`) Commands (Permission 2)

All `/mcareputation debug ...` commands require permission level **2**. Except for `debug profilemigration run <budget>`, every debug command is non-mutating.

| Command | Arguments | What it inspects |
|---|---|---|
| `/mcarep debug standing [community]` / `... <player> [community]` | Optional `player` and `community` | Prints the complete standing pipeline for one player: store identity, known communities, village at feet (`here`), which community the Standing screen would unpromptedly select, stored `score`/`baseline`/tier/high-water/next tier, **last snapshot sent to that player's client**, per-incident `createdGameTime` / `appliedGameTime` / `decayElapsedTicks` / weight, registered mirrors, integration flags, and active MCA binding root. |
| `/mcarep debug community` | — | Prints the community around you (`here`), total known communities, and up to 30 community keys. |
| `/mcarep debug witnesses` | *(Player only)* | Runs an instant witness scan at your current position using live `witnessRadius` and `requireWitnessLineOfSight` rules and lists matching villager UUIDs. |
| `/mcarep debug authorities` | — | Shows `coreAuthorityUndeclaredKinds` policy, registered `CoreIncidentExemptions`, registered `CoreIncidentAuthority` claims, and which mod currently detects each of the six `CoreIncidentKind` types (and why any claim is suppressed/unavailable). |
| `/mcarep debug receipts <player> [community]` | `player`, optional `community` | Lists kept receipt count, `receiptRetentionTicks`, player `receiptFloor`, per-community incident count vs. `maxIncidentsPerCommunity`, evictable count, `canAdmit`, and stored delivery receipts. |
| `/mcarep debug supersede <player> <community>` | `player`, `community` | Lists every terminal superseded incident in that community, which successor absorbed it, `storyRevision`, and original `baseDelta`. |
| `/mcarep debug quarantine` | — | Reports held malformed save entries, saved-data format version (`loaded` vs `FORMAT_VERSION`), and whether the store is latched **read-only**. |
| `/mcarep debug townstead` | — | Prints loader/mod/API version, Townstead binding state (`ABSENT`, `UNSUPPORTED`, `FAILED`, `BOUND`), `api.v1` revision, ownership & switches, each `TownsteadCapability` status, session deed/resolution intake tallies, last accepted/refused deed, Townstead event counts vs. accepted deeds, community at feet, and political/rebirth policy. *(0.6.2+)* |
| `/mcarep debug profile <player> <community>` | `player`, `community` | Strictly read-only (`Intent.INSPECT`): prints `ProfileCapabilities`, availability/coverage, public vs. raw recognition subunits, revisions/content generation, dominant traits, per-facet values/evidence/eligibility, payload origins, suppressed credit count, and neutral-observer facet opinion adjustment. *(0.6.0+)* |
| `/mcarep debug credit <player> <community>` | `player`, `community` | Non-consuming peek at repeat-credit group and subject trackers, overflow status, next ordinal, next basis-point percentage, and window end tick. *(0.6.0+)* |
| `/mcarep debug profileincident <player> <community> <incident>` | `player`, `community`, `incident` UUID | Prints one deed's frozen profile payload channel by channel (`authored`, `credited`, `current`, settlement status, lifetime, decay step, repeat-credit group/role ordinals, and supersession info). *(0.6.0+)* |
| `/mcarep debug profilemigration [run <budget>]` | Optional `run <1–256>` | Shows legacy profile enrichment coverage, quarantined profile payloads, read-only state, and save format. With `run <budget>`, immediately enriches up to `<budget>` pending player records. *(0.6.0+)* |
| `/mcarep debug integrations` | — | Prints API version, live `[integration]` config flags (`quests`, `conversations`, `crime`, `kingdoms`, `corpses`, `townstead`), and core-incident authority claims. |
