# Hirelings

A Fabric mod for Minecraft 26.2 that adds persistent, player-hired workers.

## Getting a worker

Craft a **Help Wanted Notice** from one paper and one emerald, then place it on a
block with two blocks of clear space above it. An available worker will arrive.
Workers also spawn rarely in temperate overworld biomes. Give an available worker
**8 emeralds** to hire them.

When War Front is installed, a city citizen can also be recruited directly. Hold at
least **8 emeralds** and sneak-right-click the citizen. The citizen is removed from
the city's persistent population roster and becomes your hired worker; a normal
right-click still opens the citizen's market screen.

## Assigning work

Right-click a worker you own while holding:

- a pickaxe to make them a miner;
- a hoe to make them a farmer;
- a fishing rod to make them a fisher;
- a sword, axe, bow, or crossbow to make them a hunter; or
- a shield to make them a security worker; or
- a clock to make them idle.

The assignment position becomes the center of a 16-block work area. Miners collect
reachable, exposed blocks in `hirelings:worker_mineable`, which contains vanilla
ores by default. Farmers harvest and replant mature vanilla crops. Fishers use normal
lake, river, and constructed-pool shores. Hunters engage monsters and common adult
livestock inside their work area. Mining and farming respect `mob_griefing`.

Workers have a private 18-slot inventory and collect their job drops. Right-click
with an empty hand for status; sneak-right-click with an empty hand to collect their
inventory. Contents drop normally if a worker dies. Hired workers persist and idle
workers follow their employer.

### Security workers

Hostile mobs treat workers as enemies, and every worker fights back when attacked.
Security workers patrol their 16-block work area, prioritize mobs threatening nearby
workers, and proactively intercept any hostile mob inside the area. Once a worker is
assigned to security with a shield, right-click them with swords, axes, maces,
tridents, shields, or humanoid armor to equip that item. One item is consumed in
survival; replaced gear is returned to the player. Supplied equipment persists with
the worker and drops if the worker dies. Same-owner workers and their employer are
always treated as allies.

### Rail builders

Put one or more chests within four blocks of the intended first rail and stock them
with rails, powered rails, redstone torches, and support blocks. Supported foundation
materials are cobblestone, stone, dirt, and any vanilla planks. Then record the route:

1. Stand anywhere in the same dimension and run
   `/hirelings rail start <x> <y> <z>` for the first rail.
2. Run `/hirelings rail end <x> <y> <z>` for the last rail.

The owned, loaded worker nearest the start becomes the rail builder. Routes run along
X first and then Z, place powered rails with redstone torches every eight blocks, and
can rise or fall by at most one block per straight horizontal rail (corners remain
flat so the curved rail connects correctly). The worker adds foundation
blocks where the rail or torch needs support. When solid terrain blocks the route,
the worker excavates a tunnel five blocks wide and five blocks high, centered on the
rail with the track on the tunnel floor. A bare-handed rail builder breaks at normal
player hand speed. After assigning the route, right-click the rail builder with any
pickaxe to equip it without replacing the route; its material, Efficiency enchantment,
other enchantments, and durability are preserved and used exactly like the same tool
in a player's hands. Replacing a supplied pickaxe returns the old one, and completing
or leaving the rail job stores the tool in the worker's inventory; the next rail route
automatically re-equips it. Tunnel spoil drops at the worksite so the private inventory
remains available for construction supplies. Block entities,
unbreakable blocks, existing rails, and fluids are protected; the worker reports the
blocked coordinate and waits instead of destroying them.

If the next step lacks supplies, the worker returns to the start-side chests and waits.
Adding the missing materials makes construction resume automatically. Route assignment
and progress—including an unfinished tunnel face—survive world saves. A route may
contain up to 4,097 rails. Construction and tunneling respect `mob_griefing`.

## Commands

- `/hirelings status` lists your currently loaded workers.
- `/hirelings recall` safely recalls your loaded workers in the current dimension
  and makes the arrival point their new work center (rail builders retain their depot).
- `/hirelings rail start <x> <y> <z>` records the first rail coordinate.
- `/hirelings rail end <x> <y> <z>` assigns the route to the nearest owned, loaded
  worker.
- `/hirelings summon` creates an available worker and requires operator permission.

Like other mobs, workers only perform jobs while their chunk is loaded.

## Development

Requires JDK 25. Run `./gradlew clean build`; the remapped production JAR is written
to `build/libs/hirelings-0.6.0.jar`. Run `./gradlew runGametest` for the client render
battery; screenshots land in `build/run-gametest/screenshots/`. See `VERIFY.md` for
the release test record.
