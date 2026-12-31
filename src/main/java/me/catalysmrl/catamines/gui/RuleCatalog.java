package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.lang.Message;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The built-in actions, conditions and targeters as they are offered when a rule line is typed: in groups, each with
 * an example to start from. What they do is in the language files ({@code rules.*}). No Bukkit, so it can be unit
 * tested.
 */
final class RuleCatalog {

    enum Kind {
        ACTION, CONDITION, TARGETER
    }

    enum Group {
        MESSAGES(Message.GUI_CATALOG_MESSAGES),
        EFFECTS(Message.GUI_CATALOG_EFFECTS),
        REWARDS(Message.GUI_CATALOG_REWARDS),
        ITEMS(Message.GUI_CATALOG_ITEMS),
        PLAYERS(Message.GUI_CATALOG_PLAYERS),
        MINE(Message.GUI_CATALOG_MINE),
        WORLD(Message.GUI_CATALOG_WORLD),
        PLACE(Message.GUI_CATALOG_PLACE),
        FLOW(Message.GUI_CATALOG_FLOW),
        OTHER(Message.GUI_CATALOG_OTHER),
        TARGET_PLAYERS(Message.GUI_CATALOG_TARGET_PLAYERS),
        TARGET_PLACES(Message.GUI_CATALOG_TARGET_PLACES),
        /** Added by other plugins. */
        PLUGINS(Message.GUI_CATALOG_PLUGINS);

        final Message label;

        Group(Message label) {
            this.label = label;
        }
    }

    /** @param example a line that works, to change */
    record Entry(Kind kind, Group group, String name, String example) {

        /** Where the language files say what it does, null for those of other plugins. */
        @Nullable String key() {
            return group == Group.PLUGINS ? null : "rules." + kind.name().toLowerCase(Locale.ROOT) + "." + name;
        }
    }

