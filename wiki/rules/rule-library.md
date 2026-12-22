# Rule library and delays

## Rule library

Rules used in many places can be written once in `plugins/CataMines/rules.yml` and called from any action line with
`rule{r=<name>, ...}`, like a MythicMobs skill:

```yaml
# rules.yml
jackpot:
  params:                          # name: default value; ~ means it must be given
    amount: 100
    sound: entity.player.levelup
  cooldown: 10s
  do:
    - money{amount=<param.amount>} @trigger
    - sound{s=<param.sound>} @trigger
    - message{m="<gold><trigger.name> <gray>hit the jackpot of <gold><param.amount>!"} @playersNearMine
announce:
  params: [ text ]                 # a list: all must be given
  do:
    - message{m="<param.text>"} @playersNearMine
cheer:                             # just actions, no parameters
  - sound{s=entity.villager.yes} @trigger
```

```yaml
# a mine
on-break:
  - if: [ "chance{c=0.1}" ]
    do:
      - rule{r=jackpot, amount=500} @trigger
      - rule{r=announce, text="<trigger.name> found the jackpot!"}
```

- The rule runs once for each target of the line. Inside it, `@trigger` (and `<trigger.name>`, player variables,
  `if:` and the cooldown) is that target. The block, mine and other placeholders stay those of the event.
- Parameter values are filled in by the caller: `finder=<trigger.name>` passes the name of the player who broke the
  block, even when the rule is called for others.
- `if:`, `do:` and `cooldown:` work like in mines; `match:` and `at:` don't. Rules can call other rules.
- Unknown rules and parameters are reported when the mines load. `/cm reload` reloads `rules.yml`.

## Random rules

`random{rules="..."}` runs one rule of the list. A bigger weight makes a rule more likely, `nothing` does nothing:

```yaml
# rules.yml
treasure:
  - give{item=diamond, amount=1-3} @trigger
  - popup{m="<aqua>Treasure!"} @trigger
trap:
  - summon{mob=zombie}
```

```yaml
# a mine
on-break:
  - random{rules="treasure:10, trap:30, nothing:60"}
```

Every target gets its own pick. A rule without a weight has weight 1, and weights can be math, like
`treasure:<var.player.luck>`. Other arguments are passed as parameters to the rules that have them.

## Delays

A `delay` line pauses: the lines after it run that much later. In ticks (20 ticks = 1 second) or with a unit:

```yaml
on-break:
  - if: [ "chance{c=0.5}" ]
    do:
      - title{t="<gold>Jackpot!"} @trigger
      - delay 1s
      - sound{s=entity.firework_rocket.launch} @trigger
      - delay 10
      - money{amount=500} @trigger
```

- Lines after a delay see the mine as it is then: `<mine.remaining>` has changed, and `@playersNearMine` finds whoever
  is near by then. The block placeholders keep the broken block.
- What's waiting is dropped if the player leaves, the mine is deleted or `/cm reload` runs.
- In a `do:` list, a delay holds back the lines after it in that list.
- Written as a line of its own under a trigger, like in MythicMobs, a delay holds back the rules after it in that list:

  ```yaml
  on-break:
    - title{t="<red>The ground shakes..."} @trigger
    - delay 2s
    - lightning @origin
    - if: [ "chance{c=50}" ]
      do: [ "summon{mob=zombie} @origin" ]
  ```

  A `final` rule before the delay still stops everything after it, and a rule with `match:` after it is checked
  when the block breaks. A delay at the very end has nothing to wait for and is reported as a problem.
- `cancel` and `canceldrops` can't come after a delay.

## Repeats

To run a library rule several times, add `repeat` and, to space the runs out, `every`. Inside, `<repeat.number>`
counts the runs from 1 and `<repeat.total>` is how many there are:

```yaml
# rules.yml
countdown:
  - title{t="<red>Resetting soon", s="<gray><repeat.number>/<repeat.total>"} @playersNearMine
  - sound{s=block.note_block.pling} @playersNearMine

# a mine
on-warning:
  - at: [ 5s ]
    do:
      - rule{r=countdown, repeat=5, every=1s}
```

A rule with a `cooldown` checks it on every run, so `repeat` on such a rule runs it only once.
