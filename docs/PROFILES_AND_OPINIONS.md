# Public Profiles, Social Facets, and Villager Opinions

*Public profiles were introduced in **0.6.0** (available on **1.20.1 Forge** and **1.21.1 NeoForge**; not yet in the 0.5.0 Fabric 26.2 port).*

Standing answers **how welcome you are** in a village. Your **public profile** answers **how well known you are** and **what you are known for**, while **per-villager opinion** filters everything through what one individual villager has witnessed, experienced, or heard.

---

## Recognition: How Widely You Are Known

Recognition lives on its own non-negative **`0` to `1000`** scale per village. It never converts to or from standing: two opposing deeds that cancel each other's standing score (such as an assault and a rescue) both increase your recognition, and infamy never makes you *less* known.

| Tier ID | Display Name | Threshold | Description |
|---|---|---:|---|
| `unknown` | **Unknown** | `0` | *"Nobody here would know your face."* |
| `noticed` | **Noticed** | `5` | *"A few people have seen you about."* |
| `recognized` | **Recognized** | `15` | *"People know you on sight, and roughly why."* |
| `well_known` | **Well known** | `40` | *"Your name comes up in conversations you are not in."* |
| `renowned` | **Renowned** | `90` | *"Strangers arrive already having heard of you."* |
| `famous` | **Famous** | `180` | *"What you have done here is told as a story."* |

Each shipped profile contribution to recognition lasts **`1,344,000` ticks** (56 in-game days) in `recognition` resolution mode — apologising or atoning for a deed never erases the fact that people know you were involved.

---

## Social Facets: What You Are Known For

Seven social facets ship by default. Each tracks supporting and opposing deeds frozen at acceptance time:

| Facet ID | Name | Range | Type | Positive Label | Negative Label | Default Opinion Weight |
|---|---|---|---|---|---|---:|
| `reliability` | **Reliability** | `-100 … 100` | Bipolar | *Dependable* | *Unreliable* | `+5000 bp` (`+0.50`) |
| `bravery` | **Bravery** | `0 … 100` | Unipolar | *Brave* | — | `+3000 bp` (`+0.30`) |
| `compassion` | **Compassion** | `-100 … 100` | Bipolar | *Kind* | *Cruel* | `+6000 bp` (`+0.60`) |
| `lawfulness` | **Lawfulness** | `-100 … 100` | Bipolar | *Law-abiding* | *Lawless* | `+4000 bp` (`+0.40`) |
| `generosity` | **Generosity** | `0 … 100` | Unipolar | *Generous* | — | `+3000 bp` (`+0.30`) |
| `mercy` | **Mercy** | `0 … 100` | Unipolar | *Merciful* | — | `+2000 bp` (`+0.20`) |
| `violence` | **Violence** | `0 … 100` | Unipolar | *Violent* | — | `-6000 bp` (`-0.60`) |

### Unipolar vs. bipolar rules

- **Bipolar facets (`min < 0`):** Zero reflects a true balance of positive and negative deeds (*"known both ways"*).
- **Unipolar facets (`min = 0`):** Absence of evidence never implies the opposite trait. Unproven bravery is never "cowardice", and zero observed violence is never labelled "innocence".
- **When a label appears:** By default, a facet becomes label-eligible once its magnitude reaches **`10`** (`label_min_magnitude`) and it has at least **`2` credited deeds** (`label_min_evidence`) — or **`1` `major_evidence` deed** (such as killing a villager or repelling a raid).
- **Dominant traits & Details:** The header shows up to **3 dominant traits** (`Known for: ...`). Clicking **Details** expands up to **8 traits**, always printing explicit direction words (*in your favour*, *against you*, *evenly balanced*) and evidence counts (`X for, Y against`) rather than relying on colour alone.

### Shipped incident profiles

| Profile ID | Attached To | Recognition | Facets (672,000 ticks / 28 days) | Credit Policy |
|---|---|---:|---|---|
| `assaulted_villager` | `villager_assaulted` | `+4` | `violence +8` (historical), `compassion -4` (evaluative) | Adverse (no discount) |
| `killed_villager` | `villager_killed` | `+18` | `violence +20` (historical), `compassion -12` (evaluative) | Adverse (no discount), `major_evidence` |
| `rescued_villager` | `villager_rescued` | `+6` | `bravery +8`, `compassion +5` (historical) | `rescue_service` |
| `cured_villager` | `villager_cured` | `+10` | `compassion +10` (historical) | `cure_service` |
| `repelled_raid` | `raid_repelled` | `+14` | `bravery +12`, `reliability +4` (historical) | `raid_defense`, `major_evidence` |
| `kept_commitment` | `promise_kept` | `+3` | `reliability +4` (historical) | `commission_work` |
| `broken_commitment` | `promise_broken` | `+3` | `reliability -6` (evaluative) | Adverse (no discount) |
| `donation_project` | Selectable on projects (`deliverProfiled`) | `+5` | `generosity +6` (historical) | `donation_project` |
| `spared_outcome` | Selectable on situations (`deliverProfiled`) | `+4` | `mercy +6` (historical) | `mercy_sparing` |

- **Channel resolution modes:**
  - `recognition` & `historical`: unaffected by apologies/atonement (the act itself still happened; only disproof zeros it).
  - `evaluative`: settles using frozen basis-point multipliers (`apologized = 75%`, `atoned = 25%`, `forgiven = 0%`, `disproven = 0%`).
- **Frozen evidence:** Exact point values, lifetimes, and repeat-credit decisions are frozen onto the deed when accepted, so datapack edits only shape future deeds.

---

## Anti-Grind Repeat Credit Schedules