    static final List<Entry> ENTRIES = List.of(
            new Entry(Kind.ACTION, Group.MESSAGES, "message",
                    "message{m=\"<gold>Nice find, <trigger.name>!\"} @trigger"),
            new Entry(Kind.ACTION, Group.MESSAGES, "actionbar",
                    "actionbar{m=\"<green>+5 coins\"} @trigger"),
            new Entry(Kind.ACTION, Group.MESSAGES, "popup",
                    "popup{m=\"<gold>+5\", duration=1s} @trigger"),
            new Entry(Kind.ACTION, Group.MESSAGES, "title",
                    "title{t=\"<gold>Jackpot!\", s=\"<gray>You found a diamond\"} @trigger"),
            new Entry(Kind.ACTION, Group.MESSAGES, "bossbar",
                    "bossbar{m=\"<gold>Jackpot!\", color=yellow, duration=10s, drain=true} @playersNearMine"),
            new Entry(Kind.ACTION, Group.MESSAGES, "broadcast",
                    "broadcast{m=\"<gold><trigger.name> <gray>found a diamond!\"}"),
            new Entry(Kind.ACTION, Group.EFFECTS, "sound",
                    "sound{s=entity.player.levelup, p=1.5} @trigger"),
            new Entry(Kind.ACTION, Group.EFFECTS, "particle",
                    "particle{p=happy_villager, amount=20} @origin"),
            new Entry(Kind.ACTION, Group.EFFECTS, "lightning",
                    "lightning @origin"),
            new Entry(Kind.ACTION, Group.EFFECTS, "firework",
                    "firework{type=star, colors=\"#ffd700,#ffffff\"} @origin"),
            new Entry(Kind.ACTION, Group.EFFECTS, "explosion",
                    "explosion{power=2} @origin"),
            new Entry(Kind.ACTION, Group.REWARDS, "money",
                    "money{amount=5-20} @trigger"),
            new Entry(Kind.ACTION, Group.REWARDS, "give",
                    "give{item=diamond, amount=1-3} @trigger"),
            new Entry(Kind.ACTION, Group.REWARDS, "xp",
                    "xp{amount=2-6} @trigger"),
            new Entry(Kind.ACTION, Group.REWARDS, "take",
                    "take{item=diamond, amount=1} @trigger"),
            new Entry(Kind.ACTION, Group.REWARDS, "drop",
                    "drop{item=diamond, amount=1-3, glow=aqua} @origin"),
            new Entry(Kind.ACTION, Group.REWARDS, "canceldrops",
                    "canceldrops"),
            new Entry(Kind.ACTION, Group.REWARDS, "command",
                    "command{c=\"say <trigger.name> found a diamond\"}"),
            new Entry(Kind.ACTION, Group.PLAYERS, "potion",
                    "potion{effect=haste, duration=30s, level=2} @trigger"),
            new Entry(Kind.ACTION, Group.PLAYERS, "freeze",
                    "freeze{amount=2s} @trigger"),
            new Entry(Kind.ACTION, Group.PLAYERS, "teleport",
                    "teleport{to=center} @trigger"),
            new Entry(Kind.ACTION, Group.PLAYERS, "launch",
                    "launch{y=1.2} @trigger"),
            new Entry(Kind.ACTION, Group.PLAYERS, "heal",
                    "heal{amount=4} @trigger"),
            new Entry(Kind.ACTION, Group.PLAYERS, "feed",
                    "feed{amount=6} @trigger"),
            new Entry(Kind.ACTION, Group.PLAYERS, "damage",
                    "damage{amount=4} @trigger"),
            new Entry(Kind.ACTION, Group.PLAYERS, "ignite",
                    "ignite{duration=3s} @trigger"),
            new Entry(Kind.ACTION, Group.PLAYERS, "extinguish",
                    "extinguish @trigger"),
            new Entry(Kind.ACTION, Group.PLAYERS, "damagetool",
                    "damagetool{amount=5} @trigger"),
            new Entry(Kind.ACTION, Group.PLAYERS, "hardness",
                    "hardness{h=10} @trigger"),
            new Entry(Kind.ACTION, Group.PLAYERS, "closeinventory",
                    "closeinventory @trigger"),
            new Entry(Kind.ACTION, Group.WORLD, "setblock",
                    "setblock{block=bedrock, duration=10s, then=original} @origin"),
            new Entry(Kind.ACTION, Group.WORLD, "glow",
                    "glow{color=gold, duration=10s} @origin"),
            new Entry(Kind.ACTION, Group.WORLD, "breakblocks",
                    "breakblocks{shape=cube, radius=1}"),
            new Entry(Kind.ACTION, Group.WORLD, "summon",
                    "summon{mob=silverfish, amount=3} @origin"),
            new Entry(Kind.ACTION, Group.WORLD, "mythicskill",
                    "mythicskill{skill=MySkill} @trigger"),
            new Entry(Kind.ACTION, Group.WORLD, "reset",
                    "reset"),
            new Entry(Kind.ACTION, Group.WORLD, "nextvariant",
                    "nextvariant{variant=default}"),
            new Entry(Kind.ACTION, Group.FLOW, "setvar",
                    "setvar{var=player.streak, value=0}"),
            new Entry(Kind.ACTION, Group.FLOW, "addvar",
                    "addvar{var=player.streak, amount=1}"),
            new Entry(Kind.ACTION, Group.FLOW, "delvar",
                    "delvar{var=player.streak}"),
            new Entry(Kind.ACTION, Group.FLOW, "delay",
                    "delay 2s"),
            new Entry(Kind.ACTION, Group.FLOW, "cancel",
                    "cancel"),
            new Entry(Kind.ACTION, Group.FLOW, "rule",
                    "rule{r=my_rule}"),
            new Entry(Kind.ACTION, Group.FLOW, "random",
                    "random{rules=\"treasure:10, trap:30\"}"),
            new Entry(Kind.ACTION, Group.FLOW, "skript",
                    "skript{function=myFunction} @trigger"),
            new Entry(Kind.CONDITION, Group.ITEMS, "tool",
                    "tool{type=pickaxe, tier=iron}"),
            new Entry(Kind.CONDITION, Group.ITEMS, "correcttool",
                    "correcttool"),
            new Entry(Kind.CONDITION, Group.ITEMS, "click",
                    "click{c=left}"),
            new Entry(Kind.CONDITION, Group.ITEMS, "enchant",
                    "enchant{e=fortune, min=2}"),
            new Entry(Kind.CONDITION, Group.ITEMS, "holding",
                    "holding{item=diamond_pickaxe}"),
            new Entry(Kind.CONDITION, Group.ITEMS, "hasitem",
                    "hasitem{item=diamond, amount=5}"),
            new Entry(Kind.CONDITION, Group.PLAYERS, "permission",
                    "permission{p=mines.vip}"),
            new Entry(Kind.CONDITION, Group.PLAYERS, "gamemode",
                    "gamemode{m=survival}"),
            new Entry(Kind.CONDITION, Group.PLAYERS, "sneaking",
                    "sneaking"),
            new Entry(Kind.CONDITION, Group.PLAYERS, "sprinting",
                    "sprinting"),
            new Entry(Kind.CONDITION, Group.PLAYERS, "flying",
                    "flying"),
            new Entry(Kind.CONDITION, Group.PLAYERS, "swimming",
                    "swimming"),
            new Entry(Kind.CONDITION, Group.PLAYERS, "gliding",
                    "gliding"),
            new Entry(Kind.CONDITION, Group.PLAYERS, "inwater",
                    "inwater"),
            new Entry(Kind.CONDITION, Group.PLAYERS, "onground",
                    "onground"),
            new Entry(Kind.CONDITION, Group.PLAYERS, "mining",
                    "mining"),
            new Entry(Kind.CONDITION, Group.PLAYERS, "health",
                    "health{max=6}"),
            new Entry(Kind.CONDITION, Group.PLAYERS, "food",
                    "food{min=10}"),
            new Entry(Kind.CONDITION, Group.PLAYERS, "level",
                    "level{min=30}"),
            new Entry(Kind.CONDITION, Group.PLAYERS, "haseffect",
                    "haseffect{effect=haste}"),
            new Entry(Kind.CONDITION, Group.PLAYERS, "frozen",
                    "frozen{min=50}"),
            new Entry(Kind.CONDITION, Group.PLAYERS, "money",
                    "money{min=100}"),
            new Entry(Kind.CONDITION, Group.PLAYERS, "mob",
                    "mob{type=zombie}"),
            new Entry(Kind.CONDITION, Group.PLAYERS, "pvp",
                    "pvp"),
            new Entry(Kind.CONDITION, Group.MINE, "blocksleft",
                    "blocksleft{max=10%}"),
            new Entry(Kind.CONDITION, Group.MINE, "variant",
                    "variant{v=default}"),
            new Entry(Kind.CONDITION, Group.MINE, "nextvariant",
                    "nextvariant{v=default}"),
            new Entry(Kind.CONDITION, Group.MINE, "inregion",
                    "inregion{r=main}"),
            new Entry(Kind.CONDITION, Group.MINE, "blocktype",
                    "blocktype{b=diamond_ore}"),
            new Entry(Kind.CONDITION, Group.MINE, "resetcause",
                    "resetcause{c=timer}"),
            new Entry(Kind.CONDITION, Group.PLACE, "world",
                    "world{w=world}"),
            new Entry(Kind.CONDITION, Group.PLACE, "y",
                    "y{max=20}"),
            new Entry(Kind.CONDITION, Group.PLACE, "biome",
                    "biome{b=desert}"),
            new Entry(Kind.CONDITION, Group.PLACE, "daytime",
                    "daytime{t=night}"),
            new Entry(Kind.CONDITION, Group.PLACE, "weather",
                    "weather{w=rain}"),
            new Entry(Kind.CONDITION, Group.PLACE, "nearblock",
                    "nearblock{b=magma_block, r=3}"),
            new Entry(Kind.CONDITION, Group.OTHER, "chance",
                    "chance{c=10}"),
            new Entry(Kind.CONDITION, Group.OTHER, "compare",
                    "<mine.players> >= 3"),
            new Entry(Kind.TARGETER, Group.TARGET_PLAYERS, "trigger",
                    "@trigger"),
            new Entry(Kind.TARGETER, Group.TARGET_PLAYERS, "killer",
                    "@killer"),
            new Entry(Kind.TARGETER, Group.TARGET_PLAYERS, "playersInMine",
                    "@playersInMine"),
            new Entry(Kind.TARGETER, Group.TARGET_PLAYERS, "playersMining",
                    "@playersMining"),
            new Entry(Kind.TARGETER, Group.TARGET_PLAYERS, "playersNearMine",
                    "@playersNearMine{d=10}"),
            new Entry(Kind.TARGETER, Group.TARGET_PLAYERS, "playersInRadius",
                    "@playersInRadius{r=10}"),
            new Entry(Kind.TARGETER, Group.TARGET_PLAYERS, "playersInRegion",
                    "@playersInRegion{r=main}"),
            new Entry(Kind.TARGETER, Group.TARGET_PLAYERS, "nearestPlayer",
                    "@nearestPlayer"),
            new Entry(Kind.TARGETER, Group.TARGET_PLAYERS, "randomPlayer",
                    "@randomPlayer{amount=1, from=mine}"),
            new Entry(Kind.TARGETER, Group.TARGET_PLAYERS, "world",
                    "@world"),
            new Entry(Kind.TARGETER, Group.TARGET_PLAYERS, "server",
                    "@server"),
            new Entry(Kind.TARGETER, Group.TARGET_PLACES, "origin",
                    "@origin"),
            new Entry(Kind.TARGETER, Group.TARGET_PLACES, "mineCenter",
                    "@mineCenter"),
            new Entry(Kind.TARGETER, Group.TARGET_PLACES, "randomInMine",
                    "@randomInMine{amount=5}"),
            new Entry(Kind.TARGETER, Group.TARGET_PLACES, "blocksNear",
                    "@blocksNear{b=diamond_ore, r=5}"),
            new Entry(Kind.TARGETER, Group.TARGET_PLACES, "blocksInMine",
                    "@blocksInMine{b=diamond_ore, amount=50}"),
            new Entry(Kind.TARGETER, Group.TARGET_PLACES, "adjacent",
                    "@adjacent"),
            new Entry(Kind.TARGETER, Group.TARGET_PLACES, "vein",
                    "@vein"),
            new Entry(Kind.TARGETER, Group.TARGET_PLACES, "randomNear",
                    "@randomNear{amount=3, r=5}"),
            new Entry(Kind.TARGETER, Group.TARGET_PLACES, "ring",
                    "@ring{r=2, amount=16}"),
            new Entry(Kind.TARGETER, Group.TARGET_PLACES, "sphere",
                    "@sphere{r=2, amount=40}"),
            new Entry(Kind.TARGETER, Group.TARGET_PLACES, "line",
                    "@line"),
            new Entry(Kind.TARGETER, Group.TARGET_PLACES, "spiral",
                    "@spiral{r=1, height=3}"),
            new Entry(Kind.TARGETER, Group.TARGET_PLACES, "regionCenter",
                    "@regionCenter{r=main}"));

