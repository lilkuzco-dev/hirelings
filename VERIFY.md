# Hirelings verification

Date: 2026-08-15. Target: Minecraft 26.2, Fabric Loader 0.19.3,
Fabric API 0.157.0+26.2, Loom 1.17, Gradle 9.5.1, JDK 25.

## Build and launch

- `./gradlew clean build` — PASS with deprecation lint enabled and zero warnings.
- Dedicated server — PASS. Recipes, advancements, entity registration, and all eight
  biome spawn modifications load; startup reaches `Done` and shutdown is clean.
- Client — PASS. Hirelings initializes through renderer registration, resource
  reload, item-atlas creation, sound startup, and the title screen without a mod
  error or crash.
- Pack inspection — PASS. The remapped JAR contains common/client classes, metadata,
  translations, item definition/model, recipe/advancement, and both data tags.

## Client render gate

Re-run on 2026-08-18 with `./gradlew runGametest` after adding the permanent client
render battery:

- Five workers rendered in-camera on the player model with complete skin and correctly
  posed overlay layers — PASS. No invisible entity, missing texture, or detached limb;
  archived in [`docs/worker_lineup.png`](docs/worker_lineup.png).
- The Help Wanted Notice rendered in hand, in the hotbar, and in the inventory — PASS;
  archived in [`docs/help_wanted_inventory.png`](docs/help_wanted_inventory.png).
- The client gametest completed successfully. Log errors were limited to the dev
  launcher's expected unauthenticated Mojang/Realms requests and graphics-driver option
  warning; no Hirelings exception, resource error, or render assertion occurred.

## Release and shared-pack gate

- GitHub release `v0.1.0` published with `hirelings-0.1.0.jar` built from tagged commit
  `c35da35`; release asset SHA-512:
  `c2799f6be7e57839c676df24695d12d7d7ab966f363e9ade312fb445365d49787fe079d4dc5165e28216ff4bf152af7b912a8e7983c1195dd7b510aa5f209de5`.
- The committed installer manifest ships that exact URL and hash on both client and
  server sides.
- `tools/postship-check.sh` — PASS on 2026-08-18: client sync installed Hirelings,
  convergence was a zero-change plan, the independent direct-jar hash table was clean,
  and the complete 52-jar client set passed load compatibility.

## Rail builder 0.2.0 gate

Re-run on 2026-08-18 with JDK 25 against Minecraft 26.2:

- `./gradlew clean test runGametest` — PASS. Five route-planner tests cover cardinal
  X-then-Z routing, endpoint inclusion, powered-rail cadence, legal slopes, and route
  rejection limits.
- `./gradlew runServer` — PASS. The dedicated server loaded Hirelings 0.2.0, recipes,
  advancements, and biome modifications, reached `Done`, and shut down cleanly.
- A real worker was hired, assigned through `/hirelings rail start` and
  `/hirelings rail end`, and built an 11-rail route from exact chest supplies — PASS.
  Powered rails and adjacent redstone torches were placed at indices 0 and 8.
- The same worker was assigned a second route with the depot chest empty — PASS. It
  returned to the start, reported `waiting_for_materials`, placed no rail, and remained
  assigned.
- The chest was replenished without issuing another worker command — PASS. The worker
  withdrew the new supplies, completed all nine rails, announced completion, returned
  to idle, and cleared its finished route state. A deliberate one-block foundation gap
  was filled with exactly one cobblestone from the depot before its rail was placed.
- The completed parallel routes, powered rails, torches, chest, and worker render
  correctly in [`docs/rail_builder_routes.png`](docs/rail_builder_routes.png).
- Client logs contained only the known dev-launcher Mojang authentication and graphics
  option warnings; there was no Hirelings exception, missing resource, or assertion.
- GitHub release `v0.2.0` published from tagged commit `671c16b`. The independently
  downloaded `hirelings-0.2.0.jar` is 68,653 bytes with SHA-512
  `9e1195b5b26a955af5b934275b47b7bf422e32dfb22716f25f03fd38c132241889742fd76f2688551e6aae0c47c2896e97de10da01ac6aa8916a040639971366`.
- The shared installer manifest now resolves that exact release on both sides.
  `tools/postship-check.sh` — PASS: the real client was updated, convergence produced
  a zero-change plan, the independent direct-JAR hash table was clean, and all 52
  client mods passed the load-compatibility gate. Client backup:
  `/Users/jessehagy/Library/Application Support/minecraft/mods-backup-20260818-124714`.

## Automated live-world battery

The battery used Carpet fake players only as a test driver; Carpet is not a runtime
dependency of the production mod.

- Help Wanted Notice placement and entity persistence — PASS.
- Survival hiring — PASS; exactly eight emeralds are consumed.
- Job assignment and owner-only access — PASS; a second player cannot reassign the
  worker or collect its inventory.
