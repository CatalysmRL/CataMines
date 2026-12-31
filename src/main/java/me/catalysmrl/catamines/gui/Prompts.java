package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.engine.rules.LineParser;
import me.catalysmrl.catamines.items.ItemLibrary;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.rules.RuleRegistry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Asks a player for values: in a window ({@link InputWindow}) where the server has dialogs, else in chat
 * ({@link ChatInput}).
 */
final class Prompts {

    private static final boolean WINDOWS = hasDialogs();

    private Prompts() {
    }

    /** Dialogs are newer than the oldest supported version. {@link InputWindow} must not load without them. */
    private static boolean hasDialogs() {
        try {
            Class.forName("io.papermc.paper.dialog.Dialog", false, Prompts.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /** All answers of a form. */
    record Answers(List<Field> fields, Map<String, String> values) {

        String get(String key) {
            return values.get(key);
        }

        /** Whether the answer isn't what the form started with. Only those are saved. */
        boolean changed(String key) {
            return fields.stream().anyMatch(field -> field.key().equals(key)
                    && !field.current().equals(values.get(key)));
        }
    }

    /** Thrown by what handles a form when an answer can't be used: nothing is saved and the player can correct it. */
    static final class Refused extends RuntimeException {

        private final transient Message message;
        private final transient Object[] args;

        Refused(Message message, Object... args) {
            super(message.key(), null, false, false);
            this.message = message;
            this.args = args;
        }
    }

    /** One question. An empty answer counts as cancelled, unless the input allows it. */
    static void ask(Menu menu, Message prompt, Input input, Consumer<String> onAnswer, Runnable onCancel,
            Object... args) {
        Player player = menu.player;
        Field field = input.field();
        Suggestions suggestions = suggestions(menu, prompt);
        if (!WINDOWS) {
            if (suggestions != null && suggestions.rules() != null)
                sendCatalog(menu, suggestions.rules());
            askInChat(menu, prompt, suggestions, null, onAnswer, onCancel, args);
            if (field instanceof Field.Text text && !text.current().isEmpty())
                ChatInput.showCurrent(player, text.current());
            return;
        }
        InputWindow.open(menu.plugin, player, new InputWindow.Window(title(menu), menu.clicked(),
                prompt.withoutPrefix(player, args), List.of(field), input.quicks(), input.colors(),
                suggestions, menu.plugin.getRuleRegistry()), answers -> {
                    String answer = answers.get(field.key());
                    if (answer.isEmpty() && !input.emptyAllowed())
                        onCancel.run();
                    else
                        onAnswer.accept(answer);
                    return null;
                }, onCancel);
    }

    /** @param askedAbout an answer similar names were offered for: the same one again is taken as it is */
    private static void askInChat(Menu menu, Message prompt, @Nullable Suggestions suggestions,
            @Nullable String askedAbout, Consumer<String> onAnswer, Runnable onCancel, Object... args) {
        Player player = menu.player;
        boolean list = suggestions != null && suggestions.rules() != null;
        ChatInput.ask(menu.plugin, player, suggestions == null ? List.of() : suggestions.names(),
                list ? ChatInput.LONG_TIMEOUT_TICKS : ChatInput.TIMEOUT_TICKS, prompt, answer -> {
            List<String> similar = suggestions == null ? List.of() : suggestions.similar(answer, askedAbout);
            if (similar.isEmpty()) {
                onAnswer.accept(answer);
                return;
            }
            askInChat(menu, prompt, suggestions, answer, onAnswer, onCancel, args);
            Message.GUI_INPUT_SIMILAR.send(player, answer, Component.join(JoinConfiguration.separator(
                    Component.text(", ")), similar.stream().map(name -> Component.text(name, NamedTextColor.AQUA)
                    .clickEvent(ClickEvent.suggestCommand(name))).toList()));
        }, onCancel, args);
    }

    /** Everything there is, to point at and to click, for a question in chat. */
    private static void sendCatalog(Menu menu, RuleCatalog.Kind kind) {
        Player player = menu.player;
        player.sendMessage(Component.empty());
        sendGroups(menu, kind);
        if (kind == RuleCatalog.Kind.ACTION)
            sendGroups(menu, RuleCatalog.Kind.TARGETER);
        player.sendMessage(Component.empty());
    }

    private static void sendGroups(Menu menu, RuleCatalog.Kind kind) {
        Player player = menu.player;
        boolean targeter = kind == RuleCatalog.Kind.TARGETER;
        Message click = targeter ? Message.GUI_CATALOG_CLICK_ADD : Message.GUI_CATALOG_CLICK;
        groups(menu.plugin.getRuleRegistry(), kind).forEach((group, entries) -> Message.GUI_CATALOG_LINE.send(player,
                group.label.component(player), Component.join(JoinConfiguration.separator(Component.text(", ")),
                        entries.stream().map(entry -> {
                            Component name = Component.text((targeter ? "@" : "") + entry.name(), NamedTextColor.AQUA)
                                    .hoverEvent(HoverEvent.showText(describe(player, entry).appendNewline()
                                            .append(click.component(player))));
                            return targeter ? name.insertion(" " + entry.example())
                                    : name.clickEvent(ClickEvent.suggestCommand(entry.example()));
                        }).toList())));
    }

    static Map<RuleCatalog.Group, List<RuleCatalog.Entry>> groups(RuleRegistry rules, RuleCatalog.Kind kind) {
        return RuleCatalog.groups(kind, switch (kind) {
            case ACTION -> rules.mainActionNames();
            case CONDITION -> rules.mainConditionNames();
            case TARGETER -> rules.mainTargeterNames();
        });
    }

    /** What it does, its options and an example. */
    static Component describe(Player player, RuleCatalog.Entry entry) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.text(entry.name(), NamedTextColor.AQUA));
        if (entry.key() != null)
            lines.addAll(Lang.get().lines(entry.key(), player));
        lines.add(Message.GUI_CATALOG_EXAMPLE.component(player, entry.example()));
        return Component.join(JoinConfiguration.newlines(), lines);
    }

    /** The names a question can be answered with, null if there's no list for it. */
    private static @Nullable Suggestions suggestions(Menu menu, Message prompt) {
        RuleRegistry rules = menu.plugin.getRuleRegistry();
        if (prompt == Message.GUI_PROMPT_ACTION)
            return new Suggestions(RuleCatalog.names(RuleCatalog.Kind.ACTION,
                    rules.mainActionNames()), Stream.concat(rules.actionNames().stream(),
                    Stream.of("delay", "wait")).toList(), Suggestions.ACTION, RuleCatalog.Kind.ACTION);
        if (prompt == Message.GUI_PROMPT_CONDITION)
            return new Suggestions(RuleCatalog.names(RuleCatalog.Kind.CONDITION, rules.mainConditionNames()).stream()
                    .filter(name -> !name.equals(LineParser.COMPARE)).toList(), rules.conditionNames(),
                    Suggestions.CONDITION, RuleCatalog.Kind.CONDITION);
        if (prompt == Message.GUI_PROMPT_BLOCK || prompt == Message.GUI_PROMPT_ADD_BLOCK)
            return new Suggestions(ids(Material::isBlock).toList(), List.of("air", "cave_air", "void_air"),
                    Suggestions.ID, null);
        if (prompt == Message.GUI_PROMPT_DROP_ITEM || prompt == Message.GUI_PROMPT_HOLOGRAM_ITEM)
            return new Suggestions(Stream.concat(menu.plugin.getItemLibrary().names().stream()
                    .map(name -> ItemLibrary.PREFIX + name), ids(Material::isItem)).toList(),
                    prompt == Message.GUI_PROMPT_DROP_ITEM ? List.of()
                            : Stream.concat(Stream.of("icon", "variant", "next-variant"), ids(Material::isBlock))
                                    .toList(), Suggestions.ID, null);
        return null;
    }

    private static Stream<String> ids(Predicate<Material> filter) {
        return Arrays.stream(Material.values()).filter(material -> !material.isLegacy() && !material.isAir()
                && filter.test(material)).map(material -> material.getKey().getKey());
    }

    /**
     * Several values at once; in chat it's a list to click ({@link ChatForm}). If {@code onAnswer} refuses them, they
     * can be corrected.
     */
    static void form(Menu menu, List<Field> fields, Consumer<Answers> onAnswer, Runnable onCancel) {
        Function<Map<String, String>, @Nullable Component> save = values -> {
            try {
                onAnswer.accept(new Answers(fields, values));
                return null;
            } catch (Refused e) {
                return WINDOWS ? e.message.withoutPrefix(menu.player, e.args)
                        : e.message.component(menu.player, e.args);
            }
        };
        if (WINDOWS)
            InputWindow.open(menu.plugin, menu.player, new InputWindow.Window(title(menu), menu.clicked(),
                    Component.empty(), fields, List.of(), Input.Colors.NONE, null, null), save,
                    onCancel);
        else
            ChatForm.open(menu.plugin, menu.player, clickedName(menu), fields, save, onCancel);
    }

    /**
     * The name of the button that was clicked. {@code ItemStack#effectiveName} is newer than the oldest supported
     * version.
     */
    private static Component clickedName(Menu menu) {
        ItemStack clicked = menu.clicked();
        ItemMeta meta = clicked == null ? null : clicked.getItemMeta();
        Component name = meta == null ? null : meta.displayName();
        return name == null ? title(menu) : name;
    }

    static Message name(Field.Audience.Who who) {
        return switch (who) {
            case IN_MINE -> Message.GUI_WINDOW_WHO_IN_MINE;
            case NEAR -> Message.GUI_WINDOW_WHO_NEAR;
            case WORLD -> Message.GUI_WINDOW_WHO_WORLD;
            case SERVER -> Message.GUI_WINDOW_WHO_SERVER;
        };
    }

    /** Who a targeter is for, in words if the list has it. */
    static Component audience(Player viewer, String targeter) {
        Field.Audience.Who who = Field.Audience.who(targeter);
        return who == null ? Component.text(targeter) : who == Field.Audience.Who.NEAR
                ? Message.GUI_WHO_NEAR.component(viewer, Field.Audience.distance(targeter))
                : name(who).component(viewer);
    }

    /** The menu's title without its color, which is made for the light background of a chest. */
    private static Component title(Menu menu) {
        return Component.text(PlainTextComponentSerializer.plainText().serialize(menu.title()));
    }
}
