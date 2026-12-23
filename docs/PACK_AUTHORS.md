# Pack Authors, Datapacks, World Migration & Java API

Every deed, tier ladder, title, facet, recognition tier, incident profile, and repeat-credit schedule in MCA: Reputation is **datapack-driven** and hot-reloaded by `/reload`.

- **Resource / Datapack `pack_format`:** `15` on Minecraft **1.20.1** (Forge), `48` on **1.21.1** (NeoForge).
- **Reload safety:** Invalid definitions never crash `/reload` — broken files are logged and skipped while the previously loaded registry stays live (enable `strictJsonValidation = true` to reject the whole reload on any error). Run `/mcareputation validate` to check every loaded file at once.

---

## Datapack Folder Layout

| Directory | Purpose | Notes |
|---|---|---|
| `data/<ns>/mcareputation/incidents/**/*.json` | Incident definitions | What a deed is worth, visibility, decay, resolution multipliers, gossip, and `social_profile`. |
| `data/<ns>/mcareputation/reputation_tiers/**/*.json` | Standing tier ladders | Named tiers, thresholds, trust/respect biases, and milestone `grants_title`. Also reads legacy `data/<ns>/mcaquests/reputation_tiers/`. |
| `data/<ns>/mcareputation/titles/**/*.json` | Earned titles | Global or village-scoped badges. Also reads legacy `data/<ns>/mcaquests/titles/`. |
| `data/<ns>/mcareputation/facets/**/*.json` | Social profile facets *(0.6.0+)* | Bipolar/unipolar traits, display ranges, label thresholds, and MCA personality weights. Strict JSON (no duplicate keys). |
| `data/<ns>/mcareputation/recognition_tiers/**/*.json` | Recognition ladders *(0.6.0+)* | Non-negative fame rungs (`0 … 1000`). Strict JSON. |
| `data/<ns>/mcareputation/incident_profiles/**/*.json` | Social deed profiles *(0.6.0+)* | Recognition/facet points, channel lifetimes, resolution modes, and repeat-credit group. Strict JSON. |
| `data/<ns>/mcareputation/credit_policies/**/*.json` | Repeat-credit schedules *(0.6.0+)* | Non-increasing basis-point schedules and per-subject limits over a window. Strict JSON. |

A definition's ResourceLocation ID is `<namespace>:<relative_path_without_extension>`: e.g. `data/mypack/mcareputation/incidents/crime/arson.json` → `mypack:crime/arson`.

---

## Complete Inline JSON Examples

### 1. Incident Definition

Path: `data/mypack/mcareputation/incidents/crime/arson.json`

```json
{
  "display": { "translate": "mypack.incident.arson" },
  "default_delta": -30,
  "visibility": "witnessed",
  "severity": "severe",
  "tags": ["crime", "fire"],
  "retention_ticks": 336000,
  "decay": {
    "type": "linear_to_zero",
    "delay_ticks": 48000,
    "amount_per_day": 2
  },
  "resolution": {
    "apologized": 0.9,
    "atoned": 0.4,
    "forgiven": 0.0,
    "disproven": 0.0
  },
  "gossip": {
    "tone": "condemnation",
    "phrase": "mypack.gossip.arson",
    "with": ["player", "subject"]
  },
  "pinned": true,
  "retain_unwitnessed": true,
  "max_override_abs": 40,
  "social_profile": "mypack:arson_profile"
}
```

- **Visibility:** `private` (subjects only, `default_delta` must be `0`), `witnessed` (witnesses immediately, residents after rumour delay), `village` (all residents immediately; `"public"` is accepted as a load alias), `global` (reserved, currently behaves as `village`).
- **Display slots:** `%1$s` = primary subject, `%2$s` = second subject, `%3$s` = source title (quest/project name), `%4$s` = current contribution.
- **Gossip `with` variables (up to 4):** `player`, `subject`, `subject_2`, `source_title`, `giver`, `amount`, or any context key.
- **Decay:** `{"type": "none"}` or `{"type": "linear_to_zero", "delay_ticks": <long>, "amount_per_day": <int > 0>}`.