    private RuleCatalog() {
    }

    /** @param registered every main name there is, with those of other plugins */
    static Map<Group, List<Entry>> groups(Kind kind, Collection<String> registered) {
        Map<Group, List<Entry>> groups = new EnumMap<>(Group.class);
        for (Entry entry : ENTRIES)
            if (entry.kind() == kind)
                groups.computeIfAbsent(entry.group(), g -> new ArrayList<>()).add(entry);
        for (String name : registered)
            if (find(kind, name) == null)
                groups.computeIfAbsent(Group.PLUGINS, g -> new ArrayList<>()).add(new Entry(kind, Group.PLUGINS, name,
                        kind == Kind.TARGETER ? "@" + name : name));
        return groups;
    }

    /** @param name without @, any case */
    static @Nullable Entry find(Kind kind, String name) {
        return ENTRIES.stream().filter(entry -> entry.kind() == kind && entry.name().equalsIgnoreCase(name))
                .findFirst().orElse(null);
    }

    /** An action line with another targeter; it's added after the action if there's none yet. */
    static String withTargeter(String line, String targeter) {
        int end = line.length();
        for (int i = 0; i < line.length(); i = next(line, i)) {
            boolean starts = i == 0 || Character.isWhitespace(line.charAt(i - 1));
            if (starts && line.charAt(i) == '@') {
                int after = i;
                while (after < line.length() && !Character.isWhitespace(line.charAt(after)))
                    after = next(line, after);
                return line.substring(0, i) + targeter + line.substring(after);
            }
            if (starts && line.charAt(i) == '?') {
                end = i;
                break;
            }
        }
        return (line.substring(0, end).strip() + " " + targeter + " " + line.substring(end)).strip();
    }

    /** The position after the character at {@code i}, or after the whole {@code {...}} or quoted text there. */
    private static int next(String line, int i) {
        char open = line.charAt(i);
        if (open == '"' || open == '\'') {
            for (int j = i + 1; j < line.length(); j++) {
                if (line.charAt(j) == '\\')
                    j++;
                else if (line.charAt(j) == open)
                    return j + 1;
            }
            return line.length();
        }
        if (open != '{')
            return i + 1;
        int j = i + 1;
        while (j < line.length() && line.charAt(j) != '}')
            j = next(line, j);
        return Math.min(j + 1, line.length());
    }

    /** The names to offer, with those of other plugins. */
    static List<String> names(Kind kind, Collection<String> names) {
        return groups(kind, names).values().stream().flatMap(List::stream).map(Entry::name).toList();
    }
}
