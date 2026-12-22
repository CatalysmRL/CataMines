# Commands and permissions

The command is `/catamines`, or short `/cm` (also `/cmine`, `/cmines`). Tab completion shows what each command
takes.

## Commands

| Command | |
|---|---|
| `/cm help [page\|command]` | Lists the commands you can use, a page per topic. Hover over a command to see how to type it, click it to start typing it. A command typed without anything after it (like `/cm region`) shows how to use it, and so does `/cm help <command>`. |
| `/cm gui [mine]` | Opens the menus (`/cm menu`). Without a mine, you're back in the menu you had open last, so you can edit something, try it out and carry on where you were. |
| `/cm list [page]` | Lists all mines, the newest first (the menu too). Click a mine for its details. |
| `/cm stats [player]` | Shows how many blocks you or a player mined, in total and per mine. |
| `/cm top [mine]` | Lists the 10 players who mined the most blocks, everywhere or in one mine. |
| `/cm info [mine]` | Shows a mine's regions, variants, reset conditions, blocks left and problems. Without a name, the mine you're in (with a list to pick from where several overlap). Click a region to teleport there. |
| `/cm create <mine> [clipboard\|schematic]` | Creates a mine from your WorldEdit selection, or from your clipboard or a [schematic](mines.md#schematics). |
| `/cm delete <mine>` | Deletes a mine. |
| `/cm rename <mine[:variant]> <new-name>` | Renames a mine, or one of its variants. The current name is suggested, so a typo is quick to fix. |
| `/cm copy <mine> <new-name> [here]` | Makes a [copy](mines.md#copying-a-mine) of a mine at your selection, or with `here` where you stand (`/cm clone`). |
| `/cm displayname <mine> <display name>` | Sets the name shown in messages and menus. The current one is suggested, to change a small part of it. |
| `/cm set <mine[:variant[:region]]> <block> [weight]` | Adds a block or changes its weight (how common it is compared to the others, default 100). |
| `/cm unset <mine[:variant[:region]]> <block\|*>` | Removes a block wherever it is in the mine (every variant and step), or only where you name. `*` removes every block. Undo with `/cm undo`. |
| `/cm pattern <mine[:variant[:region]]> <pattern>` | Fills a step with a WorldEdit pattern. |
| `/cm region add <mine> <name> [clipboard\|schematic]` | Adds a region: your selection, your clipboard or a [schematic](mines.md#schematics). |
| `/cm region remove <mine:region>` | Removes a region no step uses. |
| `/cm region rename <mine:region> <new-name>` | Renames a region, in the steps that fill it and the rules that name it too. |
| `/cm variant add <mine> <name> [copy-of]` | Adds a variant: an empty block list on the first region (fill it with `/cm set <mine:name> <block>`), or a copy of another variant. |
| `/cm variant remove <mine:variant>` | Removes a variant (not the last one). |
| `/cm variant rename <mine:variant> <new-name>` | Renames a variant, like `/cm rename <mine:variant>`. |
| `/cm variant weight <mine[:variant]> <weight>` | How often the variant is picked, compared to the others. |
| `/cm region cut <mine:region> below\|above <y\|here>` | Cuts a sphere region: `below 64` keeps y 64 and up (a [dome](mines.md#domes-and-bowls)), `above 63` keeps 63 and down. `here` is where you stand. `/cm region cut <mine:region> none` makes it whole again. |
| `/cm redefine <mine[:region]>` | Moves a region to your WorldEdit selection. |
| `/cm select <mine[:region]>` | Selects a region with WorldEdit (`/cm sel`), to change it and `/cm redefine` it, or to build around it. A cut sphere selects the whole sphere, a schematic region the box around it. |
| `/cm show <mine[:region]>` | Shows the outline of a mine's regions (or one region) with particles for a minute, each region in its own color. Only you see it. Run it again to hide it. |
| `/cm reset <mine[:variant]>` | Resets a mine. With a variant (`/cm reset gold:special`) it fills that one; the variant rolled for the next reset still comes after it. |
| `/cm timer <mine> <time\|off>` | Resets the mine this often: `10m`, `1h30m`, or `90` for seconds (`/cm delay`). |
| `/cm remaining <mine> <amount\|off>` | Resets the mine once this many blocks or fewer are left: a percent (`25%`) or a number of blocks (`100`, `0` = fully mined). The old name `/cm resetpercentage` works too. |
| `/cm worldguard <mine> [remove]` | Creates a [WorldGuard region](integrations.md#worldguard-and-other-protection) for the mine so players can mine it, or removes it (`/cm wg`). |
| `/cm teleport <mine[:region]> [players]` | Teleports you or other players (`@a` works too) to the top of a mine, or of one of its regions (`/cm tp`). |
| `/cm hologram add <mine> [preset]` | Adds a [hologram](mines.md#holograms) at your eye height, with a [preset](mines.md#presets-and-defaults) of `holograms.yml` if you name one (`/cm holo`). |
| `/cm hologram edit <mine> [number]` | Opens the menu of a hologram: that number, else the one nearest to you, else the list of the mine's holograms. Sneaking + right clicking a hologram opens it too. |
| `/cm hologram preset <mine> <preset>` | Gives the hologram nearest to you a preset; `none` takes it off. |
| `/cm hologram move <mine> [number]` | Moves a hologram to your eye height: that number (1 is the first one in the list), else the one nearest to you. |
| `/cm hologram remove <mine> [number]` | Removes a hologram: that number, else the one nearest to you. |
| `/cm hologram text <mine> <line 1>\|<line 2>...` | Changes the text of the hologram nearest to you; `default` for its preset's or the language file's. |
| `/cm item save\|give\|list\|delete ...` | The [item library](drops.md#item-library): `save <name>`, `give <name> [players] [amount]` (`@a` works too), `list [page]` (hover to see an item) and `delete <name>`. |
| `/cm var set\|add\|delete\|get\|clear <variable> ...` | Changes [variables](rules/variables.md#from-commands) from the console, other plugins or a store, like `/cm var set global.booster 1 for 1h`. |
| `/cm reload [mine]` | Reloads mine files, `config.yml`, `items.yml`, `rules.yml`, `drop-tables.yml`, `holograms.yml` and the language files. |
| `/cm version` | Shows the versions of CataMines, the server, WorldEdit, Java and the plugins CataMines works with. Click the last line to copy them all, then paste them into a bug report. |
| `/cm undo`, `/cm redo` | Undoes or redoes your last change, from commands or the menus. |
| `/cm confirm` | Confirms a change to many mines at once. |

### Targets

Mine commands take a target:

- `gold`: the mine `gold`
- `gold:center`: the region `center` of the mine (`region`, `redefine`)
- `gold:jackpot:center`: the block list of variant `jackpot` that fills `center` (`set`, `unset`, `pattern`)
- `gold:jackpot:center#2`: when several steps of `jackpot` fill `center` (layers), only the 2nd of them. Without
  the number, all of them
- `gold:jackpot`: the first block list of variant `jackpot`
- `*` for every mine, like `/cm reset *` (needs `catamines.admin` and a `/cm confirm`), or `gold:*` for every
  variant or region of a mine

## Permissions

Every command has the permission `catamines.<command>`, like `catamines.reset`. Mine commands also accept
`catamines.<command>.<mine>` for one mine only, like `catamines.reset.gold`.

| Permission | |
|---|---|
| `catamines.*` | Every command. |
| `catamines.admin` | Use `*` to target every mine at once. |
| `catamines.gui` | Open the menus. Changes in them need the permission of the matching command. |
| `catamines.settings` | Change mine settings in the menus. |
| `catamines.updates` | Hear about new CataMines versions when joining (turn the check off with `update-check: false` in `config.yml`). |

The others default to operators.

### Admin permissions

These are **not** part of `catamines.*`. The first two give the power to run commands as the console: only give
them to people you would trust with console access.

| Permission | |
|---|---|
| `catamines-admin.rules` | Edit rules in the menus (rules can run console commands). `catamines-admin.rules.<mine>` for one mine. |
| `catamines-admin.nbt` | Use blocks with NBT in `/cm set`, `/cm pattern` and the menus (command blocks, signs with click events). |
| `catamines-admin.bypass` | Mine without meeting a mine's `break-requires`, and in suspended mines. Nobody has it by default, not even operators, so you can test your requirements while opped. |

`rules` and `nbt` default to op. Rules and NBT in mine files written by hand always work, since only people with
access to the server's files can write those.