Repeatedly farming positive deeds earns progressively less profile credit inside a **`336,000`-tick** (14 in-game day) community window. Negative/adverse deeds are **never discounted**.

| Policy ID | Group Occurrence Schedule (%) | Per-Beneficiary / Subject Limit (%) |
|---|---|---|
| `rescue_service` | `100, 100, 50, 25, 0` | `beneficiary`: `100, 50, 0` |
| `cure_service` | `100, 100, 50, 0` | `beneficiary`: `100, 0` |
| `raid_defense` | `100, 50, 25, 0` | — |
| `donation_project` | `100, 50, 0` | — |
| `mercy_sparing` | `100, 50, 0` | `beneficiary`: `100, 0` |
| `commission_work` | `100, 100, 75, 50, 25, 0` | `client`: `100, 50, 25, 0` |

Both ceilings apply (`min(group %, subject %)`), and the tail is `0%`, meaning rescuing the same villager repeatedly stops yielding profile points until the 14-day window rolls over. Since `0.6.5`, subject matching resolves role-family synonyms automatically: `beneficiary` matches `rescued`, `cured`, or a villager `subject`, and `client` matches `giver` or a villager `subject`.

---

## Per-Villager Opinion, Social & Family Modifiers

Individual villagers do **not** have a separate saved reputation number. Instead, `OpinionResolver` computes a villager's personal opinion **on demand** strictly from the deeds that villager personally knows about.

### 1. Knowledge & relationship weighting

Each known incident contributes its current value scaled by how the villager came to know it:

| Knowledge Basis | Default Weight | Applies To |
|---|---|---|
| **Involved** (`INVOLVED`) | **`150%`** (`opinionInvolvedPercent`) | Deeds where this villager was a named subject (e.g., you attacked, rescued, cured, or kept a promise to *them*) |
| **Witnessed** (`WITNESSED`) | **`100%`** | Deeds this villager saw in person |
| **Hearsay** (`HEARSAY`) | **`50%`** (`opinionHearsayPercent`) | Deeds learned through village rumour, plus the community's non-deed `baseline` for current residents |
| **None** (`NONE`) | — | Villager knows zero deeds and there is no resident baseline; opinion is `0` (*"\<Villager\> has never heard of you."*) |

Non-residents who move away keep memories of deeds they were **involved in** or **witnessed**, but stop carrying the old village's baseline or hearing new rumours.

### 2. MCA personality & facet interpretation

When `enableFacetOpinion = true` (default), a villager interprets the **facets they personally know you for** (filtered *before* aggregation so a personality can never leak unlearned deeds!):

- **Personality overrides:** MCA: Reputation reads the villager's live MCA personality (e.g., `odd`, `upbeat`, `friendly`, normalized to lowercase without namespace). Datapacks can define `personality_overrides` on any facet (within `±20000 bp`) to make certain villager temperaments care more or less about traits like `violence`, `mercy`, or `generosity`.
- **Neutral fallback:** If a villager is unloaded or their MCA personality cannot be resolved, MCA: Reputation uses the facet's neutral default `opinion_weight_bp` and reports `TraitBasis.NEUTRAL_DEFAULT` rather than guessing.
- **Operator cap (`maxFacetOpinionAdjustment`):** The combined facet adjustment is clamped to **`±25`** opinion points by default (`0` disables the adjustment while preserving diagnostic reporting).
- **Check bias ceiling (`±8`):** When MCA: Conversations runs a **trust** or **respect** check, the villager's final facet-adjusted opinion selects a tier rung whose `trust_bias` (`±4` shipped) or `respect_bias` (`±8` shipped) provides a single bounded modifier clamped to `±8` (never enough to override a 15-point conversation tier margin alone).

### 3. MCA Family Tree, Age, Hearts & Townstead Rebirth

MCA: Reputation keeps clear boundaries around MCA Reborn's family and relationship systems:

- **MCA Hearts & Marriage:** Personal hearts, warmth, attraction, familiarity, and marriage belong to MCA Reborn. Being married to or related to a villager does **not** grant automatic village standing bonuses, and public standing never overwrites MCA hearts.
- **MCA Family Tree lookup:** MCA: Reputation reads MCA's `FamilyTree` (`FamilyTreeNode.getName`) solely to resolve the display name of an unloaded or deceased villager subject so historical deeds stay readable.
- **MCA Age Gate:** MCA: Reputation exposes a villager's MCA age stage (`baby`, `toddler`, `child`, `teen`, `adult`) so companion mods like MCA: Conversations do not let babies or toddlers deliver adult civic reputation assessments.
- **Villager Professions:** Resolved and reported in API snapshots (`minecraft:farmer`, `mca:guard`, etc.), though shipped facets weight personality rather than profession.
- **Townstead Rebirth:** Starting a new Townstead life clears MCA hearts and Townstead's own deed ledger, while **preserving your MCA: Reputation account history and standing** (because standing is keyed by player UUID and Townstead 0.8.x publishes no rebirth lifecycle event).

---

## Legacy History & Partial Coverage

When an existing `0.5.x` world upgrades to format `3+`, pre-existing built-in deeds (`villager_assaulted`, `villager_killed`, `villager_rescued`, `villager_cured`, `raid_repelled`, `promise_kept`, `promise_broken`) are enriched in budgeted background passes (`8` players per sweep) using their `recognition` and `historical` channels only. Because pre-0.6.0 saves never tracked evaluative culpability or older custom deeds, those worlds report `PARTIAL_LEGACY` coverage (*"Recognition history is incomplete..."*) instead of falsely claiming *"Nobody knows you here."*
