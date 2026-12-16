# MCA: Reputation

> Your deeds become stories, and those stories shape how the village treats you.

An add-on for [Minecraft Comes Alive: Reborn](https://modrinth.com/mod/minecraft-comes-alive-reborn) that
gives every MCA village a memory. Help people and word gets around. Hurt someone where others can see,
and word gets around about that too.

- **Minecraft** 1.21.1 · **NeoForge** 21.1.249+ · **Java** 21
- **Requires** MCA Reborn 7.7.x (built and verified against `7.7.36-beta.3+1.21.1`)
- **Optional companions** MCA: Quests, MCA: Conversations, MCA: Crime, MCA: Kingdoms, MCA: Mob Compatibility, MCA: Corpses, Townstead 0.8.x, Runic Skills
- **Licence** GPL-3.0-only

---

## What it does

MCA already models how one villager feels about you — that is what hearts are. This mod models
something different: what a **village** thinks of you, and *why*.

- **Standing.** A number and a named tier, from Infamous through Stranger to Revered, kept **per player
  and per village**. Your reputation in one settlement says nothing about the next one. Your *current*
  tier moves with your score and can fall as old deeds decay, but the highest tier you ever reached with a
  village — its high-water milestone — and any titles you earned along the way do not: a title records
  something you did, not where you stand today. A datapack can mark a title `revocable` so it is lost if
  standing falls back below it, but no shipped title is.
- **Deeds.** Standing is not a bare number; it is explained by a ledger of the things you actually did.
  The screen shows what the village remembers and how much each thing still counts for.
- **Witnesses.** Villagers only know what they saw, or what they have since heard. A crime with nobody
  watching does not change your standing — though the world remembers it happened.
- **Rumour.** News spreads through a village gradually, at a different pace for each resident, without
  a single tick of background processing.
- **Amends.** A deed can be apologised for, atoned for, or forgiven. The penalty softens; the record
  stays. That is the point.
- **A public profile.** Standing says how much a village likes you. A profile says what it knows you
  **for** — brave, generous, violent — and **how widely** you are known there, on a separate ladder
  from unknown up to famous. The two are independent on purpose: you can be famous for the wrong
  things, or quietly well-regarded and recognised by nobody. What a village is able to say about you
  fades on its own authored clocks, not standing's, so a deed can stop counting against your score
  long before it stops being what you are known for.
- **Repeated services are worth less.** The third rescue in a fortnight earns a fraction of the
  first, per village and per beneficiary. Wrongdoing is never discounted: a second assault costs
  exactly what the first one did.

## What it deliberately does not do

No hearts replacement. No per-villager *stored* reputation (villagers have personal opinions derived
from what they witnessed or heard, never a separate score). No guards, fines, exile, or bounties. No
trade-price rewriting. No global fame — a profile is per village, and "how widely known" means within
that village. No AI text generation, no telemetry, no network calls. Routine trading, gifts, and
repeated conversation clicks earn nothing at all — those are farmable, and they belong to systems
that already own them.

## Installing

Drop the jar in `mods/` alongside MCA Reborn. That is the whole installation; the mod works standalone.

**Architectury is not required by this mod.** MCA 7.6 pulls it in itself and MCA 7.7 dropped it; this
mod contains no Architectury reference, so a 7.7 user who has removed it is not blocked.

## With the rest of the suite

Each add-on works alone, and any combination works. Installing more of them closes the loop:

| Installed | What you get |
|---|---|
| **Reputation** alone | Standing, the deeds ledger, witnesses and rumour, the Standing screen, commands, datapacks |
| **+ MCA: Quests** | Quests, projects, and situations move standing per participant; the Journal shows the same numbers; restitution quests can resolve a deed |
| **+ MCA: Conversations** | Villagers factor standing into trust and respect checks, and tell each other about your deeds in their own voice |
| **+ MCA: Crime** | Can register as a core-incident authority for villager assault and killing through `McaReputationApi.registerCoreIncidentAuthority` while `enableCrimeIntegration` is on; which kinds it actually claims depends on the Crime version installed and the `coreAuthorityUndeclaredKinds` setting |
| **+ MCA: Kingdoms / Mob Compatibility / Corpses / Runic Skills** | Faction standing sync (`mcakingdoms`), hostile raider proxy exclusion (`mcamobcompat_hostile`) & guard/recruit rescue attribution (`mcamobcompat:proxy`), corpse loot / villager revival deeds (`mcacorpses`, gated by `enableCorpsesIntegration`), and skill XP / standing progression hooks (`runicskills`) |
| **All of the above** | A promise in conversation becomes a quest, the quest becomes a public deed, the deed becomes a story, and the story unlocks the next piece of work |
| **+ Townstead 0.8.x** (third-party) | Townstead files its own deeds here — a building established, a building upgraded, a village spirit milestone — and tells this mod's incidents in its Chronicles. This mod renders those deeds as readable lines, gates them with `enableTownsteadIntegration`, and reports what Townstead's public API offers in `/mcareputation debug townstead`. Townstead 0.8.x has no published NeoForge build yet; see [docs/TOWNSTEAD.md](docs/TOWNSTEAD.md) |

Quests, Conversations and Crime each ship their own optional bridge. Nothing here depends on any of them
at compile time, and removing any one of them leaves the others working. Townstead is reached only through
its public `api.v1`, by an adapter that loads only when Townstead is installed.

## Seeing your standing

- A **Standing** button appears on MCA's villager interaction screen.
- An **Open Standing** keybind is registered, **unbound by default** — bind it in Controls if you want it.
- With MCA: Quests installed, the Journal links to the same screen.
- With MCA: Conversations installed, you can simply ask a villager what people think of you.
- **Optional:** A scoreboard objective showing your standing with the current village, and a tab-list
  suffix showing your tier. Both are off by default; enable them in the server config and set the
  scoreboard display slot with vanilla's `/scoreboard objectives setdisplay` if you want them visible.
  The objective is only ever adopted or removed if this mod is the one that created it — an objective an
  operator set up by hand is never touched.

The screen itself lists every village you have standing with, paging through them 64 at a time if you
have more than that many, with the true count shown alongside the page. Each remembered deed carries a
visibility note — known only to those it involved, seen by whoever witnessed it, or known to the whole
village — and, once a deed has decayed, softened, or been absorbed by a later one, shows both what it was
originally worth and what it counts for now.

Above the ledger, two compact lines say how well known you are in that village and what for. A
**Details** button expands a list of the traits behind it with how many deeds support and oppose each
one — collapsed every time you open the screen, and expanding it asks the server for nothing, because
the details arrived with the standing. When the screen is opened from a villager, it also says what
*that villager* knows you for, filtered by what they have actually seen or heard: a resident who has
not heard yet says so rather than reciting the village's view. If a village's memory of you is
incomplete — because the world predates this feature — the screen says so, and never as "nobody here
knows you". Each of those lines has a client-side switch, and none of them reaches the server.

## Automatic deeds and who detects them

Six things are detected without being asked: harming an MCA villager, killing one, saving one from the
threat killing them, curing a zombified one, being present for a village's raid victory, and killing
another player in a village (off by default). Left alone, this mod detects and files every one of them
itself.

A companion such as MCA: Crime can claim one or more of these kinds through
`McaReputationApi.registerCoreIncidentAuthority`, and this mod's own detector stands down for exactly the
kinds claimed — the claimant files the same incident type, so the ledger, decay, gossip and witnesses
behave exactly as if this mod had detected it. A companion that declares which kinds it detects is
honoured for those; one that claims detection without declaring anything falls under the
`coreAuthorityUndeclaredKinds` server config, which by default honours only villager assault and killing
(the two kinds every such companion could have detected before per-kind declaration existed).
`/mcareputation debug authorities` shows exactly who is claiming what, and why an unavailable claim isn't
being honoured.

A companion can also ask `McaReputationApi.capabilities(server)` — or
`McaReputationApi.profileCapabilities(server)` for the profile half, which additionally reports whether
profile content is currently published and how complete the world's history is — for a snapshot of
what this build supports — its API version, whether decay and per-villager opinion are enabled, which optional operations
exist as a set of feature strings, which kinds this mod is still detecting itself, and who claims the
rest — instead of inferring feature support from a version number alone.

## Commands

`/mcareputation` (alias `/mcarep`). Looking at your own standing needs no permission; changing anything
needs permission level 2, and every change is written to the server log with who did it and why.

```
/mcareputation get [community|here]          your standing here
/mcareputation list [player]                 every village you have standing with
/mcareputation history [player] [community] [limit]
/mcareputation add|set <player> <amount> [community] [reason]
/mcareputation incident add|list|resolve|pin …
/mcareputation title grant|revoke|list …
/mcareputation tiers [ladder]                the loaded tier ladder
/mcareputation validate                      check every loaded datapack definition
/mcareputation migrate status|run …          legacy MCA: Quests standing import
/mcareputation export [player]               export standing data as JSON
/mcareputation top <community> [limit]       the top players in a village
/mcareputation community <community> decay   enable, disable, or check decay immunity
/mcareputation debug community|witnesses|integrations|authorities|standing [<player>] [<community>]
/mcareputation debug receipts <player> [community]     delivery receipts recorded for a player
/mcareputation debug supersede <player> <community>    every incident folded into another, and by what
/mcareputation debug quarantine                        malformed save entries and read-only status
/mcareputation debug townstead                         what Townstead offers, what it sent, and how each write was answered
/mcareputation debug profile <player> <community>      the stored profile, its evidence and origins
/mcareputation debug credit <player> <community>       repeat-credit windows, peeked not consumed
/mcareputation debug profileincident <player> <community> <incident>
/mcareputation debug profilemigration [run <budget>]   legacy enrichment coverage and progress
```

`debug profile` is an inspecting read: running it does not age the evidence it prints. `debug credit`
peeks at an allowance without consuming it. `debug profilemigration` reports by default and only
mutates with an explicit `run <budget>`.

Communities are written `<dimension>/<villageId>`, e.g. `minecraft:overworld/3`, or the literal `here`.
A bare village id is deliberately not accepted: MCA numbers villages per dimension, so an unqualified
id is ambiguous.

## Configuration

`config/mcareputation-common.toml` (server-authoritative) and `config/mcareputation-client.toml`
(presentation only). Every option, its default, its range, and what switching it off actually does is
in **[CONFIG.md](CONFIG.md)**.

Turning a subsystem off changes behaviour only. Nothing in this mod deletes a saved record.

## For pack authors

Incident types, tier ladders, and titles are all datapack-driven:

```
data/<namespace>/mcareputation/incidents/**/*.json
data/<namespace>/mcareputation/reputation_tiers/**/*.json
data/<namespace>/mcareputation/titles/**/*.json
```

Existing `mcaquests/reputation_tiers` and `mcaquests/titles` paths keep working. You can also gate
loot and advancement criteria on standing using the `mcareputation:standing` loot condition and the
`mcareputation:tier_reached` advancement trigger. Full schemas and worked examples are in
**[DATAPACK.md](DATAPACK.md)**.

## For mod authors

A stable, server-authoritative Java API plus five NeoForge events. See **[API.md](API.md)**.
The API generation is `2`. Add-ons built against the Forge 1.20.1 artifact or the first NeoForge port
must be recompiled: the public event types now extend NeoForge's Event class instead of Forge's,
which breaks their event bus imports and linkage.

## Upgrading an existing world

If you already play with MCA: Quests, your village reputation carries over — once, per player, as a
starting balance rather than as invented history. The policy, its honest limitations, and how to roll
it back are in **[MIGRATION.md](MIGRATION.md)**.

## Documentation

Full player and server/modpack documentation lives in **[docs/README.md](docs/README.md)** — start with **[docs/GETTING_STARTED.md](docs/GETTING_STARTED.md)**.

| File | What is in it |
|---|---|
| [docs/README.md](docs/README.md) | documentation hub for players, server owners, and pack makers |
| [docs/GETTING_STARTED.md](docs/GETTING_STARTED.md) | installation across 1.20.1 Forge / 1.21.1 NeoForge / 26.2 Fabric, controls, and first 10 minutes |
| [CONFIG.md](CONFIG.md) | every config option, default, range, and disabled behaviour |
| [DATAPACK.md](DATAPACK.md) | incident, tier, title, facet, recognition, profile, and credit-policy schemas with examples |
| [API.md](API.md) | the public Java API, the NeoForge events, threading and failure contracts |
| [MIGRATION.md](MIGRATION.md) | legacy Quests import, removal, and rollback |
| [docs/TOWNSTEAD.md](docs/TOWNSTEAD.md) | Townstead: what works, who owns what, political standing and rebirth, and what still needs Townstead |
| [CHANGELOG.md](CHANGELOG.md) | release notes |
| [PRODUCTION_TESTS.md](PRODUCTION_TESTS.md) | the verification matrix and its current status |
| [IMPLEMENTATION_NOTES.md](IMPLEMENTATION_NOTES.md) | the Phase 0 audit and the reconciled design decisions |

## Building

Minecraft 1.21.1 needs a JDK 21. `JAVA_HOME` does not have to point at one — the foojay toolchain
resolver provisions it if the system JDK is older.

```bash
./gradlew build
```

`build/libs/mcareputation-<version>.jar` is the distributable artifact directly; NeoForge runs
official Mojang names in dev and in production, so there is no reobfuscation step. The build also
runs `checkJarContents`, which fails if a companion mod's classes are shaded in, if any class still
names `net.minecraftforge` or MCA's old `forge.net.mca` root, if the Forge-era `mods.toml` or
`pack.mcmeta` reappears, or if anything was compiled against the wrong Java release.

`./gradlew build` also produces `build/libs/mcareputation-<version>-api.jar`, a compile-only API artifact for sibling add-ons (such as MCA: Conversations) to compile against. It is not a runtime dependency and must never be bundled inside another mod.

To build the whole suite, build this repository **first** — the two companions compile against its
class output:

```bash
cd MCAReputation   && ./gradlew classes
cd ../MCAQuests    && ./gradlew build
cd ../MCAConversations && ./gradlew build
```

## Licence

GPL-3.0-only, because this mod links against MCA Reborn's internals. See [LICENSE.md](LICENSE.md).
