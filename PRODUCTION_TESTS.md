# MCA: Reputation — production verification matrix

> **Status: NOT YET RUN.** This file is the checklist that must pass before a release is tagged,
> not a record of it having passed.

## Why this file exists

MCA Reborn's Forge mixins ship without a refmap and with hard-coded SRG names, so they only resolve in
a production (SRG) runtime. ForgeGradle's `runClient` and `runServer` therefore do **not** exercise
real MCA behaviour, and a green dev run proves very little about a mod that links MCA internals.

Both companion mods in this suite already document that constraint, and it applies here for the same
reason. Spec Appendix D puts it plainly: "production verified" means built, reobfuscated jars were
tested in a production-style instance — not that compilation and unit tests passed.

## What has passed so far

| Gate | Status | Evidence |
|---|---|---|
| Phase 0 audit and reconciliation | ✅ | [IMPLEMENTATION_NOTES.md](IMPLEMENTATION_NOTES.md) |
| MCA 7.6 / 7.7 signature parity | ✅ | `javap` over both deobf jars; every consumed signature byte-identical |
| MCA: Reputation compiles and unit tests | ✅ | 930 tests, 0 failures, 1 intentional skip (`cleanTest build` 0.6.5) |
| MCA: Quests compiles and regression suite | ✅ | all green, including the dimension-keyed title store and Journal-link packets |
| MCA: Conversations compiles and regression suite | ✅ | all green, including the gossip merge, the standing topic, and chat-intent parity |
| Reobfuscated jar contains no shaded companion classes | ✅ | `checkJarContents` gradle task, run as part of `build` |
| No mixins to lint | ✅ | the mod ships none; asserted by `OptionalClassloadTest` |
| Production runtime matrix | ⬜ | **this document** |

### What the automated tests now pre-cover

The pre-release review added suites that pre-cover parts of this matrix, which narrows — but does not
replace — the manual pass:

- **§2 functional scenarios (partially):** the whole `ReputationService` transaction — ordering,
  dedupe, unwitnessed drop-vs-retain, listener/mirror containment, set/add exactness at the clamp,
  tier high-water seeding, and legacy-import dry-run purity and events (`ReputationServiceTest`);
  pruning at the clamp and cap-sweep behaviour (`PruningTest`, `SavedDataTest`).
- **§3 exploit resistance (partially):** dedupe replay, resolution replay/ratchet
  (`ReputationServiceTest`, `ResolutionTest`, `DedupeTest`); snapshot request pacing and timeout
  (`RequestThrottleTest`); packet bounds (`SnapshotPacketTest`).
- **§1 static checks (partially):** command-tree parsing incl. the `/mcarep` redirect and the
  community argument type (`CommandTreeTest`); two-way lang parity (`LangParityTest`); shipped
  content and validator severities (`ContentValidationTest`).

Installation-combination testing, performance, log review, and everything that needs a real SRG
runtime remain manual-only and still gate the release.

## Building the artifacts

```bash
cd MCAReputation      && ./gradlew build      # build this first; the companions compile against it
cd ../MCAQuests       && ./gradlew build
cd ../MCAConversations && ./gradlew build
```

Take the reobfuscated jars from each `build/libs/`. Record the exact filenames and hashes below.

| Artifact | File | SHA-256 |
|---|---|---|
| MCA: Reputation | | |
| MCA: Quests | | |
| MCA: Conversations | | |
| MCA Reborn | | |

---

## 1. Installation combinations

Every row must reach the main menu, load a world, and produce no ERROR attributable to these mods.

