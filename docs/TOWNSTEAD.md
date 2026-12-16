# Townstead and MCA: Reputation

How this mod and Townstead work together as of this release, against the **released Townstead 0.8.x**
line (verified against `0.8.0`, tag `0.8.0`, commit `c0c1634c498c0cba192bd1391d1141880c8223fb`, and compatible with `0.8.1`).
Townstead is third-party and read-only for this project: everything below that Townstead would have to
change is listed as an upstream request, never worked around with private fields, mixins or reflection
into Townstead internals.

The tested companion matrix and loader port differences are summarized in [Compatibility & Ports](COMPATIBILITY.md).

**On NeoForge 1.21.1 specifically:** Townstead 0.8.0 was published for Forge 1.20.1 (`2026-11-01`), and the MCA build it pins for NeoForge (`7.7.37`) is not published yet, so live runtime behavior has only been executed against Forge 1.20.1. The NeoForge 1.21.1 branch carries the same adapter compiled against Townstead's public `api.v1` contract; against published NeoForge Townstead `0.7.6` (no `api.v1`), the adapter cleanly reports unsupported and Townstead files no deeds. Everything below describes what applies once a NeoForge Townstead `0.8.x` jar is installed.

## What works with an unmodified Townstead 0.8.x

| Feature | Behaviour |
|---|---|
| Townstead's three deeds | Townstead files them itself (`townstead:deeds`) through `McaReputationApi.record`: a building established (+6), a building upgraded to a higher tier (+4), a village spirit tier reached (+10). They take this mod's canonical path, with its dedupe receipts, decay and gossip. Values and ids are Townstead's and unchanged. |
| `enableTownsteadIntegration` | Server config, `[integration]`, default `true`. Off refuses every write and resolution attributed to the `townstead` namespace as `DISABLED`. Nothing is queued here, so turning it back on pays nothing out for the time it was off; standing already earned is kept. No other companion's switch is affected. |
| Readable deed lines | Townstead's own text expects the player and building in slots this mod fills with deed subjects, and Townstead files no subjects, so its lines read " raised a  for the village". This mod renders the three deeds from the context Townstead stores instead: "Helped establish the village's Bakery", "Helped improve the village's Butchery", "Helped the village grow into its next stage (Nautical)". See "Deed presentation" below. |
| Localised building names in gossip | Townstead's gossip names the building by its raw type id; under Townstead's own phrase the `building` argument is now the building's translated label. |
| Capability report | At each server start one INFO line says what the installed Townstead's public `api.v1` offers: village queries, events, world settings, Chronicles, politics, and the dialogue entry (never available against 0.8.x), each with a reason when it is not usable. |
| `/mcareputation debug townstead` | Operator diagnostic (permission 2). See "Reading the diagnostic" below. |

Older Townstead still launches inside the family's range. 0.7.x has no `api.v1` and no bridge to this mod
(it files no deeds here); the adapter reports it as unsupported and stays inactive.

## Who owns what

| Responsibility | Owner |
|---|---|
| Public standing, recognition, facets, incidents, witnesses, decay, titles | This mod, through its canonical acceptance and reconciliation paths. |
| Building and spirit state, careers, needs, social simulation, politics, lives | Townstead. |
| The three Townstead deeds | Townstead's own producer. This mod registers **no** second producer for them, and will not until Townstead offers an explicit hand-over. |
| Villager assault and killing | The effective core authority (this mod, or MCA: Crime when it claims them), with per-incident exemptions. Townstead's capture exemption is its own registration. |
| Chronicle stories about Reputation incidents | Townstead's own bridge. This mod adds no projection. |
| Townstead political standing | Townstead. See "Political standing" below. |
| The Standing screen and its packets | This mod. Townstead's dialogue screen and its lifetime are Townstead's. |

Three things stay separate in player-facing text: **standing** is how welcome a player is, **recognition**
is how widely they are known, and **Townstead political standing** is Townstead's own composite. None of
them is MCA hearts or Townstead spirit.

## Switches, and where they live

| Behaviour | Switch |
|---|---|
| Accepting Townstead-attributed writes here | `enableTownsteadIntegration` (this mod) |
| Townstead's own deed listener, its deed points, its Chronicles, its political formula | Townstead's config and Switchboard. This mod's switch cannot turn Townstead's listener off; with it off, Townstead still submits and is refused. |
| Profiles for any deed | `[profiles]` in this mod's config |

## Deed presentation

The rule applies only while all of these hold, so it retires itself as soon as anything changes upstream:

- the deed is `townstead:building_raised`, `townstead:building_upgraded` or `townstead:spirit_tier_reached`;
- the loaded definition still carries Townstead 0.8.x's own display key, with no arguments of its own;
- the deed has no subjects (once Townstead supplies them its own text is correct again).

The stored record keeps the canonical building type id (`context.building`). The label is a
`buildingType.<id>` translation resolved on each reader's client, falling back to a name built from the id
("Butcher Shop" for `compat/butchery/butcher_shop_l2`) when a datapack has removed or renamed the type.
Nothing localised is written into a record. A pack author who wants different text overrides the
definition at the same path with any other `display`; the rule then steps aside (see [Pack Authors & API](PACK_AUTHORS.md)).

The sentences claim help, not authorship, on purpose: Townstead credits a building to whoever reported
it, which is not proof of who built it.

## Reading the diagnostic

`/mcareputation debug townstead` prints, in order:

