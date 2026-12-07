# Messages and languages

## Language files

All texts are in `plugins/CataMines/lang/`, one file per language (`en.yml`, ...). Each file starts with what
players see (the `mine:` messages and the `time:` format), then errors, commands and the menus.

Edit them freely: your changes are kept. When CataMines updates, new texts are added, and texts you never changed
get the improved defaults. The previous file is kept as `<lang>.yml.old`. `/cm reload` loads your changes.

Set the language in `config.yml`:

```yaml
language: en       # or auto: each player sees their own game language, when there's a file for it
```

To translate, copy `en.yml` to a new file like `de.yml` and translate the texts. A text missing in your file falls
back to English. Translations are welcome on [GitHub](https://github.com/CatalysmRL/CataMines)!

## Formatting

Texts use [MiniMessage](https://docs.advntr.dev/minimessage/format.html): `<red>`, `<bold>`, `<#ff8800>`,
`<gradient:gold:yellow>...</gradient>`, hover and click events. Old `&` color codes work too.

- `<prefix>` inserts the prefix, which is set once at the top of the file.
- Words in angle brackets like `<mine>` are filled in by CataMines. Each text lists the ones it has.
- Texts can be one line or a list of lines. The menu items under `gui:` have a `name` and a `lore` list.

**Numbers.** `<count:rule:rules>` is the word that fits a number: "1 rule", "5 rules". Languages with more forms
give them per number or range, the last one for all other numbers: `<count:'1=reguła':'2-4=reguły':'reguł'>`.

**Times.** Wherever a text has a time, there are three styles: `<time>` (`7:45`, or just `5` under a minute),
`<time-short>` (`7m45s`) and `<time-long>` (`7 minutes 45 seconds`). The words for `<time-long>` are in the `time:`
section of the file, also per number or range.

**Keys.** `<key:key.drop>` shows the key a player has bound for an action, like `Q`.

## Your own texts

The `custom:` section holds texts of your own. Use them in rules and settings with `<lang:custom.your-key>`, and
each player sees them in their language:

```yaml
# lang/en.yml
custom:
  vip-bonus: "<gold>VIP bonus!"
```

```yaml
# a mine
on-break:
  - message{m="<lang:custom.vip-bonus>"} @trigger ?permission{p=vip}
```

## Mine messages

The warning, reset message and countdown of a mine (see [Settings](settings.md#messages)) take their text from the
first of these that has one:

1. the mine's own `warning-text`, `reset-text` or `countdown-text`
2. the same in `mine-defaults` in `config.yml`, for all mines
3. the language file (`mine.warning`, `mine.reset`, `mine.countdown`), translated per player
