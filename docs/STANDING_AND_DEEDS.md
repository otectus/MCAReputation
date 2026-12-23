# Standing, Tiers, and Deeds

Public standing is **per player and per village** (`<dimension>/<villageId>`). Your reputation in one settlement never carries over to another, and different players on the same server each hold their own separate standing in the same town.

---

## Village Reputation Tiers

Standing scores default to a clamped range of **`-1000` to `+1000`** (`minimumScore` to `maximumScore`). The default ladder (`mcareputation:default`, aliased to `mcaquests:default`) defines nine tiers:

| Tier ID | Display Name | Min Score | Trust Bias | Respect Bias | Milestone Title | Description |
|---|---|---:|---:|---:|---|---|
| `infamous` | **Infamous** | `-300` | `-4` | `-8` | — | *"Your name is a warning here."* |
| `hated` | **Hated** | `-150` | `-3` | `-6` | — | *"Doors close when you approach."* |
| `distrusted` | **Distrusted** | `-75` | `-2` | `-4` | — | *"People watch their belongings around you."* |
| `wary` | **Wary** | `-25` | `-1` | `-2` | — | *"You are given room, and not the good kind."* |
| `stranger` | **Stranger** | `0` | `0` | `0` | — | *"Nobody here has an opinion of you yet."* |
| `acquaintance` | **Acquaintance** | `25` | `+1` | `+2` | — | *"A few faces brighten when you pass."* |
| `friend` | **Friend** | `75` | `+2` | `+4` | — | *"You are one of theirs now."* |
| `honored` | **Honored** | `150` | `+3` | `+6` | `mcaquests:honored_of_village` | *"Your help is spoken of when you are not there."* |
| `revered` | **Revered** | `300` | `+4` | `+8` | `mcaquests:revered_of_village` | *"Children here will grow up knowing your name."* |

### High-water milestones & titles

- **Current tier vs. high-water tier:** Your active tier rises and falls with your score. Every community record also tracks the highest tier you have ever reached there (**high-water mark**).
- **Toast notifications:** Reaching a new personal best tier in a village displays a milestone toast once. Dipping below a threshold and climbing back later does not re-toast.
- **Falling downward:** Slipping into a lower tier prints a subdued chat line (*"\<Village\> now thinks of you as \<Tier\>."*) rather than a toast, and can be hidden in client config (`showNegativeTierMessages`).
- **Titles are earned, not rented:** Reaching **Honored** (`150`) grants `mcaquests:honored_of_village` (*Honored*) and reaching **Revered** (`300`) grants `mcaquests:revered_of_village` (*Revered*) for that village. Titles remain permanently even if your standing later decays or falls. (Datapacks can mark custom titles `"revocable": true`, though neither shipped title uses it.)

### Kingdom & faction standing relationship

MCA: Reputation models **local village tiers** rather than global or kingdom-wide ranks. When **MCA: Kingdoms** (`mcakingdoms`, previously `ultima_kingdoms`) is installed on 1.20.1 Forge, MCA: Reputation maintains a durable **standing journal** (`StandingOutbox`) of every scored local change alongside `standingBaselines` and `deliverStandingEffect`. MCA: Kingdoms consumes that journal to synchronize local village standing into its own faction/kingdom standing layer without the two mods drifting apart or double-counting changes on restarts.

---

## How Standing Is Calculated

Every community score equals:

$$\text{Score} = \text{clamp}(\text{Baseline} + \sum \text{Active Incident Contributions},\ \text{minimumScore},\ \text{maximumScore})$$

- **Baseline:** A non-decaying starting or administrative balance (from `/mcareputation add|set`, legacy MCA: Quests imports, or pruned zero-weight incident bookkeeping).
- **Retained Incidents (up to 64 per village, 512 per player):** Each deed stores its original delta, current status, and monotonic decay clock.
- **Clamping last:** All intermediate sums use 64-bit integers and are clamped once at the end, so incident order never alters your score.
- **Live reconciliation:** Any live read (opening the screen, running `/mcareputation get`, quest checks, conversation biases, or loot conditions) reconciles decay first on the server thread so every system always agrees on the exact number.

---

## Automatic Core Deeds

MCA: Reputation watches a narrow, reliable set of physical events rather than farmable routine interactions.

