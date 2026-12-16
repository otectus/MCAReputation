# MCA: Reputation — production verification matrix

> **Status: NOT YET RUN.** This file is the checklist that must pass before 0.3.0 is tagged as
> released, not a record of it having passed.

## Why this file exists

A green `./gradlew build` is not a release gate. It proves the code compiles against the pinned MCA
artifact and that the domain logic behaves — it says nothing about whether the mod starts on a real
client, whether a real dedicated server resolves a client class it should not, or whether a real
1.20.1 world survives the upgrade with its ledger intact.

The 1.20.1 reason for this file was that MCA's Forge mixins shipped SRG-named with no refmap, so
`runClient`/`runServer` did not exercise real MCA at all. **That specific obstacle is gone on 1.21.1**:
MCA's NeoForge artifact is mojmap and loads as a real mod in the dev runs, so `runClient` and
`runServer` here *do* exercise genuine MCA behaviour. The gate remains anyway, for the reason Spec
Appendix D actually gives: "production verified" means the built jars were tested in a production-style
instance, not that compilation and unit tests passed. There is no reobfuscation step to worry about any
more — `build/libs/mcareputation-0.6.5.jar` *is* the artifact that ships.

## What has passed so far

| Gate | Status | Evidence |
|---|---|---|
| Phase 0 audit and reconciliation | ✅ | [IMPLEMENTATION_NOTES.md](IMPLEMENTATION_NOTES.md) |
| MCA 7.7.36-beta.3 signature confirmation | ✅ | `javap` over the pinned `mca-neoforge` jar; every consumed signature present and compatible (IMPLEMENTATION_NOTES §2.1) |
| MCA: Reputation compiles and unit tests | ✅ | **1,023 tests collected, 1,020 passed, 0 failures, 3 skipped** at `0.6.5`, measured via `cleanTest build` on this branch (the 1.20.1 Forge baseline before the port was 255). The 3 skips are `GoldenSavedDataTest#regenerateTheFixture()` (runs only under `-Dmcareputation.regenerateFixtures=true`) and `TownsteadBindingProbeTest`'s two published-artifact checks (`thePublishedArtifactMatchesItsPins()`, `theVendoredApiJarIsThePublishedApiPackageByteForByte()`, requiring `-Pmcareputation.townstead.published`). |
| Golden 1.20.1 saved data loads under 1.21.1 | ✅ | `GoldenSavedDataCompatibilityTest` against three fixtures written by the unmodified Forge serializer: the format-1 file (migrated through both steps on load), the Forge 0.5.0 format-2 file (migrated 2 → 3), and the Forge 0.6.0 format-3 file — loaded with nothing to migrate, its frozen profile subunits and credit counters asserted exactly, and its SHA-256 pinned so a local regeneration cannot quietly replace the evidence |
| Config keys and defaults unchanged | ✅ | `ConfigParityTest` pins both key sets and both filenames exactly; 0.5.0's two additions (`limits.receiptRetentionTicks`, `integration.coreAuthorityUndeclaredKinds`), 0.6.0's eight `[profiles]` keys (four COMMON, four CLIENT), 0.6.2's `integration.enableTownsteadIntegration`, 0.6.3's `display.reputationButtonCorner`, and 0.6.5's `integration.enableCorpsesIntegration` are pinned there and documented in CONFIG.md |
| No Forge or relocated-MCA reference survives | ✅ | `NeoForgePortLintTest` (source, 19 idioms) + `OptionalClassloadTest` (bytecode) + `checkJarContents` (packaged bytecode) |
| Dedicated-server safety of the packet seam | ✅ | `ClientPacketSinkTest` + a bytecode assertion that no class under `network/` names a client type |
| MCA: Quests compiles and regression suite | ✅ | **331 tests, 0 failures**, with `compat/reputation/**` compiled against this port for the first time |
| MCA: Conversations compiles and regression suite | ✅ | **537 tests, 0 failures**, with `compat/reputation/**` compiled and the optional dependency entry restored |
| Shipped jar contains no shaded companion classes | ✅ | `checkJarContents`, run as part of `build` |
| No mixins to lint | ✅ | the mod ships none; asserted by `OptionalClassloadTest` and `checkJarContents` |
| Save format 1 → 2 migration | ✅ | `SavedDataMigrationTest` over the checked-in format-1 fixture: receipts recovered, legacy supersessions made terminal, idempotent on a second run, no score moved — and still run *before* the 2 → 3 step when a format-1 file arrives, asserted separately |
| Save format 2 → 3 migration and enrichment | ✅ | `ProfileEvidencePersistenceTest`: profiled public incidents stubbed and nothing else, the adopted clock, enrichment idempotent across two runs and across an interruption mid-cursor, an unwritten pass repeated harmlessly, deferral while the registries are unpublished, and a ledger with no profile content still serializing byte-identically to format 2 |
| MCA profession getter audited against the pinned jar | ✅ | `javap` over `mca-neoforge-7.7.36-beta.3+1.21.1.jar`: `public net.minecraft.resources.ResourceLocation getProfessionId()` on `net.conczin.mca.entity.VillagerEntityMCA`. Re-checked on every `check` by `McaBinaryAbiTest` (optional tier) and resolved at runtime by `McaTraitFallbackTest` |
| Compile-only API jar still links for an outside consumer | ✅ | `verifyApiJar` (68 classes, every export present, no resources) + `verifyApiJarLinks` (a consumer compiled against the api jar **alone**) + `verifyApiJarLinkage` (a 0.5.0-era consumer compiled against the `b70f320` api jar and run against today's classes) |
| A save from a future format is not rewritten | ✅ | `SavedDataTest` / `GoldenSavedDataTest`: the store latches read-only, `setDirty` is inert, and the original bytes are written back verbatim |
| Protocol version moved with the wire format | ✅ | `"5"` → `"6"` for 0.6.0's profile subpayload, asserted by nothing automatic — the registrar compares by equality, so the pairing gates in §1 below are the only real check. Note the Forge line went `"4"` → `"5"` for the same release; the two lineages are separate and were never wire-compatible |
| Production runtime matrix | ⬜ | **this document** |

### What the automated tests now pre-cover

The pre-release review and the 1.21.1 port added suites that pre-cover parts of this matrix, which
narrows — but does not replace — the manual pass:

- **§2 functional scenarios (partially):** the whole `ReputationService` transaction — ordering,
  dedupe, unwitnessed drop-vs-retain, listener/mirror containment, set/add exactness at the clamp,
  tier high-water seeding, and legacy-import dry-run purity and events (`ReputationServiceTest`);
  pruning at the clamp and cap-sweep behaviour (`PruningTest`, `SavedDataTest`).
- **§3 exploit resistance (partially):** dedupe replay, resolution replay/ratchet
  (`ReputationServiceTest`, `ResolutionTest`, `DedupeTest`); snapshot request pacing and timeout
  (`RequestThrottleTest`); packet bounds on **both** encode and decode, including rejection one over
  every limit (`SnapshotPacketTest`).
- **§1 static checks (partially):** command-tree parsing incl. the `/mcarep` redirect and the
  community argument type (`CommandTreeTest`); two-way lang parity (`LangParityTest`); shipped
  content and validator severities (`ContentValidationTest`).
- **World migration (partially):** the saved-data half is covered by the golden fixture. What is
  *not* covered is the vanilla world upgrade around it — chunk conversion, MCA's own data, and the
  interaction between the two. §2 below still gates the release.

Installation-combination testing, in-game combat attribution, UI behaviour, performance, and log
review remain manual-only and still gate the release.

### Dev-run evidence, 2026-09-16 (not production certification)

Recorded because 1.21.1 dev runs do load real MCA, and *only* as dev-run evidence: no gate below is
ticked by it, and the production runtime matrix is still `⬜`.

Branch `neoforge/1.21.1` @ `fc85759`, the post-rebase head (the 0.6.0 layer on top of the owner's
pushed 0.5.0 port `b70f320`). MCA: Reputation 0.6.0 + MCA `7.7.36-beta.3+1.21.1` + NeoForge
`21.1.249`. Commands were driven over RCON because `JavaExec` stdin is not wired.

**Reputation alone** (`runServer` at `fc85759`, ModDevGradle `run-server/`):

- Mod list: `mcareputation` 0.6.0, MCA `7.7.36-beta.3+1.21.1`, NeoForge `21.1.249`. No mixin apply
  failure.
- `mcareputation ready (API v2)`;
  `MCA integration active: mca 7.7.36-beta.3+1.21.1 (package root net.conczin.mca)` with no
  reduced-interpretation `WARN`, so every optional member including the profession getter resolved.
- `profile generation 1: 7 facet(s), 1 recognition ladder(s), 9 incident profile(s), 6 credit polic(y/ies)`;
  `Done (1.621s)`; clean stop.
- `mcareputation debug integrations` → api version 2, 0 authorities, all six kinds detected
  natively. `mcareputation debug profilemigration` → coverage complete, format v3.
- Logs: `scratchpad/final-runServer-reponly.log`, replies `scratchpad/rcon-replies-reponly.txt`.
- `runClient` (Reputation only): title screen reached, full reload including `mod/mcareputation` and
  all atlases, 90 s soak, no crash report and no `mcareputation` exception; the only `ERROR` is the
  host's missing `libflite.so` narrator native. **No in-screen check was performed**, so §2's UI rows
  are untouched. Log: `scratchpad/final-runClient-reponly.log`.

**Suite handshake** (`runServer` with the three companion jars dropped into untracked
`run-server/mods/`, removed afterwards):

- Mod list: MCA: Conversations `1.7.2+1.21.1`, MCA: Crime `0.7.3`, MCA: Quests `1.6.6`,
  MCA: Reputation `0.6.0`, MCA `7.7.36-beta.3+1.21.1`, NeoForge `21.1.249`. No dependency errors, no
  exceptions, no extra library mods; `Done (1.797s)`.
- Binding lines: `MCA: Crime — MCA: Reputation detected (API v2)`;
  `[MCA: Quests] MCA: Reputation detected; village standing, tiers, and titles now delegate to it`;
  `[MCA: Conversations] MCA: Reputation detected; villagers now take public standing into account`;
  `MCA: Crime — MCA: Reputation capabilities: api v2 enabled=true delivery=true receipts=true supersede=true bound_resolution=true profiles=profile_snapshot_v1,speaker_profile_v1,repeat_credit_v1,profiled_delivery_v1,profile_change_v1`;
  `'MCA: Crime' registered as a core incident authority`, with mirrors `MCA: Crime village standing`
  and `mcaquests:fallback-store` and import provider `mcaquests:legacy-reputation`; on stop
  `'MCA: Crime' withdrew its core incident authority`.
- Data: `loaded 27 incident type(s), 2 tier ladder(s), 9 title(s)`; `profile generation 1: 7
  facet(s), 1 recognition ladder(s), 18 incident profile(s), 8 credit polic(y/ies)`.
- Command replies: `mcareputation debug integrations` → api version 2, `quests=true
  conversations=true crime=true`, 1 authority (MCA: Crime), `MCA_VILLAGER_ASSAULT` /
  `MCA_VILLAGER_KILL` claimed by MCA: Crime with native detection off and the other four native;
  `mcareputation debug authorities` → both kinds `claimed by MCA: Crime (declared, canDeliver=true)`;
  `crime debug integrations` → reputation `installed=true enabled=true state=ready` (authority held),
  api v2 with all five profile strings, mca quests `state=ready`, outbox `pending=0 dead=0`;
  `mcaquests compat status` → MCA fully available (`net.conczin.mca`). Conversations'
  `conversations chat status` reply was truncated by the minimal RCON client (a test-tool
  limitation); its binding is evidenced by the log line above.
- Logs: `scratchpad/final-runServer-suite.log`, replies `scratchpad/rcon-replies-suite.txt`.

What these runs did *not* exercise: in-screen behaviour, the §1 row 12 protocol-6 handshake refusal
against a 0.5.0 client, a real format-2 world upgrade with enrichment (the server had no players and
no world history), and a player actually earning recognition or facets with a companion condition
firing in-world.

## Building the artifacts

Build this repository **first** — both companions compile against its class output:

```bash
cd MCAReputation_1.21.1   && ./gradlew build
cd ../MCAQuests_1.21.1    && ./gradlew build
cd ../MCAConversations_1.21.1 && ./gradlew build
```

Java 21 is required; the foojay toolchain resolver provisions it if `JAVA_HOME` is older. Take the
jars from each `build/libs/` — they are the distributable artifacts as built, with no reobfuscation
step. Record the exact filenames and hashes below.

| Artifact | File | SHA-256 |
|---|---|---|
| MCA: Reputation | `mcareputation-0.6.5.jar` | `61f0308e09a44ded22bf1a65316c7722c630c156b92a6815165167f6ae2aa13e` |
| MCA: Reputation API jar | `mcareputation-0.6.5-api.jar` | `1f06c801c351ebadd78c2ed706a22421f4d879e2c782df2ad7b9720c06f5e1ce` |
| MCA: Quests | `mcaquests-1.1.0.jar` | (to be recorded) |
| MCA: Conversations | `mcaconversations-neoforge-2.0.0+1.21.1.jar` | (to be recorded) |
| MCA Reborn | `mca-neoforge-7.7.36-beta.3+1.21.1.jar` | `de4763d34a41cb84ffa392b87cdb23191beddda2323b56552a1a2fcd7c436fc3` |

Environment to record with the results: Minecraft `1.21.1`, NeoForge `21.1.249`, Java `21`, plus the
tester and date.

---

## 1. Installation combinations

Every row must reach the main menu, load a world, and produce no ERROR attributable to these mods.

| # | Combination | Client | Dedicated server | Notes |
|---:|---|:---:|:---:|---|
| 1 | NeoForge + MCA + Reputation | ⬜ | ⬜ | the baseline row |
| 2 | NeoForge + Reputation, **no MCA** | ⬜ | ⬜ | must be a clean "missing required dependency: mca" from the loader, never a linkage crash |
| 3 | MCA + Quests only | ⬜ | ⬜ | must behave exactly as it does without Reputation |
| 4 | MCA + Conversations only | ⬜ | ⬜ | must behave exactly as it does without Reputation |
| 5 | MCA + Reputation + Quests | ⬜ | ⬜ | |
| 6 | MCA + Reputation + Conversations | ⬜ | ⬜ | |
| 7 | MCA + Quests + Conversations, no Reputation | ⬜ | ⬜ | |
| 8 | MCA + all three | ⬜ | ⬜ | |
| 9 | MCA + all three + FTB Quests stack | ⬜ | ⬜ | |
| 10 | Dedicated server + matching clients for 5–9 | — | ⬜ | |
| 11 | 0.5.0 dedicated server + **0.4.1** client, and the reverse | — | ⬜ | must be refused at the handshake on `PROTOCOL_VERSION` (`"5"` vs `"4"`), never a join followed by a snapshot decode error |
| 12 | 0.6.0 dedicated server + **0.5.0** client, and the reverse | — | ⬜ | must be refused at the handshake on `PROTOCOL_VERSION` (`"6"` vs `"5"`). This is the 0.6.0 pairing gate and the one row the profile subpayload makes load-bearing: a 0.5.0 client that completed the handshake would read the new profile panes as the tail of a `SelectedDetail` it thinks it understands |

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
| **Lethal-hit event order (port-critical)** | `LivingDamageEvent.Post` must fire **before** `LivingDeathEvent` for a lethal player hit. The fold/link/rollback algorithm depends on seeing the precursor assault before the death transaction. If this environment fires them the other way round, the death handler must be refactored to derive the lethal assault atomically — do not accept −48 where −40 is intended | ⬜ |
| Mitigated chip damage | A hit fully absorbed by armour or enchantments records **no** deed: the threshold is compared against `getNewDamage()`, the health actually lost | ⬜ |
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
| **Standing screen: profile header** | Two new lines above the ledger — how well known the player is in the selected village, and what for, in the recognition ladder's own words. Neither appears for a village nobody has interacted with | ⬜ |
| **Standing screen: Details expansion** | A `Details` button beside the village arrows, collapsed on every open, expanding to at most eight facet rows inside the scrollable list. Keyboard-reachable and narrated; expanding sends no packet | ⬜ |
| **Standing screen: selection change clears the profile** | Turning a page or selecting another village blanks both profile lines and hides the Details button until the reply lands — never shows the previous village's traits under the new name | ⬜ |
| **Standing screen: observer pane** | Opened from a villager, the screen also says what *that villager* knows the player for. A villager inside its own rumour delay says it has heard nothing; its pane is never silently the village's wider view | ⬜ |
| **Profile labels come from the server's pack** | On a dedicated server, edit a facet's `name` in the server's datapack only, `/reload`, and reopen the screen: the client shows the **server's** word, not the one it shipped with | ⬜ |
| **Repeat credit** | Rescue the same village's villagers repeatedly: the shipped schedule pays 100% / 100% / 50% / 25% / 0% across a 14-day window, and rotating beneficiaries lowers the ceiling rather than resetting the allowance | ⬜ |
| **Wrongdoing is never discounted** | Repeat an adverse deed: every instance costs its full authored amount, whatever the repetition | ⬜ |
| **Facet-aware opinion** | Two villagers with identical knowledge but different MCA personalities report different opinions of the same player, within `maxFacetOpinionAdjustment`; what reaches a Conversations Trust/Respect check stays inside ±8 | ⬜ |
| **Profiles switched off mid-world** | `enableProfiles=false`, `/reload`: the screen's profile lines disappear, the ledger and standing are untouched, and nothing is deleted. Play for several in-game days, switch it back on, `/reload`: no burst of catch-up fading, and `/mcareputation debug profile` shows the frozen interval was not charged | ⬜ |
| **Legacy enrichment** | On a world upgraded from 0.5.0, `/mcareputation debug profilemigration` reports coverage `migrating` with a cursor, then `partial_legacy` once the periodic sweep finishes. An old rescue then shows recognition and bravery, and an old killing shows recognition and violence but nothing evaluative | ⬜ |
| **Retention protects profile evidence** | Fill one community's ledger to its cap with records still holding live profile evidence: the next deed is refused with a capacity reason rather than pruning the evidence, and the same ledger prunes and admits again once a lifetime expires | ⬜ |
| **The four new debug commands** | `debug profile`, `debug credit`, `debug profileincident`, `debug profilemigration` all answer at permission 2 and are refused below it. Running `debug profile` twice in a row must not move any figure it prints — it is an inspecting read | ⬜ |
| Second login after migration | Nothing is added again | ⬜ |
| Remove Reputation | Quests reads its mirrored fallback; standing is what it was | ⬜ |
| Reinstall Reputation | Canonical data resumes; no duplication | ⬜ |

## 2b. World migration from Minecraft 1.20.1

New for the NeoForge port, and the row most worth doing carefully: the golden fixture proves the
serializer round-trips, but only a real world proves the serializer runs on the data a real world
actually contains, in the presence of vanilla's own chunk upgrade and MCA's own saved data.

**Use a copy. Back up the copy.** The vanilla upgrade is one-way; there is no going back to 1.20.1.

| # | Step | Result |
|---:|---|:---:|
| 1 | On 1.20.1, record scores, tiers, titles and a few representative incidents for at least two players and two villages — including two villages with the same numeric id in different dimensions | ⬜ |
| 2 | Copy the world, then back up the copy separately | ⬜ |
| 3 | Open the copy in the 1.21.1 / NeoForge instance and let the vanilla world upgrade run | ⬜ |
| 4 | Reputation saved data loads exactly once, with no "future format" warning and no corruption-containment log line | ⬜ |
| 4b | The save is now format 3, with pre-upgrade profiled deeds marked for enrichment; after a few minutes of play `/mcareputation debug profilemigration` reports the pass finished and coverage `partial_legacy`. No score, tier, or title moved at any point | ⬜ |
| 5 | Every score, dimension/village id, title, incident, status, context, witness set, dedupe entry and tier high-water mark matches step 1 | ⬜ |
| 6 | Trigger one new deed, save, exit **fully**, restart, and confirm both the old and the new state persist | ⬜ |
| 7 | Rename a village; the cached display name updates while the community identity (and therefore the standing) does not | ⬜ |
| 8 | Repeat steps 3–6 on a brand-new 1.21.1 world, to catch initialisation paths that existing data hides | ⬜ |
| 9 | Confirm the existing `mcareputation-common.toml` and `mcareputation-client.toml` were read as-is, with no keys reset to defaults | ⬜ |

If step 5 shows a reset, **stop and restore the backup** rather than playing on. Reputation is written
on the same autosave path as MCA's own village data; a reset is a symptom to diagnose, not to accept.

---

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
| Protocol mismatch | An old client against a new server (or vice versa) needs a real handshake; `PROTOCOL_VERSION` moved `"5"` → `"6"` on this branch this release (the Forge line moved `"4"` → `"5"`). The payload registrar compares the string by equality and nothing else, so this pairing is the only real check that the bump was made at all — run a 0.5.0 client against a 0.6.0 server and confirm it is refused at the handshake rather than joining and mis-reading a snapshot | ⬜ |
| Sleeping witnesses | This mod's basic visual witness resolver does not explicitly exclude sleeping villagers. Verify event wake ordering; a directly harmed victim who wakes should still know the act even if third-party sleeping observers should not | ⬜ |
| Cure identity | Verify curer/converted-entity identity survives the actual MCA conversion chain, chunk unload, re-infection/re-cure, and an offline curer | ⬜ |
| Raid victory timing | Verify hero-effect/raid-victory timing, raid state, player position, multiple defenders, and that a duplicate effect application does not double-credit | ⬜ |
| Rescue attribution | Verify real rescue vs. incidental mob kill vs. repeated staged combat, projectile/pet attribution, and two players present; credit once, with the bounded cooldown holding | ⬜ |
| MCA reflection binding, per supported MCA line | `McaReflect` resolves MCA by name at runtime; verify against production names/remapping for every MCA build the release actually claims to support, not just the one used in development | ⬜ |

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

The Forge branch's §8, on this loader (`docs/TOWNSTEAD.md`, `docs/PORT_PARITY.md`). This branch has no §7:
the Forge 0.6.0 profile track was never carried into this file, which is older than 0.6.2 and recorded as
such in `docs/PORT_PARITY.md`. Headless NeoForge 21.1.250 dedicated-server boots were run on 2026-11-01 with
the final 0.6.2 jar and MCA 7.7.36-beta.3. **No NeoForge Townstead 0.8.0 is published, nor the MCA 7.7.37
it pins**, so every row that needs Townstead 0.8 is blocked rather than open; the jar to run them with does
not exist yet.

| Item | How | Status |
|---|---|:---:|
| Townstead without api.v1 is unsupported, not a crash | Reputation, MCA, the published Townstead 0.7.6 (with Patchouli 1.21.1-93): the start line and `debug townstead` report it unsupported, naming the missing `api.v1` class, with API generation 2; `validate` passes; clean stop | ✅ |
| Switch off | Restart on the same world with `enableTownsteadIntegration=false`: the start line says Townstead's deeds are refused, and `debug integrations` shows `townstead=false` | ✅ |
| Absent path | Without Townstead: `debug townstead` says not installed; no Townstead linkage | ✅ |
| Full suite, no ordering cycle | Quests 1.8.2, Conversations 1.8.2, Crime 0.8.0 (GeckoLib 4.8.3) and Mob Compatibility 0.3.0 for NeoForge, with Townstead 0.7.6: start and stop cleanly; Crime claims assault and killing; no Reputation warning | ✅ |
| Adapter binds a NeoForge Townstead 0.8 and reports capabilities | As the Forge §8 row: api.v1 1/2, five server capabilities, the dialogue entry unavailable with its reason | ⛔ blocked |
| One set of subscriptions per world, across `/reload` and a restart | As on Forge | ⛔ blocked |
| Townstead's three definitions load | `validate` reports Townstead's three incidents (0.7.6 ships none) | ⛔ blocked |
| The published jar against the pins | `-PtownsteadPublishedJar=<jar>` runs `TownsteadBindingProbeTest`'s published-artifact checks; `extractTownsteadApi` then replaces the source-built api.v1 jar | ⛔ blocked |
| MCA 7.7.37 | Re-audit `McaReflect` against the MCA Townstead 0.8.0 pins for NeoForge (`mca_version`, `mca_jar_sha256`) | ⛔ blocked |
| One reported building, one deed | As the Forge §8 row | ⛔ blocked |
| Re-report, rescan, restart | As on Forge | ⛔ blocked |
| Switch refuses a real deed | As on Forge | ⛔ blocked |
| Gossip names the building | As on Forge | ⛔ blocked |
| A removed building type | As on Forge | ⛔ blocked |
| Standing after Townstead's dialogue | As on Forge | ⛔ blocked |
| Second world in one JVM | As on Forge | ⛔ blocked |

## Sign-off

| | |
|---|---|
| Tested by | |
| Date | |
| MCA versions | |
| Result | |