| # | Combination | Client | Dedicated server | Notes |
|---:|---|:---:|:---:|---|
| 1 | MCA 7.6.20 + Reputation | ⬜ | ⬜ | low end of `mca_version_range` |
| 2 | MCA 7.7.1-alpha.2+1.20.1 + Reputation | ⬜ | ⬜ | current `mca_version` dev pin (`gradle.properties`) |
| 3 | MCA + Quests only | ⬜ | ⬜ | must behave exactly as 1.0.0 did |
| 4 | MCA + Conversations only | ⬜ | ⬜ | must behave exactly as 1.0.0 did |
| 5 | MCA + Reputation + Quests | ⬜ | ⬜ | |
| 6 | MCA + Reputation + Conversations | ⬜ | ⬜ | |
| 7 | MCA + Quests + Conversations, no Reputation | ⬜ | ⬜ | |
| 8 | MCA + all three | ⬜ | ⬜ | |
| 9 | MCA + all three + FTB Quests stack | ⬜ | ⬜ | |
| 10 | Dedicated server + matching clients for 5–9 | — | ⬜ | |

For rows 3, 4 and 7, confirm the log line stating MCA: Reputation is not installed, and confirm no
`NoClassDefFoundError` anywhere.

## 2. Functional scenarios

| Scenario | Expected | ⬜ |
|---|---|:---:|
| Two villages with the same numeric id in different dimensions | Standing kept entirely separate | ⬜ |
| Two players build different standing in one village | Each sees only their own; A's deed never moves B's score | ⬜ |
| Witnessed assault | Standing falls; witnesses recorded; the deed appears in the ledger | ⬜ |
| Unwitnessed assault | Standing does not move, and the player is not told one way or the other | ⬜ |
| Killing after an assault | Total is the killing's figure (−40), not the sum (−48); the assault line remains at zero | ⬜ |
| Unwitnessed killing | Hidden, zero-contribution history; no public change | ⬜ |
| Self-defence | Reduced penalty, `self_defence` recorded in context | ⬜ |
| Sustained beating | One incident with accumulated damage, not one per damage tick | ⬜ |
| Villager rescued | Standing rises by 6; credited once per bucket, so a second kill in the same bucket does not double-credit | ⬜ |
| Villager cured, player online | Standing rises by 15; the curing player earns the credit | ⬜ |
| Villager cured, player offline | Nothing happens; a logged-out curer earns no standing | ⬜ |
| Raid repelled | Standing rises by 20; effect refresh does not double-credit, keyed by raid id | ⬜ |
| Player killed in village, off by default | Standing and ledger do not move | ⬜ |
| Player killed in village, enabled | Standing falls by 12 (killer's perspective) when a player is killed inside a village | ⬜ |
| Per-villager opinion, eyewitness | Standing screen shows the breakdown for a specific villager the player has standing with | ⬜ |
| Per-villager opinion, distant resident | A villager distant from the deed sees it later once the rumour spreads, and the score reflects it | ⬜ |
| Relog and full restart | Score, tier, titles, and ledger all persist | ⬜ |
| Village renamed | Display updates; identity and standing unchanged | ⬜ |
| Village deleted | History retained with the last cached name | ⬜ |
| Rumour spread | A distant resident does not know immediately, and does know later | ⬜ |
| Decay over several days | Contribution steps down as authored, and stops at zero | ⬜ |
| `/time set` backwards then forwards | No contribution is returned | ⬜ |
| Quest with a `reputation.complete` block | Applies once, to the completing player | ⬜ |
| Quest with only the legacy `village_reputation` reward | Applies once, translated to a generic completion | ⬜ |
| Quest with both | The block wins; the legacy reward does not also apply | ⬜ |
| Quest failure and abandonment without an authored outcome | Nothing happens | ⬜ |
| Project phase and completion | Each contributor credited once, offline ones included | ⬜ |
| Project with `sponsor_village` reward target | Credited to every participant, with the one-time warning | ⬜ |
| Situation resolution | Credited to the resolving player only | ⬜ |
| FTB reputation task and reward | Reads and writes this player's standing; rechecks on change | ⬜ |
| Restitution quest | `resolve_incident` softens the original; `record_incident` adds the positive deed | ⬜ |
| Repeating a restitution quest | The second run does not soften it again | ⬜ |
| Gossip | Personality-voiced, told once per teller/listener, respects the rumour delay | ⬜ |
| Private bad relationship, high public standing | Dialogue reflects both, and they do not overwrite each other | ⬜ |
| Restitution then talking to the victim | Public standing improves; the victim's private disposition does not reset | ⬜ |
| Every subsystem disabled in config | Still playable; nothing is deleted | ⬜ |
| `/reload` with a broken datapack, lenient | Only the bad definition is skipped | ⬜ |
| `/reload` with a broken datapack, strict | The swap is refused and the previous definitions stay live | ⬜ |
| Scoreboard objective set to display slot | Scoreboard list appears once; selecting it shows the village leaderboard | ⬜ |
| Tab-list suffix on tier crossing | When a player reaches a new tier, their suffix in the tab list updates | ⬜ |
| `/mcareputation export` | Command succeeds; the json file can be read back and contains the expected data | ⬜ |
| `/mcareputation top here` | Lists top players in the nearest village by standing | ⬜ |
| `/mcareputation community here decay off` survives restart | The decay setting persists across server restart | ⬜ |
| Advancement criterion with `mcareputation:standing` predicate | Loot only granted if the predicate condition matches | ⬜ |
| Advancement fires on `mcareputation:tier_reached` | Advancement grants when a player's tier changes in the specified community | ⬜ |
| Install into a pre-Reputation Quests world | Eligible players inherit their balance once, as a baseline | ⬜ |
| Second login after migration | Nothing is added again | ⬜ |
| Remove Reputation | Quests reads its mirrored fallback; standing is what it was | ⬜ |
| Reinstall Reputation | Canonical data resumes; no duplication | ⬜ |

## 2b. Standing that does not move, and deliveries that do not register

The 0.3.0 report — *"no matter what I do I have '25 more to acquaintance' and my rank is 'stranger',
additionally delivery quests don't seem to be registering"*. See [DIAGNOSIS.md](DIAGNOSIS.md); this is
the script that reproduces it and confirms the fix. **Run it on a dedicated server with a separate
client as well as in singleplayer**: the display half is a server-side selection bug whose symptom is
identical in both, and only a second client proves the sync leg carries the corrected selection.

Set up once: a world with **two** MCA villages within 128 blocks of each other (the default
`defaultVillageSearchRadius`), so "the village you are standing in" and "the village that gave you the
quest" can differ. Note both ids from `/mcareputation debug community`.

### The observability gate — run this first, and after every step below

| Step | Expected | ⬜ |
|---|---|:---:|
| `/mcareputation debug standing` | Prints raw score, baseline, incident count, active tier and its threshold, next tier and the **exact remaining amount**, the store being read, the community the screen would select, whether you have a record there, registered mirrors, and the MCA binding status | ⬜ |
| `/mcareputation debug standing <player> <dimension>/<villageId>` | Same, for another player and an explicit community; an operator can answer "is the number moving?" without a source checkout | ⬜ |
| A community with no record | Says `NO RECORD … the screen shows a synthesised floor-tier detail here (score 0), which is not a stored value` — the line that distinguishes "0 stored" from "nothing stored" | ⬜ |

### S1 — standing moves, and the screen shows the standing you have

| Step | Expected | ⬜ |
|---|---|:---:|
| Complete any bundled MCA: Quests quest | Standing with the giver's village rises; `debug standing` shows a non-zero score and a shrinking "remaining"; the action-bar line appears | ⬜ |
| Same, with `debugLogging = true` in MCA: Quests | One DEBUG line naming the quest when a quest genuinely declares no outcome — never silence | ⬜ |
| Repeat until the score reaches 25 | Tier flips to Acquaintance exactly at 25, the toast fires once, and the caption becomes "50 more to Friend" | ⬜ |
| Walk to the **other** village, one you have no record with, and open the standing screen | It shows the village you have standing in — **not** "Stranger, 25 more to Acquaintance". This is the regression | ⬜ |
| With standing in exactly one village, stand in the other and open the screen | The `<` `>` selector arrows are present, and one press reaches the village you have standing with | ⬜ |
| Click a villager of the unknown village and press **Standing** | *Now* it says Stranger — an explicit look at that village is the one case where the floor-tier detail is the honest answer | ⬜ |
| Relog, then restart the server | Score, tier and remaining are unchanged | ⬜ |
| **Dedicated server, second client:** both players complete quests for the same village | Each sees only their own figure; neither sees the other's; both update without reopening the screen twice | ⬜ |

### S2 — a delivery credits the moment it is handed over

| Step | Expected | ⬜ |
|---|---|:---:|
| Accept a `deliver_to_villager` quest with `"recipient": {"mode": "self"}` (e.g. *last banner home*), then right-click the giver holding the payload | Objective goes 1/1 within a second; the payload is consumed | ⬜ |
| Accept *a warm meal* / *a meal for mother* (`mode: family`, `require: nearby`) | The quest log names the bound parent by name and village, and the highlight glows them | ⬜ |
| **Walk the parent well away from the giver** (or wait for them to wander), then hand over the bread | Objective goes 1/1. Before the fix this credited only while the parent stood within 12 blocks of the *giver* — i.e. never, once you had gone to find them | ⬜ |
| Accept the same quest when no relative can be bound (kill or remove the parent between the offer being drawn and accepting) | One WARN naming the quest and the relation, and the quest log shows a reason line instead of a silent 0/1 | ⬜ |
| Deliver to a **different** villager of the same relation | Nothing is credited and nothing is consumed | ⬜ |
| Relog mid-quest, then finish the delivery | Progress and the bound recipient both survive; the delivery still credits | ⬜ |
| **Dedicated server, second client:** both players run the same delivery quest from the same giver | Each binds their own recipient; one player's hand-over never credits the other's objective | ⬜ |

## 3. Security and exploit scenarios

| Attempt | Expected | ⬜ |
|---|---|:---:|
| Spam the snapshot request packet | Rate limited to one per 10 ticks; no ledger walk per request | ⬜ |
| Duplicate quest completion / turn-in packet | Dedupe key makes the second a no-op | ⬜ |
| Repeat the same conversation apology | Recorded once; further clicks do nothing | ⬜ |
| Claim a context villager far away or in another dimension | Rejected server-side | ⬜ |
| Request another player's data | Refused | ⬜ |
| Malformed packet with a negative village id | Clamped; never trusted without server resolution | ⬜ |
| Datapack with a huge delta, context, or retention | Clamped or rejected by validation | ⬜ |
| Datapack with a private incident carrying a score | Rejected at parse time | ⬜ |
| Maximum incident ledger, then open the screen | Bounded packet; no disconnect; no multi-second delay | ⬜ |
| Kill a villager with an arrow, a splash potion, and a tamed wolf | All three attributed to the player | ⬜ |
| Damage a villager below `minimumIncidentDamage` repeatedly | No incident | ⬜ |

## 4. Performance

| Measurement | Target | Result |
|---|---|---|
| Idle server, nobody online | No measurable tick cost attributable to this mod | |
| One assault with 50 loaded villagers | Witness selection completes without a tick stall | |
| Screen open at the maximum retained ledger | No multi-second delay, no oversized packet | |
| Save growth over a long session | Bounded by the configured caps, not by playtime | |

## 5. Log review

After each combination, confirm:

- INFO on successful optional integration activation, migration summary, and datapack reload summary
- WARN only for genuinely invalid or ambiguous data, or bounded pruning
- ERROR only where a bridge genuinely failed — and the game kept running
- No player NBT, chat content, or server paths in any log line
- No line emitted per tick

## 6. 0.5.0 reliability track — runtime-only verification

The 0.5.0 reliability work (`docs/MCA-Reputation-0.4.1-Work-Packages.md` §5) is covered by loader-independent
unit tests everywhere it can be. The items below cannot be settled by `./gradlew check`, for the reasons
given, and gate the release the same way the rest of this document does.

| Item | Why it needs a real run | ⬜ |
|---|---|:---:|
| T01/T02 against the **real** MCA: Crime adapter | The unit suite uses a fake legacy authority; only the packaged Crime jar proves the per-kind claim and the `coreAuthorityUndeclaredKinds` default against Crime's actual `declaredKinds()` (or lack of one) | ⬜ |
| T05/T06/T11 crash semantics | Two independently saved mod files (this mod's world save and a companion's own store) are not one transaction; only killing a real server between the two saves proves recovery | ⬜ |
| T12–T15 in-game | Damage events, witness line of sight, and NPC-vs-player actor kind all need a running world | ⬜ |
| T24–T26, T32, T33 | MCA: Quests and MCA: Conversations turn-in and dialogue flows | ⬜ |
| T34/T35 rendering | GUI scale, long village/player names, translated text, and a foreign (operator-created) scoreboard objective all need a real client | ⬜ |
| T36 datapack reload | Needs a real `/reload` listener and live registries | ⬜ |
| T38 — world A stop, world B start, same JVM | Two servers in one process is how a dev environment or a proxy-restarted server behaves; this is where an authority registration that was released on stop (rather than kept, per DD10) would silently leave a companion unclaimed in the second world | ⬜ |
| Protocol mismatch | An old client against a new server (or vice versa) needs a real handshake; `PROTOCOL_VERSION` moved `"3"` → `"4"` this release | ⬜ |
| Sleeping witnesses | This mod's basic visual witness resolver does not explicitly exclude sleeping villagers. Verify event wake ordering; a directly harmed victim who wakes should still know the act even if third-party sleeping observers should not | ⬜ |
| Cure identity | Verify curer/converted-entity identity survives the actual MCA conversion chain, chunk unload, re-infection/re-cure, and an offline curer | ⬜ |
| Raid victory timing | Verify hero-effect/raid-victory timing, raid state, player position, multiple defenders, and that a duplicate effect application does not double-credit | ⬜ |
| Rescue attribution | Verify real rescue vs. incidental mob kill vs. repeated staged combat, projectile/pet attribution, and two players present; credit once, with the bounded cooldown holding | ⬜ |
| MCA reflection binding, per supported MCA line | `McaReflect` resolves MCA by name at runtime; verify against production names/remapping for every MCA build the release actually claims to support, not just the one used in development | ⬜ |

## 7. 0.6.0 profile track — runtime-only verification

The profile layer's logic is covered by loader-independent unit tests. The gates below need a real
client, a real server, or a real world, and the unit suite cannot settle them.

| Item | Why it needs a real run | ⬜ |
|---|---|:---:|
| Protocol mismatch at `"5"` | A 0.5.0 client against a 0.6.0 server must be refused at the handshake, and the reverse too; only a real handshake proves it | ⬜ |
| Profile expansion renders and toggles | The two header lines and the **Details** button must draw, expand, and collapse without crowding the deed list, at GUI scales 1–4 and with long village, player, and translated trait names | ⬜ |
| Observer pane | Opening the screen from a villager must show that villager's own view, including the honest "has heard nothing" case, and never the village's view in its place | ⬜ |
| `/reload` with `enableProfiles` toggled | Turning profiles off and reloading must freeze profile aging and report the transition; turning it back on must resume without a catch-up burst. Needs a live reload listener and real registries | ⬜ |
| Format 2 → 3 upgrade in a real world | A format-2 world must upgrade in place, stub its profiled public deeds, and complete enrichment across the periodic passes, with coverage settling at `PARTIAL_LEGACY` and no score, title, or receipt moved | ⬜ |
| The four debug commands | `debug profile`, `debug credit`, `debug profileincident`, and `debug profilemigration [run <budget>]` must parse, respect permission level 2, and — for the first three — move neither clock | ⬜ |

### Addon combination matrix

Eight combinations with this mod present, from the implementation plan's verification section (§10). "Present"
means the packaged adapter loads and reports the expected capabilities from `McaReputationApi.capabilities(...)`
— not simply that the jar is in `mods/`.

| # | Quests | Conversations | Crime | Main check | ⬜ |
|---:|:---:|:---:|:---:|---|:---:|
| 1 | Absent | Absent | Absent | Native deeds, private/witnessed behavior, decay, commands, Standing screen | ⬜ |
| 2 | Present | Absent | Absent | Quest awards, exact-target restitution, title mirrors, legacy import | ⬜ |
| 3 | Absent | Present | Absent | Standing/opinion checks, amends fallback, narrative acknowledgment | ⬜ |
| 4 | Absent | Absent | Present | Authority split (F01), public/legal separation, delivery and resolution recovery | ⬜ |
| 5 | Present | Present | Absent | Conversation-to-quest handoff with a bound public incident | ⬜ |
| 6 | Present | Absent | Present | Crime restitution and quest completion without a dialogue dependency | ⬜ |
| 7 | Absent | Present | Present | Legal settlement, public correction, personal response without a quest dependency | ⬜ |
| 8 | Present | Present | Present | Full amends loop, deed parity, title consistency, multiplayer and reload | ⬜ |

Also run the corresponding eight combinations **without** this mod installed (including the empty-addon
baseline), to confirm optional classloading and each companion's own fallback behaviour still holds. Most
of those controls can be automated startup/contract smoke tests; reserve full gameplay sessions for the
combinations above that exercise a changed path. Test **disabling** an installed integration separately
from **uninstalling** it — those are different states with different retained work.

## 8. 0.6.2 Townstead track

Against the published Townstead 0.8.0 for Forge (`docs/TOWNSTEAD.md`; the tuple is in
`docs/FAMILY_COMPATIBILITY.md`). Headless dedicated-server boots were run on 2026-11-01 with the final
0.6.2 jar; everything that needs a connected player is still open.

| Item | How | Status |
|---|---|:---:|
| Adapter binds and reports capabilities | Server with Reputation, MCA 7.7.1-beta.5, Townstead 0.8.0: the start line and `debug townstead` show api.v1 1/2 bound, five server capabilities usable, the dialogue entry unavailable with its reason | ✅ |
| One set of subscriptions per world | `debug townstead` before and after `/reload`, and again after a restart on the same world: 5 open each time | ✅ |
| Townstead's three definitions load | `/mcareputation validate`: 22 incident types, no problem | ✅ |
| Switch off | Restart with `enableTownsteadIntegration=false`: the start line says Townstead's deeds are refused; the subscriptions are unaffected | ✅ |
| Absent and unsupported paths | Forge without Townstead: "not installed". NeoForge 21.1.250 with Townstead 0.7.6: unsupported, naming the missing api.v1 class | ✅ |
| Full suite, no ordering cycle | Quests, Conversations, Crime, Mob Compatibility, Kingdoms and Townstead together start and stop; Crime claims assault and killing | ✅ |
| One reported building, one deed | A player reports a new building: exactly one `townstead:building_raised`, with "Helped establish the village's …" in the player's language in history and on the Standing screen, the applied delta shown (0 at the clamp), and `debug townstead` counting it applied | ⬜ |
| Re-report, rescan, restart | The same building reported again, or rescanned after a restart: a duplicate, no second deed, no toast | ⬜ |
| Switch refuses a real deed | With the switch off, a reported building: counted as suppressed; turning it back on pays nothing for it | ⬜ |
| Gossip names the building | A villager tells the deed through MCA: Conversations with the building's translated name | ⬜ |
| A removed building type | After a datapack drops the type, the deed still reads (fallback name) and nothing crashes | ⬜ |
| Standing after Townstead's dialogue | Close a Townstead dialogue, press the Open Standing key: the screen opens on the right village; no camera or dialogue lock is left behind | ⬜ |
| Second world in one JVM | Singleplayer: leave a Townstead world and open another; `debug townstead` shows one set of subscriptions and no counts from the first | ⬜ |
| NeoForge with Townstead 0.8.0 | Blocked: no NeoForge Townstead 0.8.0 or MCA 7.7.37 is published | ⬜ |

## Sign-off

| | |
|---|---|
| Tested by | |
| Date | |
| MCA versions | |
| Result | |