1. the loader, this mod's version and its API generation (`1` on Forge 1.20.1, `2` on NeoForge 1.21.1);
2. Townstead's version, the binding state (`ABSENT`, `UNSUPPORTED`, `FAILED`, `BOUND`) and its `api.v1`
   version and revision, with the reason when not bound;
3. ownership and the switches in effect;
4. each capability, usable or not, with its reason, and Townstead's systems as this world has them;
5. the deeds Townstead sent this session by outcome: applied, accepted with no public incident, duplicate,
   suppressed by the switch, disabled (mod off or read-only store), capacity, invalid, and failed. A
   contained failure (`REFUSED_INVALID` with `Reason.ERROR` and no stored receipt) is counted as failed,
   not invalid: it is not a verdict on the deed. The last accepted and last refused deed follow;
6. the producer queue: Townstead 0.8.x submits each deed once and keeps none, so pending and
   quarantined deeds cannot be counted, and the receipt horizon this mod answers replays within;
7. Townstead's own building, spirit and settings events this world, compared with deeds accepted.
   Townstead credits a change only to the player who reported it, so more changes than deeds is normal;
8. the village under the executor (exact dimension and id, never the nearest) and a bounded sample of
   known communities that are Townstead villages;
9. the current political and rebirth policy.

Counts are per world and in memory only; they start again at every server start.

## Political standing

Unchanged, and Townstead's: a player's Townstead political standing in a settlement is

`hearts / 10 + Townstead deed points + MCA: Reputation standing / 10`, both divisions integer division.

- The Reputation term is read through `McaReputationApi.getScore`, which brings decay up to date first,
  so the number agrees with the Standing screen.
- The same reported building can count twice: once as Townstead deed points (3 / 2 / 5) and once through
  the +6 / +4 / +10 it adds to standing. That overlap is Townstead's current formula, kept as the
  migration default so no existing player loses political eligibility.
- Townstead 0.8.x reads a missing Reputation record as 0, so an unavailable provider and a real zero look
  the same there.
- Nothing flows back: this mod never mirrors the political total into standing, never converts it to
  hearts, and files no deed when it changes. Faction membership moves no local standing. Political
  permission is Townstead's (`politics().mayAct`); high standing grants none.

A selectable mode that drops Townstead's own deed points while Reputation is the public-standing authority
is an upstream request (below).

## Rebirth

**Account history is preserved.** A player who starts a new Townstead life keeps their MCA: Reputation
history and standing, because this mod keys standing by player UUID and Townstead 0.8.x's public API has no
rebirth event: Townstead's own rebirth clears its deed ledger and MCA hearts, not this mod's records.
Life-scoped standing is unavailable until Townstead publishes an authoritative rebirth lifecycle event. It
will not be imitated with `/mcareputation set 0`, a balancing incident, NBT deletion or a fresh UUID; each
of those leaves evidence behind or breaks receipts. Ordinary death, login, respawn and name changes never
reset anything.

## No Standing entry in Townstead's dialogue

Townstead's dialogue screen is not MCA's `InteractScreen`, so the Standing button never appeared on it,
and this release deliberately adds none. Against the released screen a button is not safe:

- replacing the screen runs its `removed()` handler, which either reopens the dialogue while text is still
  playing (racing the Standing screen) or half-closes the conversation: the camera snaps back and the
  dialogue state is reported closed, but MCA's own interaction-close request is never sent;
- while text is playing, any left click is taken as "skip", so a button would not receive it.

`api.v1` 0.8.x offers no dialogue action or speaker hook to do this properly. Use the Open Standing key
(after closing the dialogue) or `/mcareputation get here`.

## Not available yet, and why

These need Townstead to add a public contract first. They are requests to Townstead, not features of
this release, and nothing here guesses at them.

| Needed from Townstead | Why |
|---|---|
| An attributed contribution event or delivery queue: operation id, occurrence time, community, kind, reporter kept apart from contributor shares, beneficiaries, committed evidence | Building, aid, donation, training and commission events carry no reliable actor today; reporting a building is not building it. Repeat rules across rescans, ID churn, downgrade/re-upgrade and spirit reclassification also belong to that producer. |
| Producer recovery: keep pending work before acknowledging, replay the same identity within the receipt horizon, quarantine anything older than `receiptFloor` | Townstead 0.8.x submits once and logs the answer; a transient refusal loses the deed. |
| Bridge ownership and status, with a disable handle | So an enhanced bridge can coexist with the current one without two producers. |
| Structured Chronicle import (stable identity and revision, references, original community and time, explicit witnesses and visibility, idempotent result) and an imported-story eligibility hook | Townstead's `emit` re-derives place, time and witnesses from live actors, which can move a remote or private incident into the player's current village. |
| A rebirth lifecycle event | For optional life-scoped standing. |
| A political contribution policy | To choose whether Townstead's own deed points count while Reputation is the public authority. |
| A dialogue action and speaker hook | For a Standing entry in the dialogue screen. |
| Authored `social_profile` on the three deed definitions | They declare none, so these deeds carry no profile evidence. This release ships no compatibility datapack to add one: the deeds are credited by report, not verified authorship, and frozen profile evidence would carry that guess permanently. |

What this mod already offers for that work: keyed delivery with receipts, `findReceipt` and
`receiptFloor`; `deliverProfiled` for selecting among authored profiles; speaker-aware selection with a
`SpeakerContext` built from a villager UUID, so unloaded villagers can be asked about; `villagerKnows`;
`ReputationIncidentCreatedEvent` carrying the full incident view (id, occurrence time, visibility,
witnesses, subjects); resolution events with old and new status; tier events with `upward()`,
`downward()` and `firstTime()`; title events with their scope and community.
