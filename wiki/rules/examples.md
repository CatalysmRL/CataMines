# Examples

Setups to copy into a mine file. Put them at the top level of the mine (next to `regions:`), or on a variant, step
or block where noted. After editing a file, run `/cm reload <mine>`.

## Money for every block

```yaml
on-break:
  - money{amount=1} @trigger
```

Only for ores, more for the rarer ones (on the blocks of a block list):

```yaml
blocks:
  - { block: stone, weight: 80 }
  - block: gold_ore
    weight: 15
    on-break:
      - money{amount=5} @trigger
  - block: diamond_ore
    weight: 5
    on-break:
      - money{amount=25} @trigger
      - actionbar{m="<aqua>+25 coins"} @trigger
```

## A rare find with fireworks

```yaml
on-break:
  - if: [ "chance{c=0.5}" ]
    do:
      - title{t="<gold>Lucky!", s="<yellow>+500 coins"} @trigger
      - particle{p=totem_of_undying, amount=40, spread=0.5} @origin
      - sound{s=ui.toast.challenge_complete} @trigger
      - money{amount=500} @trigger
      - message{m="<gold><trigger.name> <gray>got lucky in <mine.display-name>!"} @playersNearMine
```

## A big countdown before resets

```yaml
on-warning:
  - at: [60s, 30s, 10s]
    do:
      - message{m="<aqua><mine.display-name> <gray>resets in <green><warning.time-long>"} @playersNearMine
  - at: [5s, 4s, 3s, 2s, 1s]
    do:
      - title{t="<red><warning.seconds>", s="<gray>until reset", in=0, stay=25, out=5} @playersInMine
      - sound{s=block.note_block.pling, p=2} @playersInMine
```

For a simple chat warning or a boss bar, the [settings](../settings.md#messages) are enough.

## Announcing a rare variant

The next reset's variant is picked right after a reset, so the countdown knows which one comes. Warnings on a
variant only run when that variant is next:

```yaml
variants:
  normal:
    weight: 90
    steps:
      - fill: main
        blocks:
          - { block: stone, weight: 80 }
          - { block: iron_ore, weight: 20 }
  special-beacon:
    weight: 10
    steps:
      - fill: main
        blocks:
          - { block: stone, weight: 60 }
          - { block: beacon, weight: 5 }
          - { block: diamond_ore, weight: 35 }
    on-warning:
      - at: [60s]
        do:
          - message{m="<gold>Special Beacon <gray>is about to reset in 1 minute! Come quick for extra rewards"} @server
```

To force it for a test or an event: `/cm reset mymine:special-beacon`. In other rules, `?nextvariant{v=special-beacon}`
checks what comes next, and `<mine.next-variant>` shows it.

## Prison ranks

Only players with the rank's permission may mine, with a message for the others (in the mine's settings):

```yaml
settings:
  break-requires: [ "permission{p=mines.rank.b}" ]
  break-denied: "<red>You need rank B to mine here. <gray>/rankup"
```

## When players can't mine

`on-break-denied` runs when a player doesn't meet the mine's `break-requires`. Here they hear a sound, and diamond ore
has its own message. The `cooldown` keeps it from running on every try:

```yaml
settings:
  break-requires: [ "permission{p=mines.rank.b}" ]

on-break-denied:
  - match: "##diamond_ores"
    cooldown: 3s
    do:
      - title{s="<aqua>Diamonds are for rank B and up!"} @trigger
  - match: "!##diamond_ores"
    cooldown: 3s
    do:
      - actionbar{m="<red>You need rank B to mine here."} @trigger
      - sound{s=block.note_block.bass} @trigger
```

`##diamond_ores` is a block tag with both diamond ores. `diamond_ore` alone doesn't match `deepslate_diamond_ore`.