- Mining — PASS; a reachable diamond ore is broken and one diamond is stored.
- Farming — PASS; mature wheat is harvested, replanted at age zero, and net drops are
  stored.
- Fishing — PASS; a standard one-block-lower shoreline is selected and a cod is
  stored. Both same-level constructed shores and normal lake/river shores are
  supported.
- Hunting — PASS; an adult cow inside the work area is killed and beef/leather are
  collected.
- `mob_griefing=false` — PASS; both ore and mature crop remain unchanged.
- Inventory collection and death handling — PASS; sneak interaction transfers all
  carried stacks and carried contents drop when the worker dies.
- Save/restart — PASS; owner, job, home, and a mixed inventory survive a clean full
  server restart.
- Status and recall commands — PASS; two recalled workers use separate supported,
  collision-free positions and update their homes.
- Defensive persistence — PASS; invalid owner UUID data loads as an unhired worker
  instead of crashing the world.

## Intentional boundaries

Workers do not force chunks to stay loaded. Miners target exposed/reachable tagged
ores rather than digging arbitrary tunnels, preventing uncontrolled excavation and
unbounded pathing. Commands report and recall only workers loaded in the player's
current dimension.

## Rail tunnel 0.3.0 gate

Run on 2026-08-18 against Minecraft 26.2:

- `./gradlew clean test runGametest` — PASS, including all five route-planner tests
  and the existing exact-supply and empty-depot recovery scenarios.
- `./gradlew runServer` — PASS. The dedicated server loaded Hirelings 0.3.0, reached
  `Done`, saved all dimensions, and shut down cleanly.
- A worker encountered a three-block-deep stone barrier eleven blocks wide and eight
  blocks tall — PASS. It excavated all 75 required blocks across three consecutive
  route faces, producing an exact 5-wide by 5-high bore centered on the floor rail.
- Every block in all three tunnel cross-sections was asserted after completion; the
  center-floor cells were rails and the remaining 72 cells were air — PASS.
- Tunnel progress uses a persisted route-step marker and keeps the center-floor block
  until the rest of a face is clear, allowing interrupted faces to resume safely.
- Block entities, unbreakable blocks, existing rails, redstone torches, and fluids are
  protected. Tunneling respects `mob_griefing`, and spoil remains at the worksite.
- The finished tunnel was visually inspected and archived in
  [`docs/rail_builder_tunnel.png`](docs/rail_builder_tunnel.png).
- GitHub release `v0.3.0` published from tagged commit `8ac8d1d`. The independently
  downloaded 72,132-byte JAR has SHA-512
  `62aa5211a322e92693f1191d12180065ad9c45d281333bcd196861470e8c7fc2d7d5b0db24e269f0fb5bc57919e7202b6f5cb8fb8bb5c61ca2236de73e9e2572`.
- The shared both-sides manifest now resolves that exact release.
  `tools/postship-check.sh` — PASS: client sync, zero-change convergence, independent
  direct-JAR hashes, and the complete 52-mod load-compatibility gate all passed.
  Client backup: `/Users/jessehagy/Library/Application Support/minecraft/mods-backup-20260818-131421`.

## Security workers 0.4.0 gate

Run on 2026-08-18 against Minecraft 26.2:

- `./gradlew clean test build` — PASS from pushed release commit `6f4c4ce`.
  The production JAR contains the common hostility mixin, security patrol AI, client
  armor renderer, and version `0.4.0` metadata.
- `./gradlew runGametest` — PASS on the exact committed release source. In survival,
  a hired guard accepted a shield, diamond sword, and all four diamond armor pieces;
  every supplied stack was consumed and equipped in the expected slot.
- A newly summoned husk selected a worker without first being attacked — PASS. The
  security worker independently acquired and killed that hostile while both workers
  remained alive. A forced same-owner worker target was cleared before an allied
  attack, verifying the friendly-fire guard.
- Equipped armor, weapon, and offhand shield rendered together without missing or
  detached layers — PASS; visually inspected and archived in
  [`docs/security_worker.png`](docs/security_worker.png).
- Dedicated server startup — PASS. The common mixin applied under the server
  environment, Hirelings initialized, the server reached `Done`, and shutdown saved
  all dimensions cleanly.
- GitHub release `v0.4.0` published from tagged commit `6f4c4ce`. The independently
  downloaded 81,261-byte `hirelings-0.4.0.jar` is byte-for-byte identical to the clean
  build and has SHA-512
  `9bed9aee839eff250b6b7f959683a86753aaed5994927fbfbcce0d7c30e2f511aa5d57bc0070bede186559fb74c40d1dac23ae5b29c1ae98df2fdacf5081d27e`.