| Incident ID | Trigger | Default Delta | Visibility | Decay Policy | Special Rules |
|---|---|---:|---|---|---|
| `villager_assaulted` | Harming an MCA villager (`>= 1.0` damage after armour) | `-8` | `witnessed` | 2/day after 2 days (`48,000` ticks) | Coalesced within `200` ticks (one deed per beating); **self-defense** (`0.25x` = `-2`) if the villager hit you within `100` ticks |
| `villager_killed` | Killing an MCA villager | `-40` | `witnessed` | None (permanent) | **Supersedes** a recent assault within `200` ticks so total is `-40`, not `-48`. Not pinned against pruning (`"pinned": false`); kept even if unwitnessed |
| `villager_rescued` | Killing a hostile mob targeting an MCA villager or having struck one within `100` ticks | `+6` | `witnessed` | 2/day after 2 days (`48,000` ticks) | Requires mob within witness radius of villager; coalesced per villager per `6,000`-tick bucket (`rescueCoalesceTicks`) |
| `villager_cured` | Curing a zombie villager into an MCA villager | `+15` | `witnessed` | None | Credited to `ConversionPlayer` if online when cure finishes; kept even unwitnessed; deduped once per `(player, villager)` |
| `raid_repelled` | Receiving **Hero of the Village** on raid victory | `+20` | `village` | 1/day after 14 days (`336,000` ticks) | Deduped per raid ID so effect refreshes do not double-credit |
| `player_killed_in_village` | Killing another player near a village (**off by default**) | `-12` | `witnessed` | 2/day after 2 days (`48,000` ticks) | Requires `enableCorePvpIncidents = true`; no self-defense reduction |

### Attribution rules

- **Direct hits, arrows, and thrown potions** attribute to the attacking player.
- **Fake-player automation filtering (`0.6.5+`):** `ReputationGameplayEvents` ignores `FakePlayer` automation actors across direct combat attribution, tamed-pet ownership attribution, login migration, and online decay reconciliation sweeps so mechanical killers or automated blocks never earn or lose civic standing.
- **Tamed animals** (`OwnableEntity`) attribute damage and kills to their owner when `attributeTamedDamage = true` (default).
- **Unattributable damage** (unrelated mobs, random explosions, environmental hazards) records nothing.
- **Authority handoff:** If **MCA: Crime** is installed and claims assault/killing via `CoreIncidentAuthority`, MCA: Reputation stands down on those hooks so Crime records the single canonical deed instead.

### What deliberately gives NO standing

Trading, handing out gifts, clicking dialogue repeatedly, marrying villagers, sleeping, placing blocks, and killing ambient mobs outside a villager rescue earn **zero standing**. Those actions belong to MCA Reborn's own hearts system or are trivially farmable.

---

## Shipped Narrative & Suite Incidents

Beyond the six automatic deeds, MCA: Reputation ships 13 built-in incident definitions used by MCA: Quests, MCA: Conversations, commands, and migration:

| Incident ID | Default Delta | Visibility | Decay | Purpose |
|---|---:|---|---|---|
| `quest_completed` | caller | `village` | None | Default completion deed for MCA: Quests |
| `quest_failed` | caller | `village` | None | Quest failure when authored by a quest |
| `quest_abandoned` | caller | `witnessed` | None | Quest abandonment when authored by a quest |
| `project_phase_completed` | caller | `village` | None | Per eligible contributor on a village project phase |
| `project_completed` | caller | `village` | None | Per participant on village project completion |
| `project_failed` | caller | `village` | None | Explicit negative project outcome |
| `situation_resolved` | caller | `village` | None | Recorded to the player who settled a village situation |
| `promise_made` | `0` | `private` | None | Private obligation; records memory between player and villager without moving score |
| `promise_kept` | `+8` | `witnessed` | None | Keeping a conversation promise; retained even unwitnessed |
| `promise_broken` | caller | `witnessed` | None | Breaking a promise; resolvable via amends |
| `public_apology` | `+1` | `witnessed` | 1/day after 1 day (`24,000` ticks) | Modest positive record from apologising in public; never erases the original offense |
| `restitution_completed` | `+4` | `village` | None | Paired with resolving an underlying offense during restitution quests |
| `legacy_balance` | `0` | `private` | None | Audit marker for imported legacy MCA: Quests standing |