### 2. Reputation Tier Ladder

Path: `data/mypack/mcareputation/reputation_tiers/custom.json`

```json
{
  "tiers": [
    {
      "id": "outcast",
      "threshold": -100,
      "name": { "translate": "mypack.tier.outcast" },
      "description": { "translate": "mypack.tier.outcast.desc" },
      "trust_bias": -4,
      "respect_bias": -6
    },
    {
      "id": "stranger",
      "threshold": 0,
      "name": { "translate": "mypack.tier.stranger" },
      "trust_bias": 0,
      "respect_bias": 0
    },
    {
      "id": "champion",
      "threshold": 200,
      "name": { "translate": "mypack.tier.champion" },
      "trust_bias": 4,
      "respect_bias": 8,
      "grants_title": "mypack:village_guardian"
    }
  ]
}
```

- Thresholds must **strictly ascend**, and the lowest threshold must let `0` fall into a valid tier.
- `trust_bias` and `respect_bias` are capped inside `±8` (values at or beyond `±15` fail validation).

### 3. Title Definition

Path: `data/mypack/mcareputation/titles/village_guardian.json`

```json
{
  "name": { "translate": "mypack.title.village_guardian" },
  "description": { "translate": "mypack.title.village_guardian.description" },
  "scope": "village",
  "revocable": false,
  "icon": "minecraft:shield"
}
```

- `scope`: `"village"` or `"global"`. Undefined titles still preserve ownership IDs if a pack is later removed. (`revocable` and `icon` are reserved schema fields carried for forward compatibility.)

### 4. Social Facet *(0.6.0+)*

Path: `data/mypack/mcareputation/facets/piety.json`

```json
{
  "name": { "translate": "mypack.facet.piety" },
  "description": { "translate": "mypack.facet.piety.description" },
  "range": { "min": 0, "max": 100 },
  "positive_label": { "translate": "mypack.facet.piety.pious" },
  "display_order": 80,
  "label_min_magnitude": 10,
  "label_min_evidence": 2,
  "opinion_weight_bp": 2000,
  "personality_overrides": {
    "odd": 4000,
    "friendly": 2500
  }
}
```

- **Range (`-100 … 100` containing `0`, not `0 … 0`):** Setting `min < 0` creates a **bipolar** facet and **requires** `"negative_label"`; `min >= 0` creates a **unipolar** facet and **forbids** `"negative_label"`.
- `opinion_weight_bp` and `personality_overrides` values must sit within `-20000 … 20000` (max `32` personality entries, keys normalized lowercase).

### 5. Recognition Tier Ladder *(0.6.0+)*

Path: `data/mypack/mcareputation/recognition_tiers/default.json`

```json
{
  "tiers": [
    {
      "id": "unknown",
      "threshold": 0,
      "name": { "translate": "mypack.recognition.unknown" },
      "description": { "translate": "mypack.recognition.unknown.desc" }
    },
    {
      "id": "well_known",
      "threshold": 40,
      "name": { "translate": "mypack.recognition.well_known" }
    },
    {
      "id": "legendary",
      "threshold": 250,
      "name": { "translate": "mypack.recognition.legendary" }
    }
  ]
}
```

- Lowest rung **must start at `0`**; highest threshold must not exceed `1000`; up to `32` rungs.

### 6. Incident Profile *(0.6.0+)*

Path: `data/mypack/mcareputation/incident_profiles/arson_profile.json`

```json
{
  "allowed_incidents": ["mypack:crime/arson"],
  "recognition": {
    "points": 12,
    "lifetime_ticks": 1344000,
    "resolution_mode": "recognition"
  },
  "facets": {
    "mcareputation:lawfulness": {
      "points": -10,
      "lifetime_ticks": 672000,
      "resolution_mode": "evaluative",
      "resolution_bp": {
        "apologized": 7500,
        "atoned": 2500,
        "forgiven": 0,
        "disproven": 0
      }
    }
  },
  "credit_class": "adverse",
  "major_evidence": true,
  "decay_step_ticks": 24000
}
```