- The pushed shared manifest ships that exact release on both client and server.
  `tools/postship-check.sh` — PASS: the real client was updated, convergence produced
  a zero-change plan, all direct-JAR hashes matched, and the complete 52-mod client
  set plus 107 bundled components passed load compatibility. Client backup:
  `/Users/jessehagy/Library/Application Support/minecraft/mods-backup-20260818-132643`.

## Player-rate tunnel mining 0.5.0 gate

Run on 2026-08-18 against Minecraft 26.2:

- `./gradlew clean test build` — PASS from pushed release commit `be3c604`.
- `./gradlew runGametest` — PASS on the exact tagged release source. A stone pickaxe
  left all 75 barrier blocks intact through the first five mining ticks, then removed
  the first block within the normal player interval; tunnel blocks are no longer
  destroyed instantly.
- Replacing that tool with an Efficiency V diamond pickaxe preserved the enchantment
  and supplied the worker with the expected +25 mining-efficiency attribute — PASS.
  The completed tool had taken durability damage, was stored instead of deleted, and
  was automatically re-equipped with the same damage on the next rail route.
- Mining now uses the player survival calculation for tool destroy speed, correct-tool
  penalties, Efficiency, haste/fatigue, block-break speed, submerged mining speed, and
  the airborne penalty. Normal tool-derived drops, Fortune/Silk Touch behavior,
  durability, swing animation, and block-crack stages are retained.
- The in-progress capture was visually inspected: the full wall remained intact at
  the timing checkpoint and the worker visibly held its stone pickaxe. The completion
  capture showed the exact 5-wide by 5-high bore and finished rail line.
- Dedicated server startup — PASS. Hirelings 0.5.0 initialized, the server reached
  `Done`, and an exact-session `stop` saved all dimensions and exited cleanly.
- GitHub release `v0.5.0` published from tagged commit `be3c604`. The independently
  downloaded 86,706-byte `hirelings-0.5.0.jar` is byte-for-byte identical to the clean
  build and has SHA-512
  `c359d690e1ef153967ee3005044d930c92cde7f939a1c130a7ec1d0aebe3ab5a86efb54c6eae78b0a4d986252825b33d943b6f9761fe046c55d2c7d70f778cdc`.
- The pushed shared manifest ships that exact release on both client and server.
  `tools/postship-check.sh` — PASS: the real client was updated, convergence produced
  a zero-change plan, all direct-JAR hashes matched, and the complete 52-mod client
  set plus 107 bundled components passed load compatibility. Client backup:
  `/Users/jessehagy/Library/Application Support/minecraft/mods-backup-20260818-134206`.

## Working-tree recovery and health check — 0.6.0 (2026-08-20)

During a folder-wide audit, **33 of this repo's 50 committed files were missing from the
working tree** — the whole of `src/main/java`, the client renderer, every resource, the
build files and the gradle wrapper. Seventeen files survived.

### What did it

Unknown, and worth saying so rather than guessing. What the evidence rules out:

- **Not a git operation.** The reflog holds nothing but commits — no checkout, no reset,
  no clean, no rebase.
- **Not lost work.** `git status` showed 33 deletions and *nothing else*: zero modified
  files, zero untracked files outside `build/`, `.gradle/`, `run/` and `logs/`. Absence
  only, with no new content anywhere. Nobody had work in flight here to destroy.
- **Not lost from history.** `HEAD` was `c922cba`, matched `origin/main` exactly, and
  origin held all 50 files.

The surviving files were last modified 2026-08-18 and 2026-08-19, so nothing wrote to this
tree today; the directory mtime moved but the files in it did not.

### Recovery, and proof it is the real thing

`git restore -- .` — 50/50 tracked files back, working tree clean.

That the files came back is not the same as the mod being intact, so it was rebuilt from
the restored source and compared against the jar that is actually published and deployed:

```
node ../tools/jar-compare.js ~/…/mods/hirelings-0.6.0.jar build/libs/hirelings-0.6.0.jar
  69 entries vs 69 entries
jar-compare: IDENTICAL
```

Byte for byte. The recovered tree is exactly the source that built 0.6.0.

### Health check on the recovered tree

- `./gradlew test` — **BUILD SUCCESSFUL**, `RailRouteTest` 5 tests, 0 failures, 0 errors. ✅
- `./gradlew runGametest` — **BUILD SUCCESSFUL in 1m 16s**, 7 frames. ✅
- **Frame read** (rule 9): `0000_hirelings_worker_lineup` — five workers render with their
  skins, models and held items intact. Nothing missing, nothing magenta. ✅
- Remaining frames produced and legible: `help_wanted_hotbar`, `help_wanted_inventory`,
  `completed_rail_routes`, `tunnel_break_progress`, `5x5_rail_tunnel`, `security_worker`.

### Deployed state

`hirelings 0.6.0` is in `mods.json`, hashes to `49c3f4e11fd7dd1a…` on the server, and
initialised in the boot log with zero errors. The published release was never at risk — the
damage was confined to this working tree.
