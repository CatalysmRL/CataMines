# Targeters

Who or where an action applies to. Without a targeter, it's `@trigger`.

## Players

| Targeter | |
|---|---|
| `@trigger` | The player who caused it: who broke the block, entered the mine, ... |
| `@playersInMine` | Players inside the mine (not those standing on top of it) |
| `@playersNearMine` (`@pnm`) | Players in the mine or within `d` blocks of it (default `d=10`) |
| `@playersInRadius` (`@pir`) | Players within `r` blocks (default 10) of the broken block, or of the mine's middle |

```yaml
on-reset:
  - message{m="<gold><mine.display-name> <gray>has been reset!"} @playersNearMine{d=20}
```

!!! note "Triggers without a player"
    `on-reset`, `on-warning` and `on-timer` have no player. There, `@trigger` runs the action once without one:
    console commands work, but messages go nowhere. Use `@playersNearMine` or `@playersInMine` to reach players.

## Places

These pick places instead of players. Particles, sounds, drops, lightning and console commands work there; actions
for players (messages, money, potions, ...) skip places.

| Targeter | |
|---|---|
| `@origin` (`@block`) | Where it happened: the broken or placed block, the player for `on-enter`/`on-leave`, otherwise the mine's middle |
| `@mineCenter` (`@center`) | The middle of the mine |
| `@randomInMine` (`@rim`) | `amount` random blocks in the mine (default 1, max 200); `air=true` only picks mined-out ones |
| `@randomNear` (`@rnear`) | `amount` random places within `r` blocks of the origin (defaults 1 and 5) |
| `@ring` | `amount` places in a flat circle of radius `r` around the origin (defaults 12 and 3) |

```yaml
on-break:
  - if: [ "chance{c=1}" ]
    do:
      - particle{p=totem_of_undying, amount=40, spread=0.5} @origin
      - sound{s=entity.player.levelup} @origin
      - particle{p=dust, color=#ffd700, amount=5} @ring{r=2, amount=16}
```
