# CataMines

**Mines that refill themselves.** CataMines resets mines on a timer, when they're mined out or by command, and lets
you decide exactly what fills them, what they drop and what happens when players mine them. Everything can be set
up in the menus (`/cm gui`), and every change can be undone.

<div class="grid cards" markdown>

- **Download:** [CataMines 3 for Paper, CataMines 2 for Spigot](download.md)
- **New here?** Set up your first mine in a few minutes: [Getting started](getting-started.md)
- **Coming from CataMines 2?** Your mines convert automatically: [Migrating from CataMines 2](migrating-from-v2.md)
- **Rewards and effects?** Messages, money, sounds and more on every break: [How rules work](rules/index.md)
- **Looking for ideas?** Ready-to-copy setups: [Examples](rules/examples.md)

</div>

## What a mine can do

- **Resets** on a timer, below a percentage of blocks left, or by command, with warnings, a countdown in the action
  bar or as a boss bar, and a reset message.
- **Blocks** in any mix, or a WorldEdit pattern. **Variants** give a mine different outcomes, like a rare
  jackpot version. Several regions per mine, any WorldEdit shape, and schematics.
- **Special blocks:** player heads with skins, filled chests, blocks that take several hits or longer to mine, and
  custom blocks of resource pack plugins.
- **Custom drops** with chances, amounts, Fortune and conditions, straight into the inventory if you want.
- **Rules** that run on breaks, hits, resets and more: messages, titles, sounds, particles, commands, items, money,
  potion effects, with conditions, cooldowns and variables.

## Requirements

- Paper 1.21 - 26.4.1, or a fork of Paper (Purpur, Pufferfish, Leaf, ...). Spigot isn't supported.
- Java 21 or newer
- WorldEdit or FastAsyncWorldEdit (recommended: resets run in the background). On 26.4, use WorldEdit
  7.4.7-beta-01 or newer: FastAsyncWorldEdit doesn't support it yet.
- Optional: PlaceholderAPI, Vault with an economy plugin, Skript 2.15 or newer

## Help

Found a bug or missing something? Open an issue on [GitHub](https://github.com/CatalysmRL/CataMines/issues), or
ask on [Discord](https://discord.gg/CFGKQ3rRD5).