- `credit_class`: `commendable`, `adverse`, `mixed`, or `neutral`. Only `commendable` may set `"credit_policy"`, and `commendable` cannot author negative facet points.
- `lifetime_ticks` (`24000 … 100000000`) must be a whole multiple of `decay_step_ticks` (`20 … 24000`, default `24000`).
- **Strict JSON & all-or-nothing profile reload:** The four 0.6.0 directories forbid duplicate JSON keys at any depth. If a profile/facet/policy fails validation after repair, no partial profile bundle publishes that reload (scalar standing incidents continue working).

### 7. Repeat-Credit Policy *(0.6.0+)*

Path: `data/mypack/mcareputation/credit_policies/escort_work.json`

```json
{
  "group": "mypack:escort_work",
  "window_ticks": 336000,
  "credit_schedule_bp": [10000, 5000, 2500, 0],
  "tail_bp": 0,
  "scope": "player_community",
  "subject_limit": {
    "role": "client",
    "credit_schedule_bp": [10000, 5000, 0],
    "tail_bp": 0
  }
}
```

- Schedule entries (`1–32`) and `tail_bp` (`0 … 10000`) must be **non-increasing**.
- `scope`: `"player_community"` or `"player_global"`.
- `subject_limit` imposes a second per-recipient ceiling (`min(group, subject)`). `beneficiary` also matches `rescued`/`cured`/villager `subject` roles, and `client` also matches `giver`/villager `subject`.
- **MCA: Corpses fallback profiles (`CompanionFallbackProfiles`, `0.6.5+`):** When `mcacorpses` incident definitions referencing `social_profile` are loaded without bundled profile JSONs, reload seeding registers conditional fallbacks:
  - `mcacorpses:corpse_looted`: Recognition `+4` (`1,344,000` ticks, `recognition`), facets (`672,000` ticks, `evaluative`) `mcareputation:lawfulness: -8` and `mcareputation:compassion: -4`, `credit_class: "adverse"`.
  - `mcacorpses:villager_revived`: Recognition `+10` (`1,344,000` ticks, `recognition`), facet (`672,000` ticks, `historical`) `mcareputation:compassion: +10`, `credit_class: "commendable"`, `credit_policy: "mcareputation:cure_service"`.

---

## Loot Conditions, Advancements & Companion Pack Hooks

### `mcareputation:standing` Loot Condition / Predicate

Works in loot tables, item modifiers, and `data/<ns>/predicates/*.json` (`data/<ns>/predicate/*.json` on `1.21.1`):

```json
{
  "condition": "mcareputation:standing",
  "community": "here",
  "player": "this",
  "min": 20,
  "max": 300,
  "min_tier": "friend",
  "max_tier": "revered",
  "has_title": "mcaquests:honored_of_village"
}
```

- `community`: `"here"` (nearest village to loot origin or entity) or `"<dimension>/<villageId>"`.
- `player`: `"this"` or `"killer"`.
- All filter fields (`min`, `max`, `min_tier`, `max_tier`, `has_title`) are optional and ANDed together.

### `mcareputation:tier_reached` Advancement Trigger

Path: `data/mypack/advancements/made_friend.json` *(on `1.21.1`, use `data/mypack/advancement/made_friend.json` and `"icon": { "id": "minecraft:emerald" }`)*

```json
{
  "display": {
    "title": { "translate": "mypack.adv.made_friend" },
    "description": { "translate": "mypack.adv.made_friend.desc" },
    "icon": { "item": "minecraft:emerald" },
    "frame": "goal",
    "show_toast": true
  },
  "criteria": {
    "reached_friend": {
      "trigger": "mcareputation:tier_reached",
      "conditions": {
        "tier": "friend",
        "upward_only": true,
        "player": [
          { "condition": "mcareputation:standing", "min_tier": "friend" }
        ]
      }
    }
  },
  "requirements": [["reached_friend"]]
}
```

- `tier`: optional string tier ID (omit to match any tier change).
- `community`: optional `"<dimension>/<villageId>"` (omit to match any village).
- `upward_only`: defaults to `true`; set `false` to detect downward drops too.

