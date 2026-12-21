# Quick tour

A short walk through what CataMines can do, in about 10 minutes. Every step builds on the one before and shows its
result right away.

**You need:** a Paper server (1.21 or newer) with [WorldEdit](https://enginehub.org/worldedit) or
[FastAsyncWorldEdit](https://modrinth.com/plugin/fastasyncworldedit), CataMines, and operator rights. Nothing else.

## 1. A mine that resets by itself

Pick a spot in the open and select an area of about 10x10x10 blocks with the WorldEdit wand (`//wand`). Then:

```
/cm create tour
/cm set tour stone 70
/cm set tour iron_ore 25
/cm set tour diamond_ore 5
/cm reset tour
/cm timer tour 2m
/cm remaining tour 20%
```

The mine fills right away, resets every 2 minutes, and also as soon as only 20% of its blocks are left. Stand in it
while it resets: you're moved on top of it.

To see the timer, open `/cm gui tour`, then **Settings**, and click **Countdown** until it says `boss bar`.

## 2. A jackpot now and then

A mine can have several **variants**, and each reset picks one. Add a rare one made of gold and diamond blocks:

```
/cm variant add tour jackpot
/cm set tour:jackpot gold_block 60
/cm set tour:jackpot diamond_block 40
/cm variant weight tour:main 9
/cm variant weight tour:jackpot 1
/cm reset tour:jackpot
```

The weights mean 9 out of 10 resets are the normal mine and 1 in 10 is the jackpot. The last command fills the
jackpot right now so you can see it. More in [Variants](mines.md#variants).

## 3. A hologram that shows what's coming

Stand next to the mine and run:

```
/cm hologram add tour block
```

That's the `block` preset: the mine's name, a spinning block and the time until the next reset. Now make the block
show which variant comes next:

1. `/cm hologram edit tour` opens the hologram's menu. Click **Lines**.
2. Click the spinning block's line, then shift click the item in its menu and type `next-variant`.

Run `/cm reset tour` a few times. When the jackpot is next, the hologram shows its gold block. Every hologram
setting is in that menu. See [Holograms](mines.md#holograms) for the other presets.

## 4. A tougher, glowing block

Make the diamond ore take 5 hits and glow through walls:

1. `/cm gui tour`, then **Blocks**, and open the `main` variant's block list.
2. Click **diamond_ore**. In its settings:
    - **Hits:** set it to `5`.
    - **Glow:** type a color, like `aqua`.
3. Back in **Settings**, click **Hits left shown as** until it says `boss bar`.

Reset the mine and look around: the diamond ore glows through the stone. Mine it: every hit counts down in a boss
bar until the fifth breaks it. If friends mine the same block, it counts down for all of them. More in
[Tougher blocks](blocks.md#tougher-blocks) and [Glowing blocks](blocks.md#glowing-blocks).

## 5. A reward

Rules make things happen when players mine. Give a reward for the diamond ore:

1. In the diamond ore's settings, click **Rules of this block**, then **On break**.
2. Add a rule and type the action `message{m="<aqua>You found a diamond!"} @trigger`.

Break a diamond ore to see it. Rules can give money, items, effects and commands, with chances and conditions. See
[How rules work](rules/index.md) and the [Examples](rules/examples.md).

## 6. A nicer reset

In **Settings**, click **Reset** until it says `rising, layer by layer`. On the next reset, the mine fills from the bottom up,
one layer at a time, and lifts anyone standing in it.

## Cleaning up

Every change can be undone with `/cm undo`. To remove everything from this tour:

```
/cm delete tour
```

## Where to go next

- [Getting started](getting-started.md): the basics, and how the menus work
- [Mine files](mines.md): everything a mine can do, written as a file
- [Commands and permissions](commands.md)