---

## Witnesses, Rumour Spread, and Secrets

### How witnesses are chosen

When a `witnessed` deed occurs:

1. **Living victims always know:** In a survivable assault, rescue, or cure, the victim villager is automatically a witness even if no one else is around.
2. **Dead victims cannot testify:** In a villager killing (`villager_killed`), the dead victim is excluded. If no other living MCA villager sees the kill, the deed has **zero witnesses**.
3. **Radius & line of sight:** Living MCA villagers within `witnessRadius` (`24` blocks by default) with unobstructed line of sight (`requireWitnessLineOfSight = true`) are sorted deterministically by distance then UUID, and up to `maxWitnesses` (`32`) are stored.
4. **Unwitnessed outcomes:** If a `witnessed` deed has **0 witnesses**, it produces **0 standing change and no toast/action-bar feedback**. Depending on `retain_unwitnessed` (`true` for `villager_killed`, `villager_cured`, `promise_kept`, `promise_broken`), it may still sit quietly in internal world history as hidden memory with zero score penalty.

### How rumour spreads (`AwarenessResolver`)

Rather than simulating gossip ticks across chunks, each `(incidentId, villagerUuid, communityKey)` triple hashes deterministically into a delay between `minRumorDelayTicks` (`6,000` = 5 real minutes / quarter-day) and `maxRumorDelayTicks` (`48,000` = 40 real minutes / 2 in-game days):

- **Private (`private`):** Only the villager named as a subject knows (e.g., `promise_made`). Never spreads, and always carries `0` standing.
- **Witnessed (`witnessed`):**
  - Witnesses know **immediately** and keep that knowledge even if they move to another village.
  - Non-witness residents of that community learn once the incident's monotonic age passes their personal rumour delay.
  - Non-residents (villagers who moved away without witnessing it) never hear the hearsay.
- **Village (`village`):** Every current resident knows immediately.
- **Monotonicity:** Awareness uses a monotonic age counter rather than raw world time, so running `/time set` backward can never make a villager forget what they already learned.

---

## Amends, Supersession, Decay, and Pruning

### Amends & resolution progression

Offenses are never erased from history, but their remaining score penalty can be reduced according to each incident's `resolution` multipliers (applied to the original delta, truncated toward zero):

$$\text{active (1.0x)} \longrightarrow \text{apologized} \longrightarrow \text{atoned} \longrightarrow \text{forgiven} \longrightarrow \text{disproven (0.0x)}$$

- **Shipped multipliers:**
  - `villager_assaulted` & `player_killed_in_village` & `promise_broken`: `apologized = 0.75`, `atoned = 0.25`, `forgiven = 0.0`, `disproven = 0.0`
  - `villager_killed`: `apologized = 1.0` (an apology softens nothing for murder), `atoned = 0.5`, `forgiven = 0.0`, `disproven = 0.0`
- **Monotonic progression:** Only a strictly stronger resolution status takes effect; repeating the same or a weaker step does nothing. `disproven` is terminal and zeroes all remaining penalty.

### Supersession

When a villager assault escalates into a killing within `assaultCoalesceTicks` (`200` ticks), `villager_killed` **supersedes** the preceding `villager_assaulted` record inside one atomic transaction:

- The assault record stays in chronological storage with `superseded = true` and `0` weight.
- It cannot be resolved, apologized for, or gossiped about separately.
- Only the killing carries the `-40` weight, preventing `-8 + -40 = -48` double-counting.

### Decay & capacity pruning

- **Linear decay:** Incidents with `linear_to_zero` wait `delay_ticks`, then step toward zero by `amount_per_day` per complete `24,000`-tick day until reaching `0`.
- **Freezing decay:** Setting `enableScoreDecay = false`, `enableReputation = false`, or running `/mcareputation community <c> decay off` freezes decay clocks without erasing history.
- **Safe pruning (`64` per village / `512` per player):** Only zero-weight, non-pinned, non-protected incidents are ever evicted (expired → resolved → unremarkable → oldest). Records holding live profile evidence, pinned deeds, or active negative deeds inside `receiptRetentionTicks` are **never evicted**; if all 64 slots are protected, new deeds are refused with `CAPACITY` rather than silently deleting active history.