To use the same rules for every mine, put `on-break-denied` under `mine-defaults` in `config.yml`. A mine with its own
`on-break-denied` uses only its own. You can also [turn them off for a mine](../settings.md#configyml).

## Deny breaks with your own checks

`break-requires` is one check for the whole mine. For more, cancel the break in a rule: here only diamond ore needs
an Efficiency pickaxe, and everything else can be mined freely.

```yaml
on-break:
  - match: diamond_ore
    if: [ "!enchant{e=efficiency, min=3}" ]
    do:
      - cancel
      - actionbar{m="<red>Diamond ore needs Efficiency III."} @trigger
    final: true
```

A cancelled break gives no drops and doesn't lower the blocks left. `final` keeps the rules after it (like rewards)
from running. `cancel` works the same in `on-place`, for example to allow only some blocks to be placed in the mine.

## Ore that fights back

An ore that needs a diamond pickaxe or better. With a weaker tool it doesn't break: it hurts the player, throws
them back and wears down their pickaxe.

```yaml
- block: deepslate_diamond_ore
  weight: 2
  on-break:
    - if: [ "!tool{type=pickaxe, tier=diamond}" ]
      final: true
      do:
        - cancel
        - damage{amount=4} @trigger
        - launch{away=1.2, y=0.5} @trigger
        - damagetool{amount=20} @trigger
        - explosion{power=1} @origin
        - actionbar{m="<red>Your pickaxe is too weak for this!"} @trigger
```

`tier` also works in `break-requires` (`"tool{type=pickaxe, tier=iron}"`), but then the block is simply not mined.

## Silk Touch rewards

```yaml
on-break:
  - if: [ "enchant{e=silk_touch}" ]
    do:
      - money{amount=2} @trigger
    else:
      - money{amount=1} @trigger
```

## Announcing a mined-out mine

```yaml
on-remaining:
  - at: [ 50%, 10% ]
    do:
      - message{m="<gold><mine.display-name> <gray>is down to <mine.remaining-percent>%"} @playersNearMine
  - at: 0
    do:
      - message{m="<gold><trigger.name> <gray>mined the last block!"} @playersNearMine
      - money{amount=250} @trigger
```

## Welcome message and night vision

```yaml
on-enter:
  - title{t="<aqua><mine.display-name>", s="<gray><mine.remaining-percent>% left"} @trigger
  - potion{effect=night_vision, duration=60s} @trigger
on-leave:
  - potion{effect=night_vision, remove=true} @trigger
```

## Rewards while players are inside

```yaml
on-timer:
  - every: 1m
    if: [ "<mine.players> > 0" ]
    do:
      - money{amount=5} @playersInMine
```

## A growing jackpot

```yaml
on-break:
  - do:
      - addvar{var=mine.jackpot, amount=0.5}
  - if: [ "chance{c=0.1}" ]
    cooldown: 60s
    do:
      - money{amount=<var.mine.jackpot>} @trigger
      - message{m="<gold><trigger.name> <gray>won the jackpot of <gold><var.mine.jackpot>!"} @playersNearMine
      - setvar{var=mine.jackpot, value=0}
```

## Explosive pickaxes

Pickaxes that sometimes blow up the blocks around the one mined, bigger with a better pickaxe. Save the pickaxes in
the [item library](../drops.md#item-library) (`/cm item save explosive_pickaxe_2`), then in `config.yml`, so it works in
every mine:

```yaml
mine-defaults:
  on-break:
    - if: [ "holding{item=@explosive_pickaxe_2}", "chance{c=10}" ]
      final: true
      do:
        - breakblocks{shape=sphere, radius=2}
        - explosion{power=1} @origin
    - if: [ "holding{item=@explosive_pickaxe}", "chance{c=10}" ]
      do:
        - breakblocks{radius=1}
        - explosion{power=1} @origin
```

Every block that breaks counts like a mined one: its drops, its rules, Fortune and the blocks left. Other shapes:
`breakblocks{shape=layer}` clears the whole layer of the mine (a jackhammer), `breakblocks{shape=line, length=8}` a
line where the player looks (a laser). The size can also come from a variable, like
`breakblocks{radius=<var.player.explosive>}` for levels players buy.

## Vein mining

Breaking one ore breaks the whole vein:

```yaml
on-break:
  - if: [ "enchant{e=efficiency}", "!sneaking" ]
    do:
      - breakblocks{shape=vein, only="#minecraft:diamond_ores, #minecraft:iron_ores", max=32, damage-tool=true}
```

A diamond vein only takes diamonds, an iron vein only iron. Without `only` it works for every block, stone too.
To make a mine with ore veins, see [Ore veins](../blocks.md#ore-veins).

## Spreading infection

Sculk that slowly takes over the mine unless players mine it out. Every 5 seconds each sculk block may turn one
stone block next to it into sculk. A mine variable counts the sculk: past 100 blocks it gets dark, past 150 zombies
come out, and at 250 the mine is lost and resets.

In `rules.yml`:

```yaml
infection-spread:
  if: [ "chance{c=15}" ]
  do:
    - rule{r=infection-infect} @adjacent{b="stone, deepslate", amount=1}

infection-infect:
  do:
    - setblock{block=sculk} @origin
    - particle{p=sculk_soul, amount=3, spread=0.4} @origin
    - addvar{var=mine.infection}

infection-count:
  do:
    - addvar{var=mine.infection}
```

In the mine. Sculk is part of its blocks (a few spots to start from), so mining it runs its rules wherever it spread to:

```yaml
variants:
  main:
    weight: 1
    steps:
      - fill: main
        blocks:
          - block: stone
            weight: 75
          - block: deepslate
            weight: 24
          - block: sculk
            weight: 1
            on-break:
              - do:
                  - addvar{var=mine.infection, amount=-1}
                  - xp{amount=3} @trigger
on-reset:
  - do:
      - setvar{var=mine.infection, value=0}
      - rule{r=infection-count} @blocksInMine{b=sculk}
on-timer:
  - every: 5s
    do:
      - rule{r=infection-spread} @blocksInMine{b=sculk}
  - every: 2s
    if: [ "<var.mine.infection> >= 100" ]
    do:
      - potion{e=darkness, d=4s, particles=false} @playersInMine
  - every: 15s
    if: [ "<var.mine.infection> >= 150" ]
    do:
      - summon{mob=zombie, name="<dark_aqua>Infected"} @randomInMine{air=true}
  - every: 1s
    if: [ "<var.mine.infection> >= 250" ]
    do:
      - broadcast{m="<dark_aqua>The infection has taken over <mine.display-name>!"}
      - reset
```

`rule{...} @blocksInMine{b=sculk}` runs the rule once for every sculk block, from where that block is, so `@origin` and
`@adjacent` in the rule are that block and its neighbours. Mined-out space stays empty: the infection only spreads
through stone, so tunnels stop it. A faster or slower infection: change the chance or the timer.

## A mine boss

Halfway through the mine a boss appears where the last block broke. Whoever kills it gets a reward, and the next reset
is the jackpot:

```yaml
on-remaining:
  - at: [ 50% ]
    do:
      - summon{mob=zombie, name="<red>Mine Boss", id=boss, despawn=reset} @origin
      - message{m="<red>The mine boss is here!"} @playersNearMine
on-kill:
  - if: [ "mob{id=boss}" ]
    do:
      - money{amount=500} @trigger
      - popup{m="<gold>+$500", size=2} @trigger
      - nextvariant{v=jackpot}
      - message{m="<gold><trigger.name> <gray>killed the mine boss!"} @playersNearMine
```

`jackpot` is a variant of the mine. With `despawn=reset` a boss nobody killed goes when the mine resets.

Summon mobs where there's room: a mob inside solid blocks suffocates.

## Fighting in a mine

```yaml
on-death:
  - distance: 3                     # on top of the mine counts too
    if: [ pvp ]
    cooldown: 5m                    # per player who died, so friends can't farm it
    do:
      - money{amount=50} @killer
      - message{m="<red><killer.name> <gray>took out <red><trigger.name><gray>!"} @playersNearMine
```

Items for a player who just died drop where they died. Effects and experience don't reach them anymore.

## Deadly cold

Players near the mine slowly freeze, get slower and slower until they can't move, and freeze to death. Only
players carrying a special item (saved with `/cm item save fire_core`) stay warm:

```yaml
on-timer:
  - every: 1s
    do:
      - freeze{amount=10, slow=100, damage=5%, ramp=5%} @playersNearMine{d=10} ?!hasitem{i=@fire_core}
      - actionbar{m="<red>You are freezing to death!"} @playersNearMine{d=10} ?frozen ?!hasitem{i=@fire_core}
      - actionbar{m="<gold>Your fire core keeps you warm"} @playersNearMine{d=10} ?hasitem{i=@fire_core}
```

`amount=10` adds half a second of frost every second, so it takes 14 seconds to freeze fully. Then they lose 5% of
their max health, 10% the next second, 15% after that and so on, so even players with lots of health don't last
long. Once they leave, they thaw by themselves.

## Hot spots

Players near magma blocks in the mine take damage, more of it when they stand by lots of them. Players next to a
beacon in the mine get a speed boost:

```yaml
on-timer:
  - every: 1s
    do:
      - damage{amount=2} @playersNearMine ?nearblock{b=magma_block, r=3}
      - damage{amount=4} @playersNearMine ?nearblock{b=magma_block, r=3, amount=5}
      - actionbar{m="<gold>The heat is unbearable!"} @playersNearMine ?nearblock{b=magma_block, r=3}
      - potion{effect=speed, duration=2s, level=2} @playersNearMine ?nearblock{b=beacon, r=4}
```

Each player is checked once, no matter how many magma blocks are around them. To run something for each block
instead (and use the block as the origin, for particles), call a rule for each one with
`rule{r=...} @blocksInMine{b=magma_block}` and use `@playersInRadius` in that rule.

## A message after every reset, for all mines

In `config.yml`:

```yaml
mine-defaults:
  on-reset:
    - message{m="<gold><mine.display-name> <gray>has been reset!"} @playersNearMine
```
