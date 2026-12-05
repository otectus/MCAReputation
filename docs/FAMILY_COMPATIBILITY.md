# MCA add-on family — compatibility matrix

The single record of which versions of the family were built and tested together, and of the rules
every repository follows. Each repository's `CLAUDE.md` restates the rules; this file holds the tuple.
Versions live in each repository's `gradle.properties`; the numbers here are the ones those files held
when the tuple was verified.

## The rules

1. MCA Reborn is the only mandatory dependency, `[7.6,8)`, bound by name across its four package roots
   (`forge.net.conczin.mca`, `forge.net.mca`, `net.conczin.mca`, `net.mca`). Architectury is never
   declared mandatory.
2. Companion ranges carry a lower bound only. Forge enforces an optional range whenever the companion is
   present, and every binding probes and degrades, so an upper bound can only refuse a launch. Townstead
   (third-party) is the exception: `[…,0.9)`. A binding audited for one exact release gates it at
   runtime, not in `mods.toml`: MCA: Kingdoms declares Recruits `[1.15.2,)` and its mixin plugin and
   adapters stay off for any other version (`ModsTomlRangesTest` rejects an exact pin).
3. Sibling APIs are consumed through vendored, hash-pinned compile-only jars (`libs/api/`,
   `gradle/sibling-apis.properties`, `verifySiblingApis`); adapters live in one package per sibling,
   load by name after `ModList.isLoaded`, and a static-link test isolates them. The `apiJar` tasks are
   reproducible, so a rebuild from unchanged sources keeps every pin valid.
4. One MCA probe fleet everywhere: `7.6.20`, `7.6.26`, `7.7.0-beta.2`, `7.7.1-alpha.2`, `7.7.1-beta.1`,
   `7.7.1-beta.2` (`+1.20.1`), replayed by every add-on's binding probe test, MCA: Mob Compatibility's
   included since 2026-09-28. The NeoForge ports of MCA: Crime and MCA: Mob Compatibility probe the
   1.21.1 line from its floor: `7.7.0` (Modrinth id `EGdYukBI`), `7.7.13`, `7.7.22`, `7.7.33` and
   `7.7.36-beta.3`. The Quests port probes `7.7.22` and `7.7.36-beta.3` although it admits `[7.7,8)`, and
   the Conversations port probes `7.7.33` and `7.7.36-beta.3` for `[7.7.13,8)`; widening both to the
   five-build list is still open. The Reputation port keeps its audited-member binding instead.
   Since 0.6.2 MCA: Reputation's Forge fleet also replays `7.7.1-beta.5`, the build Townstead 0.8.0 pins
   (its mods.toml admits exactly that release), so a combined server runs a probed MCA; the other add-ons
   have not added it yet.
5. Every consumer of MCA: Reputation drift-checks its capability strings at startup.
6. Load order runs from provider to consumer: MCA, then MCA: Reputation, then MCA: Quests, MCA:
   Conversations, MCA: Crime and MCA: Mob Compatibility, then MCA: Kingdoms (mod id `mcakingdoms`; it was
   Ultima Kingdoms, `ultima_kingdoms`, until its 0.1.1 rename, and companions declare both ids for one
   release). A mod declares a
   companion it reads at setup `AFTER` and a companion that consumes it `BEFORE` (or `NONE`). Two mods
   that each declare the other `AFTER` form a cycle Forge's mod sorter refuses ("Mod Sorting failed.
   Detected Cycles"), and a server with both installed does not start; MCA: Crime and Ultima Kingdoms
   did exactly that until 2026-09-28. Crime's `ModsTomlOrderingTest` and Kingdoms' `ModsTomlRangesTest`
   pin that pair.
7. MCA: Mob Compatibility mirrors MCA: Crime's effects from a bridged guard's hidden proxy onto the
   guard by registry id, and the ids are a contract: exactly `mcacrime:restrained` and
   `mcacrime:sand_blinded`, the effects MCA: Crime 0.7.5 registers (`effect/CrimeEffects`).
   `ProxyEffectsContractTest` pins the list; add an id only after the Crime build it targets registers it.