### MCA: Quests & MCA: Conversations Pack Hooks

In **MCA: Quests** quest/project/situation JSON:

```json
"reputation": {
  "complete": { "delta": 12, "incident": "mcareputation:quest_completed", "visibility": "village" },
  "fail": { "delta": -4 },
  "abandon": { "delta": -2, "visibility": "witnessed" }
}
```

And quest conditions/rewards (`mcareputation:has_incident`, `mcareputation:resolve_incident`, `mcareputation:record_incident`):

```json
{
  "type": "mcareputation:resolve_incident",
  "incident": "mcareputation:villager_assaulted",
  "resolution": "atoned"
}
```

In **MCA: Conversations** dialogue JSON (`conversations_reputation`, `conversations_reputation_incident`, `conversations_reputation_signal`, plus `conversations_say` template tokens `reputation_tier`, `reputation_score`, `reputation_village`, `reputation_recent_deed`, `reputation_title`):

```json
{
  "action": "conversations_reputation_signal",
  "incident": "mcareputation:public_apology",
  "decision": "standing.apology.public",
  "visibility": "witnessed"
}
```

---

## World Migration, Upgrading & Removal

- **Save formats:**
  - **Format `1 → 2` (0.5.0):** Synthesizes `APPLIED` receipts for retained deduped deeds and marks legacy `superseded_by` records terminal.
  - **Format `2 → 3` (0.6.0):** Creates unenriched stubs for built-in deeds and enriches `recognition`/`historical` channels over budgeted sweeps of `8` players at a time (`PARTIAL_LEGACY` coverage).
  - **Format `3 → 4` (0.6.1):** Adds the empty durable standing journal (`StandingOutbox`) without replaying old scores.
- **Future format safety:** Opening a save from a newer format latches the store **read-only** without deleting or overwriting anything. Always back up `<world>/data/mcareputation.dat` before upgrading.
- **Quarantine:** Malformed entries are held safely and written once per start to `<world>/mcareputation-quarantine.nbt`; inspect with `/mcareputation debug quarantine`.
- **Legacy MCA: Quests import:** Shared pre-Reputation village scores import once per eligible player into non-decaying baselines at login (or manually via `/mcareputation migrate run`).
- **Safe removal:** Removing MCA: Reputation leaves `<world>/data/mcareputation.dat` intact; MCA: Quests falls back to its mirrored v2 store, and MCA: Conversations treats standing terms as `0`.

---

## Developer Java API Summary

Sibling mods and third-party addons integrate through **`dev.otectus.mcareputation.api.McaReputationApi`** (built as a **compile-only** artifact via `./gradlew apiJar`, never shaded/bundled):

- **Versioning:** `getApiVersion()` is **`1`** on Forge 1.20.1, **`2`** on NeoForge 1.21.1, and **`3`** on Fabric 26.2. Probe `capabilities(server)` and `profileCapabilities(server)` for runtime feature flags (`ReputationCapabilities`).
- **Key contracts:** Writes are **server-thread only**; queries return immutable snapshots; methods never throw across integration boundaries; always supply deterministic **dedupe keys** on `ReputationRequest` / `IncidentDelivery` / `ProfiledDelivery`.
- **Events (server-side, immutable, post-commit):** `ReputationChangedEvent`, `ReputationTierChangedEvent`, `ReputationIncidentCreatedEvent`, `ReputationIncidentResolvedEvent`, `ReputationTitleGrantedEvent`, and `ReputationProfileChangedEvent` (Forge/NeoForge event bus; Fabric callback events on 26.2).
- **Extension seams:** `CoreIncidentAuthority` (claim core detection), `CoreIncidentExemptions` (`incident_exemptions_v1`), `ReputationMirror`, `LegacyImportProvider`, and the `StandingOutbox` journal API (`registerStandingConsumer`, `pollStandingChanges`, `ackStandingChanges`, `flushStandingChanges`, `standingBaselines`).

Full Java signatures and contracts live in the repository's root `API.md`.
