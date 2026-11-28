# Ideomod

> *"This is an incomplete prototype for my vision of a vanilla++ style overhaul of Minecraft. The full vision is roughly outlined, as recorded by Claude, in the [design document](docs/dev/IDEOMOD_DESIGN.md).*
>
> *What exists so far mainly centres on Oddstone and on expansions to sticky blocks, flying machines, and moving blocks and contraptions in general."*
>
> — The Ideomancer

### Disclaimers

- The implementation and development of this mod was almost entirely handled and written by Claude, directed by me.
- Almost all textures were made by me, influenced by some vanilla textures. The Oddstone texture was generated with Stable Diffusion and cleaned up by Claude. The other Oddstone-family textures were generated algorithmically by Claude, using the same colour palette with Minecraft's textures as reference. The animated Oddstone portal texture was made by Claude; the Repulser and Attractor were moved onto the current Oddstone texture by Claude, keeping my original designs.
- This Repo was put together by Claude. The intro and Disclaimers were written by me.

**Status: work in progress.** This README describes the code on `main` as it is today. The last release, version 0.1.1, is on the [Releases page](https://github.com/Socratique/Ideomod-Public/releases) (put the jar in the `mods` folder of a Minecraft 1.20.1 Forge install); `main` has moved on since then (new recipes, the copper nugget, fixes, see [the changelog](docs/dev/IDEOMOD_CHANGELOG.txt)), so build it yourself for the latest. Things will change, and some parts are rough (see [Known rough edges](#known-rough-edges)).

| | |
|---|---|
| Minecraft | 1.20.1 |
| Loader | Forge 47.x (built against 47.4.10) |
| Mod version | 0.1.1 |
| Java | 17 |

![Every block the mod adds](docs/media/blocks.png)

## Contents

- [About the pictures](#about-the-pictures)
- [Building and running](#building-and-running)
- [Oddstone](#oddstone)
- [Odd Slime](#odd-slime)
- [Oddstone Repulser and Attractor](#oddstone-repulser-and-attractor)
- [Oddstone Portals](#oddstone-portals)
- [Hollowstone](#hollowstone)
- [The Machine Family](#the-machine-family)
- [Frames and Framed Blocks](#frames-and-framed-blocks)
- [Furnace Array](#furnace-array)
- [Smaller things](#smaller-things)
- [What changes about vanilla pistons](#what-changes-about-vanilla-pistons)
- [World generation](#world-generation)
- [Recipes](#recipes)
- [Configuration and commands](#configuration-and-commands)
- [Known rough edges](#known-rough-edges)
- [Repository layout](#repository-layout)
- [License](#license)

## About the pictures

The isometric animations in this README are **illustrations, not screen captures**. They are drawn by a small script ([`tools/renders`](tools/renders)) from the mod's own textures, and each one replays by hand what the code does in that situation. They exist to make the rules easy to see.

The GUI pictures are drawn the same way, from the mod's own GUI textures, by [`tools/renders/gui.py`](tools/renders/gui.py), and the recipe pictures by [`tools/renders/recipes.py`](tools/renders/recipes.py), straight from the recipe files.

Real footage from the game is in [In-game footage](#in-game-footage) at the end of the Oddstone section.

## Building and running

You need JDK 17. From the repository root:

```
./gradlew build        # builds build/libs/ideomod-0.1.1.jar
./gradlew runClient    # starts a development client with the mod loaded
```

The first run downloads Forge and decompiles Minecraft, which takes a while.

`./gradlew runGameTestServer` runs the in-world tests: a headless server builds small setups (a Pulser ring shaken by a piston, mixed iron and copper frames, a full Fluid Pipe broken and placed again, sympathetic links at the push limit, every recipe's shape, and more), checks the results and exits with a pass or fail.

To check that a built jar really loads, run `scripts/check_jar.sh`. It starts a real Forge server with the jar in its `mods` folder and fails if the mod does not load or the server crashes. GitHub runs the tests and the same jar check on every push ([![Build and check the jar](https://github.com/Socratique/Ideomod-Public/actions/workflows/check.yml/badge.svg)](https://github.com/Socratique/Ideomod-Public/actions/workflows/check.yml)).

In game, everything is in the **Ideomod** creative tab. A second tab, **Framed Blocks**, lists every framed block.

## Oddstone

Oddstone is a dark stone found underground. It is the centre of the mod: most of the other blocks either are made from it or react to it.

It comes in three full blocks (Oddstone, Cobbled Oddstone, Oddstone Bricks), each with a wall, stairs and slab. They do not all share the same properties:

| | Oddstone | Cobbled / Bricks | Walls, stairs, slabs |
|---|:---:|:---:|:---:|
| Sympathetic movement | yes | yes | yes |
| Grabs slime, honey and Odd Slime | yes | yes | yes |
| Mobs avoid it | yes | yes | yes |
| Blocks redstone like glass does | yes | yes | yes |
| Forms portal frames | no | Cobbled only | no |
| Cools lava into Hollowstone | yes | no | no |

### Sympathetic movement

When a piston moves an Oddstone block, other Oddstone blocks of the same kind move with it, without touching it.

![Sympathetic movement](docs/media/sympathetic.gif)

The rule:

- From the moved block, the mod looks along the six axis lines (not diagonals), up to 12 blocks each way (set in the config).
- The first block of the **same channel** found in each direction is linked and moves too. Whatever sits in between, solid or not, is ignored.
- Links chain: each linked block looks along its own six lines.
- Every block type is its own channel, so there are twelve: Oddstone, Cobbled Oddstone, Oddstone Bricks, and the wall, stairs and slab of each. Oddstone never links with Cobbled Oddstone.
- A linked block moves the way any pushed block does. It pushes what is in front of it and brings along anything stuck to it.
- Everything counts toward the one piston push limit (12, or more with [Machine Braces](#brace)).
  A linked block that would itself go over the limit is left behind and the rest of the move goes ahead;
  but if a linked block would push or pull other blocks over the limit (or into something immovable),
  the whole move fails, as a vanilla piston refuses.

A sticky piston cannot pull a sympathetic block directly. It retracts and leaves the block where it is.

### One-way stickiness

Every Oddstone block (Oddstone, Cobbled Oddstone and Oddstone Bricks, and their walls, stairs and slabs) grabs slime blocks, honey blocks and Odd Slime. Nothing can grab them back.

![One-way stickiness](docs/media/one_way.gif)

They only grab those sticky blocks. They do not grab ordinary blocks, and they do not grab each other by contact, because Oddstone-to-Oddstone connections go through sympathetic movement instead.

### Mob avoidance

Mobs path around Oddstone, Cobbled Oddstone and Oddstone Bricks, and their walls, stairs and slabs, and treat the blocks next to them as dangerous. The list of affected mobs is in the config (62 vanilla mobs by default).

### Redstone insulation

No Oddstone block conducts redstone: not the three full blocks, and not a double slab. A powered Oddstone block does not power what is behind it, the same as glass.

### In-game footage

Recorded in the game in April 2026.

| Sympathetic movement | Repulser and Attractor |
|---|---|
| ![Sympathetic movement in game](docs/media/ingame/sympathetic.gif) | ![Repulser and Attractor in game](docs/media/ingame/repulser_attractor.gif) |
| **Portal** | **Mob avoidance** |
| ![Portal in game](docs/media/ingame/portal.gif) | ![Mob avoidance in game](docs/media/ingame/mob_avoidance.gif) |

## Odd Slime

A slime block with a direction. It is sticky on all six sides, but only when it is pushed the way it faces. Pushed any other way it behaves like an ordinary block and takes nothing with it.

![Odd Slime](docs/media/odd_slime.gif)

It is placed like a piston, facing you. It never sticks to slime or honey blocks, and it cannot grab Oddstone.

Like a vanilla slime block it has a smaller block inside it; Odd Slime's is Oddstone, seen through the slime.

## Oddstone Repulser and Attractor

Two blocks that move Oddstone at a distance. Each acts along the line it faces, up to 12 blocks, and ignores whatever is in between.

![Repulser and Attractor](docs/media/ranged.gif)

- **Repulser:** on each redstone pulse, pushes the *nearest* Oddstone on its line one block away.
- **Attractor:** on each redstone pulse, pulls the *farthest* Oddstone on its line one block closer.

They act on a rising edge, so one pulse is one block. The target is any Oddstone block: Oddstone, Cobbled Oddstone or Oddstone Bricks, their walls, stairs and slabs, or any of them framed. The move is a normal piston move starting at the target, so stickiness, sympathetic links and the push limit all apply. Nothing happens if the move is blocked or would push a block into the device.

## Oddstone Portals

A portal frame is an upright rectangle of **Cobbled Oddstone** with a mineral block at each of the four corners.
Cobbled Oddstone has to be smelted (or Silk-Touched) out of Oddstone, so a portal takes some work, and
natural Oddstone ore never forms part of a frame. (Plain Oddstone frames, as before 2026-11-02, do not light.)

![Oddstone Portal](docs/media/portal.gif)

- **Shape:** vertical only. The opening is 3 to 19 blocks wide and 3 to 19 tall, and must be empty.
- **Corner blocks:** blocks of coal, iron, copper, gold, redstone, lapis, diamond, emerald, netherite, quartz or amethyst, or raw iron, raw copper or raw gold blocks. Copper counts as copper at any stage of oxidation, waxed or not, so a copper corner that weathers keeps the portal open.
- **Lighting it:** throw an ender pearl at the frame. The pearl is used up and you are not teleported by it.
- **Address:** the four corner blocks are the portal's address. It reads the same from both sides.
- **Linking:** the first portal with a given address is unlinked. A second portal with the same address, in the same dimension, links to it. A third will not light.
- **Linked portals:** walking in puts you at the matching spot in the other portal, facing out of it. This works between portals of different sizes.
- **Unlinked portals:** walking in throws you 200 to 1000 blocks in a random direction, onto the surface, and costs 5 hearts. In the Nether you land at a random spot under the roof instead. Things that aren't alive are thrown the same way but take no damage.
- **What goes through:** as with a nether portal, players, mobs, dropped items, arrows and other projectiles, and empty minecarts and boats. Riders, the vehicles carrying them, and bosses do not. Anything moving keeps moving, turned to come out of the far portal.
- **Cooldown:** 4 seconds. As with a nether portal, staying in the portal keeps the cooldown going, so something that stays in the far portal does not bounce back; it has to leave first.
- **Closing:** break or move any frame block or corner block. The partner becomes unlinked.
- **Look:** a lit portal is a slow light-blue swirl with white sparks. Like a nether portal it gives off (light-blue) particles and hums now and then.

## Hollowstone

Hollowstone forms where Oddstone meets lava. Any lava *source* block touching Oddstone turns into Hollowstone. Flowing lava does not, and the Oddstone is not used up.

![Hollowstone](docs/media/hollowstone.gif)

- Right-click an empty Hollowstone with any full block to put that block inside it. This is for looks only: a furnace inside is furnace-shaped but does not work. An item that is carrying something (a filled shulker box, a named block) is refused, so nothing can be lost.
- The block inside faces the way it would if you placed it there (a furnace faces you, a log takes the axis of the face you clicked), and a filled Hollowstone you place turns its block again the same way.
- Through a see-through block inside (glass, ice, slime) you see dark stone, not the world behind it.
- Pistons move a Hollowstone with its block, unless the block inside is one pistons cannot move (obsidian, say).
- Mined normally it drops 5 to 7 Hollowstone Shards (Fortune applies, up to 9). Nine shards craft back into one Hollowstone. Silk Touch drops the block itself.
- When a filled Hollowstone is mined without Silk Touch, the block inside is left standing in its place.

## The Machine Family

The Machine Base is one block that becomes many. Right-click it to open a one-slot GUI. The item you put in the slot decides what the block is. Take the item out and it is a Machine Base again.

![The Machine Base GUI in each of its modes](docs/media/gui.png)

The GUI changes with the item in the slot. Most machine blocks show only the slot; the six above are the ones with more to them.

| Put this in the slot | It becomes |
|---|---|
| *(nothing)* | [Machine Base](#machine-base) |
| Redstone Dust | [Machine Conductor](#conductor) |
| Repeater | [Machine Repeater](#repeater) |
| Lever | [Machine Toggle](#toggle) |
| Comparator | [Machine Transformer](#transformer) |
| Clock | [Machine Timer](#timer) |
| Any button | [Machine Pulser](#pulser) |
| Furnace | [Machine Engine](#engine) |
| Any Oddstone-family block | [Machine Transmitter](#transmitter) |
| Piston | [Machine Piston](#machine-piston-and-sticky-piston) |
| Sticky Piston | [Machine Sticky Piston](#machine-piston-and-sticky-piston) |
| Machine Base | [Machine Brace](#brace) |
| Any pickaxe | [Machine Drill](#machine-drill) |
| Any boat or raft | [Machine Seat](#machine-seat) |
| Barrel | [Machine Storage](#machine-storage) |
| Powered Rail | [Machine Track](#track-and-trolley) |
| Minecart | [Machine Trolley](#track-and-trolley) |
| Slime Block | [Machine Slime Grabber](#grabbers) |
| Honey Block | [Machine Honey Grabber](#grabbers) |
| Hopper | [Machine Pipe](#item-pipe) |
| Bucket (empty) | [Machine Fluid Pipe](#fluid-pipe) |

Things all machine blocks share:

- **They stick together.** A Machine Base sticks to every machine block. A specialised block sticks only to its own kind and to Machine Bases. So a Track does not stick to a Trolley, and a Piston does not stick to a Sticky Piston.
- **They keep their contents when moved.** Pistons can push them, and the slot item, settings, timers, fuel and held items all survive the move.
- **Slime can grab them, they cannot grab slime.** The exception is a switched-on [Grabber](#grabbers).
- **They drop as what they are.** A broken Machine Timer drops a Machine Timer with its clock inside. The creative tab has every kind ready-made.
- **Settings reset on a swap.** Changing the slot item makes a new block, so a new Repeater starts at delay 1.

### The redstone blocks

Repeater, Toggle, Transformer, Timer, Pulser and Engine share one model. The face receiving the strongest signal is the **input**. The block outputs on the **other five faces**, and it powers through solid blocks as a vanilla repeater does (not through machine blocks, which never pass power on). Each has a coloured indicator that is dark when off and red when on.

![Machine logic blocks](docs/media/logic.gif)

#### Conductor

Redstone wire as a solid block. Signal strength drops by 1 per Conductor, as with dust. It takes input on one face and outputs on the other five. The indicator gets brighter with signal strength.

#### Repeater

Outputs full strength (15) while its input is on. The GUI has four buttons for the delay: 1 to 4 redstone ticks. It cannot be locked.

#### Toggle

A flip-flop. Each time the input goes from off to on, the output flips. The input has to go off and come back on before it flips again. A signal that is already on when you place the Toggle is ignored until it drops.

#### Transformer

Outputs a strength you choose, from 1 to 15, whenever its input is on at any strength. The GUI has fifteen buttons.

#### Timer

When the input turns on, outputs full strength for a set time, then stops. The time always runs to the end, whatever the input does. It fires again only after the input has gone off and come back. The GUI offers sixteen durations, 5 to 80 ticks by default (20 ticks = 1 second).

#### Pulser

A Timer with a fixed, very short output: one redstone tick (2 game ticks). It turns any signal into a single short pulse.

#### Engine

A clock that runs on fuel. While it has a redstone signal and fuel, it gives a short full-strength pulse at a regular interval.

- Fuel is anything a furnace burns, for as long as a furnace would burn it. Fuel is only used while the Engine has a signal.
- The GUI has a fuel slot, a flame gauge and eight interval buttons: 5 to 40 ticks by default.
- Hoppers and Machine Pipes can feed the fuel slot.
- A comparator reads how full the fuel slot is.

#### Transmitter

Wireless redstone. The Oddstone-family block in the slot is the **channel**. Twelve blocks, twelve channels.

![Machine Transmitter](docs/media/transmitter.gif)

- A Transmitter that receives redstone becomes a **source**. It outputs nothing itself.
- Every other Transmitter on the same channel within 12 blocks in each direction becomes a **receiver**, and outputs the source's strength minus 1 on all six faces.
- Receivers do not relay to further receivers.
- If several sources are in range, the strongest wins.
- The range is the same config value as the sympathetic movement range.

### Movement blocks

#### Machine Piston and Sticky Piston

A piston with no front. A signal on one face extends an arm from the opposite face. Signals on several faces extend several arms at once.

![Machine Piston](docs/media/machine_piston.gif)

- Each arm stays out while its signal lasts, and retracts when it goes.
- It pushes as a vanilla piston does, with the same push limit.
- The sticky version pulls the block in front of the arm back when it retracts.
- It cannot be moved by another piston while an arm is out.

#### Brace

Raises the piston push limit. Each Brace in the group being moved adds 6 to the limit of 12, up to eight Braces and a limit of 60.

![Machine Brace](docs/media/brace.gif)

This applies to vanilla pistons, Machine Pistons, Tracks, Repulsers and Attractors. A Brace has to be within reach at the current limit to count, so put the first one near the piston.

#### Track and Trolley

A Track pushes Trolleys. A redstone signal turning on next to a Track starts a pulse that runs along the line of Tracks, one Track a tick. Every Trolley touching a Track the pulse passes moves one block, away from the side the pulse came from. Lay Tracks in a line, set a Trolley on top, and power the line from one end: each pulse moves the Trolley one block along it.

![Machine Track and Trolley](docs/media/track.gif)

- One pulse moves a Trolley one block.
- The Trolley moves as a pushed group, so it carries what is stuck to it: other Trolleys, Machine Bases, and anything those hold.
- A line can be any length: the pulse doesn't weaken. It goes on to every Track touching the one it is on, except the one it came from, so it follows branches too. It passes each Track once, so it can't run round a loop forever.
- A Track never stays on: a signal held on gives one pulse. Each rising signal is a new pulse.
- Tracks don't power anything else. A grey indicator in each Track flashes as the pulse passes, so you can watch it run down the line.
- The Trolley itself does nothing. It is the thing that gets moved.

#### Grabbers

A slime block or honey block with a switch. Each redstone pulse flips it on or off.

![Machine Grabber](docs/media/grabber.gif)

- **Off:** it sticks only to machine blocks and active frames.
- **On:** it also grabs as a slime block (Slime Grabber) or honey block (Honey Grabber) does. Like slime, it grabs only when it is the one moving: a machine block pushed past or under it does not drag it along (unless that block sticks to Grabbers anyway, as a Machine Base does).

A machine block moved by a piston (a move cut short included) ignores redstone changes until the end of the tick it lands in, so a contraption does not flip its own switches while its parts land. Then it looks at its inputs as if they had just changed: a signal that was already on where it lands counts, one that moved along with it does not.

### Mining

#### Machine Drill

A Machine Base with a pickaxe in its slot. Like the Machine Piston it has no front: while one face has a redstone signal, it cuts the 3×3 of blocks on the opposite face, one block deep. Signals on several faces cut several sides.

- The pickaxe is the tool. Its tier decides what the Drill can cut: a block that needs a better pickaxe to drop anything is left in place, so an iron pickaxe does not cut obsidian.
- Enchantments work as they do in your hand: Efficiency speeds it up, Fortune and Silk Touch change the drops, and Unbreaking slows the wear.
- Every block cut costs the pickaxe one point of durability. When it breaks, the Drill turns back into a Machine Base.
- Items drop at the Drill. Air, water, lava and unbreakable blocks are skipped.
- Each block takes as long as it would to mine by hand with that pickaxe, and shows the same cracks while it is cut. Each breaks when its own time is up, so stone goes before the obsidian beside it.
- It needs a constant signal. If the signal goes, the cut on that side stops and its cracks clear. While the signal stays on, it keeps cutting whatever comes into the 3×3.
- While it is cutting, the Drill cannot be moved by pistons, and neither can a machine it is stuck to.
- An old Drill block or item from an earlier version loads as a Machine Base.

### Steering

#### Machine Seat

A Machine Base with a boat or raft in its slot (not a chest boat). A block with an open top that you sit in, to drive a machine from inside it.

- **Right-click to sit in it.** Sneak to get out: you step out beside it, forward first, as out of a boat. With every side blocked, you stand up inside it.
- **Sneak + right-click** with an empty hand opens the slot, to take the boat out.
- **The move keys send a redstone pulse out of the face they point to,** relative to where you look: forward out of the face you look toward, back out of the face behind you, left and right out of the sides. Up and down looks don't count, only the direction you face.
- **Jump sends a pulse out of the bottom face.**
- **Holding a key repeats the pulse,** every half second (`seat.repeat_interval`). Each pulse lasts 2 ticks and reaches only the block on that face, which it powers like a lever would (through a solid block too, but not through a machine block).
- **It carries you.** When a piston or any mover pushes the Seat, you move with it, so you can ride the flying machine you are steering. No pulse goes out while the Seat is moving; a held key fires again when it lands.
- If the Seat is broken, you are put off.

### Transport blocks

#### Item Pipe

Passes items along, one at a time, at hopper speed.

![Machine Pipe](docs/media/pipes.gif)

- **Push only.** A pipe never pulls from a container and never drops items on the ground.
- It pushes into anything that accepts items from that side: chests, hoppers, other pipes, an Engine's fuel slot.
- It prefers to send items straight on from the face they came in. With more than one valid output it takes turns between them. It never sends an item back the way it came.
- A redstone signal stops it, as with a hopper.
- Items get in through the GUI, from a hopper, from another pipe, or from a [Machine Storage](#machine-storage).
- A comparator reads how full it is.
- Broken, it spills the item it was carrying, as a Machine Storage does. A piston moving it carries the item along.

#### Machine Storage

A Machine Base with a barrel in its slot. It holds nine stacks in a 3×3 grid and, unlike a vanilla chest, moves with its contents when a piston or other mover pushes it.

- **Each pulse pushes out one item.** A signal turning on, on any face, sends one item out. Holding the signal sends no more; a Pulser or Timer gives a stream.
- It takes items from the first slot that holds something the output will accept.
- It takes turns between the faces that can accept items: pipes, chests, hoppers, an Engine's fuel slot, a Placer or another Machine Storage.
- **It never pushes to a face that has given it items,** so a pipe feeding it is not fed back. Items put in by hand don't count. It forgets a face once nothing that holds items is left there.
- Hoppers and pipes can feed it from any side. A hopper directly below it will drain it, as with a chest.
- A comparator reads how full it is, as with a chest.
- Broken, it spills what it holds. Taking the barrel out turns it back into a Machine Base and drops the contents.

#### Fluid Pipe

Holds one bucket of water or lava.

![Machine Fluid Pipe](docs/media/fluid_pipe.gif)

- **Powered and empty,** it takes an adjacent water or lava source block, or empties a full cauldron. Flowing fluid is ignored.
- **Holding fluid,** powered or not, it passes it to the next empty Fluid Pipe. If there is none, it places the fluid in the world: a source block into air, or into a cauldron.
- The redstone logic is the reverse of the Item Pipe: here a signal means "pump".
- Water meeting lava inside a pipe uses up both and leaves obsidian in the slot, which turns that pipe back into a Machine Base.
- A pipe holding lava gives off light. A comparator reads empty or full.
- Broken while full, it leaves its water or lava where it stood and drops as an empty pipe. (A lava pipe drops into that lava: drain it first.) A piston moving a full pipe carries its fluid along. A Machine Base given a water or lava
  bucket becomes a full Fluid Pipe; taking the bucket out turns it back into a Machine Base.

### Machine Base

With an empty slot, the Machine Base is the connector. It sticks to every machine block, which makes it the glue of a contraption. It is also what switches [frames](#frames-and-framed-blocks) off.

Its look shows which it is doing: unpowered (switching frames on) it shows a filled centre; powered by redstone (switching them off) the centre opens and the red machine indicator shows through.

## Frames and Framed Blocks

Iron Frames and Copper Frames are see-through blocks that are only sticky while they are **active**.

![Frames](docs/media/frames.gif)

How activation works:

- Any machine block touching a frame activates it at strength 15. Each further frame in the chain gets 1 less. A frame with strength above 0 is active, so a chain reaches 15 frames from its source.
- Activation only travels through frames of one metal. Iron passes it to iron, copper to copper.
- An active frame sticks to other active frames of the same metal and to machine blocks. It does not grab ordinary blocks.
- **A Machine Base that is powered by redstone does the opposite.** It stops activating and sends an "off" signal of the strength it receives, which also drops by 1 per frame. Any frame that signal reaches is inactive, whatever else is activating it. Only the plain Machine Base does this. Specialised machine blocks always activate.

So a row of frames is a rigid beam when active, and a row of loose blocks when not, and a lever decides which.

Frames can be waterlogged. Like glass, they do not carry redstone.

### Framed Blocks

Craft a frame with a block and you get that block inside a frame: Iron Framed Stone, Copper Framed Glass, and so on. About 340 blocks can be framed (the `ideomod:frameable_blocks` tag, which datapacks can extend).

A framed block:

- behaves as a frame for stickiness, and activates the same way;
- keeps most of what the inner block does: hardness and tool, sounds, light, redstone output, slipperiness, and walking effects such as soul sand's slowness or honey's low jump;
- takes a little longer to mine than the inner block, always needs a pickaxe, and drops as the framed block;
- moves with pistons and keeps its inner block.

Some inner blocks add behaviour:

- **Framed slime, honey or Odd Slime** is sticky in the inner block's own way even when the frame is inactive.
- **Framed Oddstone** grabs slime-type blocks, moves sympathetically on the Oddstone channel, and counts as Oddstone for the Repulser and Attractor.
- **Framed obsidian, crying obsidian or reinforced deepslate** cannot be moved at all. Stuck into a contraption, it anchors the whole thing.

Looking at a framed block with F3 open shows the inner block on the right-hand side.

## Furnace Array

A multiblock. Wall furnaces into a stone shell and they cook 50% faster.

> **Note:** the Furnace Array is an example, built to test the mod's multiblock system. It shows what that system can do; it is not a finished feature.

![Furnace Array](docs/media/furnace_array.gif)

- **Core:** a filled rectangle of furnaces, all the same type (furnace, blast furnace or smoker) and all facing the same way. Up to 5 wide and 5 tall by default.
- **Shell:** a box one block larger on every side and three blocks deep. The back layer is solid. The middle layer rings the furnaces. The front layer is a ring too, with air in front of every furnace so you can reach it. One furnace needs 25 shell blocks.
- **Shell blocks:** 38 stone-type blocks (the `ideomod:furnace_array_frame` tag): stone and stone bricks, deepslate variants, bricks, polished stones, blackstone, nether bricks, quartz, cut copper, Machine Bases and others. You can mix them.
- **Effect:** each furnace is renamed "Enhanced Furnace" (or Blast Furnace, or Smoker) and cooks 50% faster. Fuel burns at the usual rate, so each piece of fuel cooks more.
- The structure is found when you place or break a block near it, and stops working when the shell is broken.

## Smaller things

**Redstone Rod.** A hand tool. Right-click a block face to give that block a full-strength redstone pulse from that side, one redstone tick long. It fires before the block's own right-click, so it does not open GUIs. Good for testing a contraption by hand.

**Judgement.** When a player kills an animal or a villager, there is a 1 in 200 chance that every animal and villager within 32 blocks stops and turns to stare at the player for five seconds.

**Structure Debug Stick.** A creative-only tool. While you hold it, chat reports when a Furnace Array forms or breaks and what portals are doing.

## What changes about vanilla pistons

The mod alters how the piston works out what to move. In play that means:

- Blocks can be sticky in one direction only, or only towards certain blocks (Oddstone, Odd Slime, machine blocks, frames).
- Sympathetic blocks join a move from a distance.
- Machine Braces raise the push limit.
- Machine blocks and framed blocks can be pushed and keep their stored data. Vanilla chests, furnaces and the like are still immovable.
- A sticky piston will not pull a sympathetic block directly.

Slime and honey blocks behave as in vanilla, except that they cannot grab Oddstone or Odd Slime.

## World generation

- **Oddstone** generates as an ore in every overworld biome: veins of up to 7, replacing stone and deepslate, five tries per chunk below Y 0 and three between Y 0 and 63.
- **Hollowstone formations** generate at underground lava: a few Oddstone blocks on the shore of a lava pool, with the lava next to them turned to Hollowstone.
- **Ore Only (Debug)** is an extra world type. It generates the overworld and then removes everything that is not an ore, Oddstone or Hollowstone. It is for checking ore distribution.

## Recipes

Pictures drawn in the 1.20.1 crafting windows by `tools/renders/recipes.py`, straight from the recipe files.

### Machines, frames and tools

<table>
<tr><td align="center"><img src="docs/media/recipes/machine_block.png" width="352" alt="Machine Base"><br>Machine Base</td><td align="center"><img src="docs/media/recipes/hollow_stone.png" width="352" alt="Hollowstone, from shards"><br>Hollowstone, from shards</td></tr>
<tr><td align="center"><img src="docs/media/recipes/iron_frame.png" width="352" alt="Iron Frame ×4"><br>Iron Frame ×4</td><td align="center"><img src="docs/media/recipes/copper_frame.png" width="352" alt="Copper Frame ×4"><br>Copper Frame ×4</td></tr>
<tr><td align="center"><img src="docs/media/recipes/framed_block.png" width="352" alt="Framed block: any frame + any frameable block"><br>Framed block: any frame + any frameable block</td><td align="center"><img src="docs/media/recipes/redstone_rod.png" width="352" alt="Redstone Rod"><br>Redstone Rod</td></tr>
<tr><td align="center"><img src="docs/media/recipes/oddstone_repulser.png" width="352" alt="Repulser"><br>Repulser</td><td align="center"><img src="docs/media/recipes/oddstone_attractor.png" width="352" alt="Attractor"><br>Attractor</td></tr>
<tr><td align="center"><img src="docs/media/recipes/odd_slime.png" width="352" alt="Odd Slime"><br>Odd Slime</td><td></td></tr>
<tr><td align="center"><img src="docs/media/recipes/copper_nugget.png" width="352" alt="Copper Nugget ×9"><br>Copper Nugget ×9</td><td align="center"><img src="docs/media/recipes/copper_ingot_from_nuggets.png" width="352" alt="Copper ingot from nuggets"><br>Copper ingot from nuggets</td></tr>
</table>

Minecraft 1.20.1 has no copper nugget, so Ideomod adds one (it shows as the iron nugget, tinted copper). Copper nuggets from other mods (the `forge:nuggets/copper` tag) work in these recipes too.

### Oddstone building blocks

<table>
<tr><td align="center"><img src="docs/media/recipes/oddstone_bricks.png" width="352" alt="Oddstone Bricks ×4"><br>Oddstone Bricks ×4</td><td align="center"><img src="docs/media/recipes/oddstone_smelting.png" width="352" alt="Cobbled Oddstone, by smelting"><br>Cobbled Oddstone, by smelting</td></tr>
<tr><td align="center"><img src="docs/media/recipes/oddstone_stairs.png" width="352" alt="Oddstone Stairs ×4"><br>Oddstone Stairs ×4</td><td align="center"><img src="docs/media/recipes/oddstone_slab.png" width="352" alt="Oddstone Slab ×6"><br>Oddstone Slab ×6</td></tr>
<tr><td align="center"><img src="docs/media/recipes/oddstone_wall.png" width="352" alt="Oddstone Wall ×6"><br>Oddstone Wall ×6</td><td align="center"><img src="docs/media/recipes/cobbled_oddstone_stairs.png" width="352" alt="Cobbled Oddstone Stairs ×4"><br>Cobbled Oddstone Stairs ×4</td></tr>
<tr><td align="center"><img src="docs/media/recipes/cobbled_oddstone_slab.png" width="352" alt="Cobbled Oddstone Slab ×6"><br>Cobbled Oddstone Slab ×6</td><td align="center"><img src="docs/media/recipes/cobbled_oddstone_wall.png" width="352" alt="Cobbled Oddstone Wall ×6"><br>Cobbled Oddstone Wall ×6</td></tr>
<tr><td align="center"><img src="docs/media/recipes/oddstone_brick_stairs.png" width="352" alt="Oddstone Brick Stairs ×4"><br>Oddstone Brick Stairs ×4</td><td align="center"><img src="docs/media/recipes/oddstone_brick_slab.png" width="352" alt="Oddstone Brick Slab ×6"><br>Oddstone Brick Slab ×6</td></tr>
<tr><td align="center"><img src="docs/media/recipes/oddstone_brick_wall.png" width="352" alt="Oddstone Brick Wall ×6"><br>Oddstone Brick Wall ×6</td><td align="center"><img src="docs/media/recipes/stonecutter_oddstone.png" width="352" alt="Stonecutter: Oddstone"><br>Stonecutter: Oddstone</td></tr>
<tr><td align="center"><img src="docs/media/recipes/stonecutter_cobbled_oddstone.png" width="352" alt="Stonecutter: Cobbled Oddstone"><br>Stonecutter: Cobbled Oddstone</td><td align="center"><img src="docs/media/recipes/stonecutter_oddstone_bricks.png" width="352" alt="Stonecutter: Oddstone Bricks"><br>Stonecutter: Oddstone Bricks</td></tr>
</table>

Oddstone and Hollowstone come from the world (Hollowstone also from nine shards), so Machine Bases need a trip to the lava-side Hollowstone formations first. The Structure Debug Stick has no recipe and is creative-only.

Mining Oddstone with a normal pickaxe drops Oddstone. Silk Touch gives Cobbled Oddstone, the reverse of vanilla stone.

## Configuration and commands

The config file is `config/ideomod/ideomod.json`, created on first launch.

On a server, the server's file is the one that counts: each player who joins is sent the server's settings and uses them while connected (their own file is left alone and comes back when they leave). In singleplayer there is only the one file.

| Section | Key | Default | What it sets |
|---|---|---|---|
| `oddstone` | `sympathetic_radius` | 12 | Range of sympathetic links and of Transmitters (1 to 16) |
| `oddstone` | `affected_mobs` | 62 mobs | Which mobs avoid Oddstone |
| `pistons` | `ranged_scan_range` | 12 | Reach of the Repulser and Attractor |
| `pistons` | `base_push_limit` | 12 | Piston push limit before Braces |
| `machine_braces` | `push_limit_per_brace` | 6 | Extra blocks per Brace |
| `machine_braces` | `max_braces` | 8 | How many Braces count |
| `machine_braces` | `max_push_limit` | 60 | Cap on the push limit |
| `pipes` | `item_transfer_cooldown` | 8 | Ticks between items (8 = hopper speed) |
| `pipes` | `fluid_transfer_cooldown` | 8 | Ticks between fluid transfers |
| `portals` | `teleport_cooldown` | 80 | Ticks between portal uses |
| `portals` | `scatter_distance_min` / `_max` | 200 / 1000 | How far an unlinked portal throws you |
| `portals` | `scatter_damage` | 10.0 | Damage from an unlinked portal (10 = 5 hearts) |
| `judgement` | `chance` | 200 | 1 in N chance of Judgement |
| `judgement` | `radius` | 32.0 | Blocks searched for mobs |
| `judgement` | `duration_ticks` | 100 | How long they stare |
| `furnace_array` | `max_width` / `max_height` | 5 / 5 | Largest furnace rectangle |
| `timer` | `durations` | 5 to 80, step 5 | Timer GUI buttons, in ticks |
| `timer` | `default_index` | 3 | Default Timer button (20 ticks) |
| `engine` | `durations` | 5 to 40, step 5 | Engine GUI buttons, in ticks |
| `engine` | `default_index` | 3 | Default Engine button (20 ticks) |
| `pulser` | `pulse_duration` | 2 | Pulser output length, in ticks |
| `seat` | `repeat_interval` | 10 | Ticks between a Machine Seat's pulses while a key is held (2 to 100) |

Commands, both for operators:

- `/ideomod reload` re-reads the config file and sends the new settings to everyone on the server.
- `/judgement` triggers the Judgement effect on yourself.

## Known rough edges

This is a snapshot, so here is what is known to be unfinished. Most of these come from reading the code and have not all been checked in the game.

- **Placeholder art** on the Machine Timer: a plain stand-in Claude drew when the block was added, waiting for a real texture.
- **Hollowstone** loses its inner block when destroyed by anything other than a player (an explosion, say).
- **Furnace Array size limits** are read at startup, so `/ideomod reload` does not change them until a restart.
- **No world generation beyond Oddstone ore and Hollowstone formations.** The larger overhaul sketched in the design notes has not been started.
- **Framed glass, slime and other see-through blocks** look solid in the inventory. Placed in the world they look right.
- **The Toggle's indicator** is the same colour on all six faces; only the outer texture shows which face is the input.
- **The in-game footage** above was recorded in April 2026, before the portal turned light blue.

## Repository layout

```
src/main/java/com/ideomancer/ideomod/
  block/            Oddstone family, Odd Slime, Hollowstone
  block/machine/    the Machine Family
  block/frame/      frames, framed blocks, frame activation
  block/movement/   stickiness rules and the shared block mover
  block/piston/     Repulser and Attractor
  block/portal/     Oddstone portals
  multiblock/       multiblock framework and the Furnace Array
  mixin/            the piston, redstone wire, furnace and entity hooks
  worldgen/         ore-only world type, Hollowstone formations
  gametest/         the in-world tests (runGameTestServer)
  config/ client/ network/ registry/ item/ effect/
src/main/resources/ models, textures, recipes, loot tables, tags, worldgen
docs/dev/           working notes: design, technical reference, changelog, audits
docs/media/         the pictures in this README
tools/renders/      the scripts that draw the illustrations, GUI and recipe pictures
tools/textures/     scripts that draw some textures (the portal, the Repulser/Attractor re-skins)
scripts/            check_jar.sh (boots the jar on a real server) and generate_filetree.bat
```

The notes in [`docs/dev`](docs/dev) are the project's working documents. They are long, detailed, and in places behind the code. This README was checked against the code and is the better guide to what the mod does today.

To redraw the illustrations: `python tools/renders/scenes.py`, `python tools/renders/gui.py` and `python tools/renders/recipes.py` (needs Python 3 and Pillow; vanilla textures are read from a local 1.20.1 client jar).

## License

[Mozilla Public License 2.0](LICENSE). In short: you can use, change and redistribute this mod, and include it in modpacks or build on it in your own projects, open or closed. If you change Ideomod's own files and share the result, those changed files have to stay under the MPL and their source has to be available.