8. MCA: Mob Compatibility marks the hidden MCA person of a hostile character (a Pillager's, a Witch's, an
   Illager's) with the scoreboard tag `mcamobcompat_hostile` from 0.3.4, for as long as its body's role is
   hostile, and links bridged guards/recruits to their hidden villager proxy with persistent UUID key
   `mcamobcompat:proxy`. Neither mod names the other's classes: MCA: Conversations reads `mcamobcompat_hostile`
   from 1.8.5 and never picks such a person to greet, raise topics, reply, glance, join group chat, hear a rumour,
   signal interest, or answer emotes; MCA: Reputation honors `mcamobcompat_hostile` from 0.6.5 (excluding hostile
   raider proxies from villager assault, killing, self-defense, witness, and rescue checks) and follows
   `mcamobcompat:proxy` for rescue attribution. Mob Compatibility's `HostileTagContractTest`, Conversations'
   `MobCompatPersonsTest`, and Reputation's `ModpackCompatibilityTest` pin these strings.

## Verified tuple — Forge 1.20.1 (2026-12-05, MCA: Reputation 0.6.5 Runecraft RPG compatibility)

MCA: Reputation `0.6.5` adds `enableCorpsesIntegration`, the `"public"` visibility alias and conditional
`mcacorpses` fallback profiles (`CompanionFallbackProfiles`), `mcamobcompat_hostile` / `mcamobcompat:proxy`
and `FakePlayer` guards, optional `BEFORE` dependencies for `mcacorpses`, `mcamobcompat`, and `runicskills`,
plus fixes to repeat-credit first-deed/global/synonym handling, policy-snapshot reads, read-only guards,
net same-tick tier feedback, snapshot push pacing, and `InteractScreen` button placement/resolution.

| Component | Version / Artifact |
|---|---|
| MCA: Reputation | `0.6.5` (`mcareputation-0.6.5.jar`, `mcareputation-0.6.5-api.jar`) |
| Suite jars present in Runecraft RPG instance | `mcaquests-1.9.1.jar`, `mcaconversations-1.8.5.jar`, `mcacrime-0.8.2.jar`, `mcakingdoms-0.4.1.jar`, `mcamobcompat-forge-0.3.4-1.20.1.jar`, `mcacorpses-forge-0.1.0-1.20.1.jar`, `mcaguiplus-0.1.2.jar`, `townstead-0.8.1-1.20.1.jar`, `runicskills-2.4.4.jar` |
| Unit & compatibility checks | `test`: 930 tests, 0 failed, 1 skipped; `ModpackCompatibilityTest` pins `RunicSkills` entry points, `mcacorpses` fallback validation, `"public"` visibility alias, and `mcamobcompat_hostile` |

## Verified tuple — Forge 1.20.1 (2026-11-01, MCA: Reputation 0.6.2 with Townstead 0.8.0)

MCA: Reputation 0.6.2 is the first stage of the Townstead 0.8.0 plan: an optional adapter over Townstead's
public `api.v1`, the `enableTownsteadIntegration` switch, `/mcareputation debug townstead` and readable
Townstead deed lines; Townstead keeps its own deed producer, Chronicles projection and political standing
(`docs/TOWNSTEAD.md`). No other add-on changed, so their jars were used as built.

| Component | Version | Identity |
|---|---|---|
| Forge | 47.4.23 server (Reputation builds with 47.4.10; Townstead 0.8.0 needs 47.3 or later) | |
| MCA Reborn | 7.7.1-beta.5+1.20.1 | Modrinth maven `minecraft-comes-alive-reborn` |
| Townstead | 0.8.0+1.20.1, source tag `0.8.0` = `c0c1634c498c0cba192bd1391d1141880c8223fb` | Modrinth version `b8VnGFDu`, SHA-1 `b64727e8076259a697187662963c54e39dc5827d` |
| MCA: Reputation | 0.6.2 (unreleased) | `build/libs/mcareputation-0.6.2.jar`, SHA-256 `6902bf9051652da4a906001df7379dabe9b5aa12ae13cc10ab4156b77ca147a1` |

| Check | Result |
|---|---|
| `build` (`check`, `checkJarContents`, `verifyApiJar`, `verifyApiJarLinks`, `verifyApiJarLinkage`, `verifyTownsteadApi`) | passed; 908 tests, 0 failed, 1 skipped (the fixture regenerator) |
| `McaReflectProbeTest` over the fleet, now including 7.7.1-beta.5 | every build binds; 7.7.1-beta.5 on `forge.net.conczin.mca` |
| `TownsteadBindingProbeTest` against the published jar | SHA-1, version and MCA pin match; the vendored api.v1 jar is byte-identical to the release's api/v1 package (134 classes); all 63 linked api.v1 references resolve |
| Dedicated server: Reputation, MCA, Townstead | binds api.v1 version 1 revision 2; village queries, events, world settings, Chronicles and politics usable; the dialogue entry unavailable with its reason; 5 subscriptions, still 5 after `/reload`; 22 incident types validate (Townstead's three included); clean stop; the same after a restart on the same world, and with `enableTownsteadIntegration=false` |
| Dedicated server: Reputation and MCA only | `debug townstead` reports Townstead not installed; no Townstead linkage |
| Dedicated server: Townstead and MCA only | starts and stops cleanly |
| Dedicated server: the full suite (Quests 1.8.1, Conversations 1.8.1, Crime 0.8.0 with GeckoLib 4.8.3, Mob Compatibility 0.3.0, Kingdoms 0.3.0) with Townstead | no mod-sorting cycle (Quests, Conversations, Crime and Kingdoms declare `townstead` and `mcareputation` AFTER, Mob Compatibility declares neither, Reputation declares `townstead` BEFORE); Crime claims villager assault and killing; the adapter binds; no Reputation warning |

Not run, because each needs a connected player: a reported building producing exactly one readable deed in
the ledger, gossip and the Standing screen; the switch refusing a real Townstead deed; the Open Standing key
after a Townstead dialogue. They are listed in `PRODUCTION_TESTS.md` §8.

**NeoForge 1.21.1 is not certified.** Townstead 0.8.0 is published for Forge only (Modrinth and CurseForge,
2026-11-01), and the MCA build it pins for NeoForge, 7.7.37, is on neither Modrinth nor Conczin's maven.
The Reputation port carries the same 0.6.2 code, locales and tests, compiled against an api.v1 jar built from
the pinned source commit for NeoForge; its `ForgeTreeParityTest` checks the Townstead work against this tree
line for line, and its `docs/PORT_PARITY.md` records every difference and what cannot be run yet. Its suite
passes (997 tests, 0 failed). On a NeoForge 21.1.250 server with MCA 7.7.36-beta.3 and the published Townstead
0.7.6 the adapter reports Townstead as unsupported (no api.v1) and everything else runs, including the
NeoForge Quests, Conversations, Crime and Mob Compatibility builds together with no ordering cycle.

## Verified tuple — Forge 1.20.1 (2026-10-21, MCA: Crime 0.8.0)

MCA: Crime 0.8.0 (released 2026-10-21) is a usability release: command targeting, the guillotine, key
copying, every mask in every dye and in-game help. It also ships the 0.7.9 changes, which were never
published on their own, so a 0.7.8 save migrates to Crime's world schema 18 on load. Its public API surface
is unchanged from 0.7.8 (API version 2; `javap` of both api jars matches), so no other add-on was re-run and
the Crime api jar the siblings vendor is unaffected.

| Add-on | Version | Checks that passed |
|---|---|---|
| MCA: Crime | 0.8.0 | `build`: 2,922 unit tests, `bootstrapTest`, `verifySiblingApis`, `verifyApiJar`, `checkJarContents`; the MCA binding probe over the six-build fleet; `capitalsProbeTest` against MCA Capitals 1.3.6; the `tools/usability` production-server harness (Forge 47.4.23, with a restart) on MCA 7.7.1-beta.2, on 7.6.26 and beside Locks Reforged 1.7.3, and upgrades from 0.7.8 and from the 0.7.9 build; `tools/gameplay` mask client runs, two clients on one server. Results: `MCACrime/docs/0.8.0/VALIDATION.md` |
| MCA: Crime (NeoForge 1.21.1 port) | 0.8.0 | `build` against the Reputation, Quests and Locks Reforged ports (3,008 unit tests), `runGameTestServer` (126 of 126 on MCA 7.7.36-beta.3), the MCA binding probe over five 1.21.1 builds, `capitalsProbeTest` against NeoForge MCA Capitals 1.3.5 with MCA 7.7.36-beta.3, upgrades from 0.7.8 and from the 0.7.9 build on a NeoForge 21.1.250 server, mask client runs |

Townstead, Epic Fight and, on NeoForge, Locks Reforged were not run with 0.8.0: no jars of them were
available.

## Verified tuple — Forge 1.20.1 (2026-10-10, MCA: Crime 0.7.8 with MCA Capitals)

MCA: Crime 0.7.8 (released 2026-10-10) adds royal decrees through MCA Capitals
and puts its cell blocks in MCA's prison tags. Its API change is additive (API version 2), so no other
add-on was re-run; the Crime api jar the siblings vendor is unaffected.

| Add-on | Version | Checks that passed |
|---|---|---|
| MCA: Crime | 0.7.8 | `build`: unit suite, `verifySiblingApis`, `verifyApiJar`, `checkJarContents`; `capitalsProbeTest` against MCA Capitals 1.3.7, 1.3.6 and 1.3.5 (paired with MCA 7.7.1-beta.2); the `tools/capitals` production-server harness (Forge 47.4.23, with a restart) on MCA 7.7.1-beta.2 with each of those Capitals builds and without Capitals, and on MCA 7.6.20 without it. Results: `MCACrime/docs/0.7.8/VALIDATION.md` |
| MCA: Crime (NeoForge 1.21.1 port) | 0.7.8 | `build`, `capitalsProbeTest` against NeoForge MCA Capitals 1.3.5 with MCA 7.7.36-beta.3, `runGameTestServer` (Blueprint prisons on MCA 7.7.36) |

MCA Capitals pins MCA itself (Forge 1.3.x `[7.7.1-alpha.2,7.7.1)`, NeoForge 1.3.5 `[7.7.35-beta.3,7.8.0)`),
so a Forge Capitals server always runs one of the 7.7.1 builds of the Forge probe fleet. MCA: Crime declares
`mcacapitals` optional, `[0,)`, `AFTER`; Capitals declares nothing about the family, so there is no cycle.

## Verified tuple — Forge 1.20.1 (2026-10-01, MCA: Kingdoms rename)

Ultima Kingdoms became **MCA: Kingdoms** (mod id `mcakingdoms`, API package `dev.otectus.mcakingdoms.api`).
Every companion now binds the new id, and the old one for one release; the versions are unchanged from the
tuples below. MCA: Mob Compatibility does not touch Kingdoms and was not re-run.

| Add-on | Version | Checks that passed |
|---|---|---|
| MCA: Reputation | 0.6.1 (unreleased) | `check`: 862 tests, 0 failed, 1 skipped |
| MCA: Quests | 1.7.1 (unreleased) | `check`: 1,518 tests, 0 failed, 16 skipped |
| MCA: Crime | 0.7.5 (unreleased) | `check`: 2,670 tests, 0 failed, 19 skipped |
| MCA: Conversations | 1.8.0 (branch) | `check`: 1,745 tests, 0 failed, 6 skipped; `verifyGeneratedConversationContent`, `verifyVoiceOverlays` |
| MCA: Kingdoms | 0.1.1 (unreleased) | `check`: 151 tests, 0 failed, 1 skipped; `runGameTestServer`: 47 of 47 |

The NeoForge 1.21.1 ports mirror the companion side: `check` passed for Quests (1,551 tests), Reputation
(937), Conversations (1,789, plus both content verifiers) and Crime (2,689), each with 0 failures.

**Packaged dedicated servers** (Forge 47.4.23) with the rebuilt jars passed MCA: Kingdoms' acceptance phases
`initial` (Kingdoms alone; and with Reputation, MCA 7.6.26 and Architectury 9.2.14, crash replay included),
`quests` (Quests, MCA), `r2` (Quests, Crime, MCA, Townstead 0.7.6, Patchouli 85, GeckoLib 4.8.4),
`civic-loop` (Quests, Conversations, MCA, both with Townstead and without it) and `r4` (Recruits 1.15.2,
Quests, Crime, MCA, Townstead). `r3` (Recruits alone) passed all five boots on its second run; the first run
failed once at "saved native siege appears in history", which MCA: Kingdoms' `MODMAP.md` tracks as a likely
race in the acceptance fixture. A world written by the old Ultima Kingdoms jar opened under the renamed jar
with its data, config files and items carried over.

## Verified tuple — Forge 1.20.1 (2026-09-28, audit remediation)

The versions are those of the 2026-09-27 tuple below; this pass fixed the findings of the 2026-09-28 family
audit (`MCAPlans/`) and re-ran every check from a clean test output.

| Add-on | Version | Checks that passed |
|---|---|---|
| MCA: Reputation | 0.6.1 (unreleased) | `cleanTest check`: 842 tests, 0 failed, 1 skipped, incl. `McaReflectProbeTest` over the six-build fleet and `verifyApiJar` |
| MCA: Quests | 1.7.1 (unreleased) | `cleanTest check`: 1,498 tests, 0 failed, 16 skipped; `townsteadProbeTest` against Townstead 0.7.6 (4 tests) and `capitalsProbeTest` against MCA Capitals 1.3.7 (3 tests) |
| MCA: Crime | 0.7.5 (unreleased) | `cleanTest check`: 2,645 tests, 0 failed, 16 skipped; `townsteadProbeTest` against Townstead 0.7.6 (12 tests) |
| MCA: Conversations | 1.8.0 (branch) | `cleanTest check`: 1,729 tests, 0 failed, 6 skipped; `verifyGeneratedConversationContent`, `verifyVoiceOverlays`; `townsteadProbeTest` (6 tests) and `capitalsProbeTest` (2 tests) against the same jars |
| MCA: Mob Compatibility | 0.2.2 (unreleased) | `cleanTest check`: 74 tests, 0 failed; `runGameTestServer`: all 29 required tests, and all 31 with `-PwithCrime` against the MCA: Crime 0.7.5 jar; `scripts/parity.py` in step (123 files) |
| Ultima Kingdoms | 0.1.1 (unreleased) | `cleanTest test`: 135 tests, 0 failed, 1 skipped |

**Dedicated server, all together.** A Forge 47.4.10 dedicated server with MCA Reborn 7.6.26 (plus
Architectury 9.2.14 and GeckoLib 4.8.4), the five add-ons, Ultima Kingdoms 0.1.1, Townstead 0.7.6,
Recruits 1.15.2, Guard Villagers 1.6.19 and Patchouli first refused to start (the Crime/Ultima ordering
cycle in rule 6). With that fixed it starts, stops and restarts cleanly on one world, and logs MCA:
Reputation's capabilities to MCA: Crime (exemptions and the profile features live), Crime holding
detection authority, both mirrored effects, and Ultima Kingdoms' standing-journal consumer;
`/reload`, `/mcareputation standing consumers` and `/crime debug integrations` answer from the console.
Townstead 0.7.6 logs six "Attempted to load class net/minecraft/client/Minecraft for invalid dist"
errors on a dedicated server with or without the family installed; startup continues.

## Verified tuple — Forge 1.20.1 (2026-09-27, family integration pass)

(MCA: Crime's `ultima_kingdoms` ordering below is the one corrected to `BEFORE` on 2026-09-28.)

| Add-on | Version | Compiles against | Declares (optional unless noted) | Build checks that passed |
|---|---|---|---|---|
| MCA: Reputation | 0.6.1 (unreleased) | — (provider) | `mcaquests`, `mcaconversations`, `mcacrime`, `ultima_kingdoms` BEFORE `[0,)` | `check` (incl. `verifyApiJar`, `McaReflectProbeTest`), `apiJar`, `build` |
| MCA: Quests | 1.7.1 (unreleased) | Reputation 0.6.1 api jar, Crime 0.7.5 api jar | `mca` `[7.6,8)` mandatory; `architectury` optional; Townstead `[0.7.5,0.9)` | `test`, `apiJar`, `build` |
| MCA: Crime | 0.7.5 (unreleased) | Reputation 0.6.1 api jar, Quests 1.7.1 api jar | `mcareputation` AFTER; `mcaquests`, `townstead`, `ultima_kingdoms` AFTER `[0,)` | `check`, `apiJar`, `build` |
| MCA: Conversations | 1.8.0 (branch) | Quests 1.7.1, Reputation 0.6.1, Crime 0.7.5 api jars | Townstead `[0.7.5,0.9)` | `check`, `verifyGeneratedConversationContent`, `verifyVoiceOverlays`, `build` |
| MCA: Mob Compatibility | 0.2.2 (unreleased) | nothing from the family (by design) | Guard Villagers; MCA | `check`, `build`; `scripts/parity.py` in step with the NeoForge port |
| Ultima Kingdoms | 0.1.1 (unreleased) | nothing (reflection) | quests `[1.6.5,)`, crime `[0.7.5,)`, reputation `[0.6.0,)`, townstead `[0.7.6,0.9)` | `build` |

Capability handshake: Reputation API v1 with the stable feature set of 14 strings, the newest being
`incident_exemptions_v1` (`CoreIncidentExemptions`, registered by Crime's `ReputationExemptionBridge`).

## NeoForge 1.21.1 ports (`1.21.1 Ports/`)

Each port keeps a ledger of what it does not mirror (2026-09-28): `docs/PORT_PARITY.md` in the Quests,
Reputation and Crime ports; `PARITY.md`, `PORT_STATUS.md` and `tools/verify_release_parity.py` in the
Conversations port; `parity-manifest.txt` and `scripts/parity.py` for MCA: Mob Compatibility. The Crime
port's MCA range is now `[7.7,8)` instead of an exact pin, and the Quests port loads four tags it had kept
under 1.20.1 directory names. Port suites on 2026-09-28: Quests 1,536 tests, Conversations 1,772, Crime
2,664, Mob Compatibility 74 plus 31 GameTests with the NeoForge MCA: Crime jar, all with 0 failures.


Every change above is mirrored, and every port's `build` passes (2026-09-27). The Reputation port stayed on
its 0.6.0 line until 2026-09-30, when it took the rest of 0.6.1 — the standing journal, save format 4 and
the 2026-09-30 audit remediation — so both Reputation branches now ship 0.6.1 at the same save format
and bytes (its `docs/PORT_PARITY.md`; port suite 934 tests, 0 failures). Differences that are deliberate:
the Quests and Crime ports compile sibling adapters against the sibling
port's class output, as those builds already did, but a missing sibling is now a build failure instead of
a silent exclusion; the Conversations port vendors the ports' api jars. The Reputation port keeps its own
audited-member binding (`AUDITED_MEMBERS`, `McaBinaryAbiTest`) rather than the Forge probe fleet.

## Out-of-family consumers

- **MCA Colonies** pins Conversations 1.6.3, Quests 1.6.4, Reputation 0.5.0 and Crime 0.6.4; its
  companion patches were never merged, and every Colonies bridge fails its class probe against the
  current companions. Disregarded for now by decision.
- **Stoneborn** (resource pack) targets the Quests 1.6.5, Crime 0.7.4, Reputation 0.5.0 and
  Conversations 1.7.1 texture layouts; re-check after each release.

## Not verified by this pass

Runtime scenarios on a production server: a bridged guard assaulted with Mob Compatibility, Crime and
Reputation installed (one incident, with a community); a wanted player pursued by a bridged guard; the
thief-combat exemption with Crime's authority handed back; Townstead 0.8 beside Conversations and
Ultima; the Standing button after Interact → Back; guard refusal and the jailed pause in Quests;
Conversations' crime conditions with and without Reputation; a clean-clone build of Crime and Quests.

Still open after 2026-09-28, because each needs a connected player or a jar nobody publishes: a bounty
contract held across a restart and failed when the board empties; profiles switched on followed by a
`/reload`, seen in MCA: Crime's handshake line; the Reputation save staying bounded with Ultima Kingdoms
removed; a `talk_about` quest's text in the MCA: Quests journal; chat-mode local chat during a `/reload`;
Townstead 0.8 (`api.v1`); a Recruits release newer than 1.15.2 (none exists yet). (The NeoForge
Reputation port's own suite has since run: 934 tests, 0 failures, on 2026-09-30.)
