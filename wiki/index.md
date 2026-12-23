---
hide:
  - toc
---

<div class="cm-hero" markdown>
<div class="cm-hero__text" markdown>

# CataMines

**Mines that refill themselves**, on a timer, when they're mined out or by command. You decide what fills them, what
they drop and what happens when players mine them. Set it all up in the menus (`/cm gui`), and undo any change.

[Set up your first mine](getting-started.md){ .md-button .md-button--primary }
[Download](download.md){ .md-button }

</div>
<div class="cm-mine" data-cm-mine></div>
</div>

## What a mine can do

<div class="cm-clips" markdown>
<div class="cm-clip" markdown>
<video src="images/clips/reset-styles.mp4" poster="images/clips/reset-styles.jpg" width="640" height="360" muted loop playsinline preload="none" aria-label="Four mines refilling in different ways"></video>

### Reset your way

On a timer, below a percentage of blocks left, or by command, with warnings, a countdown and a reset message. All at
once, or layer by layer: see [Settings](settings.md).

</div>
<div class="cm-clip" markdown>
<video src="images/clips/jackpot.mp4" poster="images/clips/jackpot.jpg" width="640" height="360" muted loop playsinline preload="none" aria-label="A stone mine resets into a jackpot of gold, emerald and diamond blocks with fireworks"></video>

### Hit the jackpot

[Variants](mines.md#variants) give a mine different outcomes, like a rare jackpot. Fill each one with any mix of
[blocks](blocks.md), a WorldEdit pattern or a schematic.

</div>
<div class="cm-clip cm-clip--wide" markdown>
<video src="images/clips/holograms.mp4" poster="images/clips/holograms.jpg" width="960" height="300" muted loop playsinline preload="none" aria-label="Four holograms with a mine's name, countdown, statistics and top miners"></video>

### Show what's coming

[Holograms](mines.md#holograms) with the time until the next reset, the blocks left, the next variant or the top miners.

</div>
<div class="cm-clip" markdown>
<video src="images/clips/boss.mp4" poster="images/clips/boss.jpg" width="640" height="360" muted loop playsinline preload="none" aria-label="A block that takes many hits, with a boss bar counting them down"></video>

### Make blocks fight back

[Tougher blocks](blocks.md#tougher-blocks) take several hits or longer to mine. Heads with skins, filled chests and
the blocks of resource pack plugins work too.

</div>
<div class="cm-clip" markdown>
<video src="images/clips/treasure.mp4" poster="images/clips/treasure.jpg" width="640" height="360" muted loop playsinline preload="none" aria-label="Glowing blocks in a dark mine, one of them drops a rare item"></video>

### Hide some treasure

[Glowing blocks](blocks.md#glowing-blocks), [custom drops](drops.md) with chances and Fortune, and
[rules](rules/index.md) that pay money, play effects or run commands.

</div>
</div>

## Where to start

- **New here?** Follow the [Quick tour](tour.md): about 10 minutes from an empty field to a mine with a jackpot,
  a hologram and rewards.
- **Looking for ideas?** Copy a setup from the [Examples](rules/examples.md).
- **Coming from CataMines 2?** Your mines convert automatically: [Migrating from CataMines 2](migrating-from-v2.md).

## Requirements

- Paper 1.21 - 26.4.1, or a fork of Paper (Purpur, Pufferfish, Leaf, ...). Spigot isn't supported.
- Java 21 or newer
- WorldEdit or FastAsyncWorldEdit (recommended: resets run in the background). On 26.4, use WorldEdit
  7.4.7-beta-01 or newer: FastAsyncWorldEdit doesn't support it yet.
- Optional: PlaceholderAPI, Vault with an economy plugin, Skript 2.15 or newer

## Help

Found a bug or missing something? Open an issue on [GitHub](https://github.com/CatalysmRL/CataMines/issues), or
ask on [Discord](https://discord.gg/CFGKQ3rRD5).
