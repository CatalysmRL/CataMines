package me.catalysmrl.catamines.gui;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.rules.RuleRegistry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A window (a Minecraft dialog) with {@link Field}s to fill in. Sliders can be swapped for text fields, for values they
 * can't reach, and colors can be mixed. Only for servers with dialogs: use it through {@link Prompts}. Callbacks run on
 * the main thread.
 */
final class InputWindow {

    private static final int WIDTH = 300, BUTTON = 150, COLOR_BUTTON = 90, ENTRY_BUTTON = 110;
    private static final int MAX_LENGTH = 8192;

    /**
     * @param item shown at the top, null for none
     * @param text what the window is for
     * @param suggestions names for the only field, null for none
     * @param rules       for questions about actions and conditions
     */
    record Window(Component title, @Nullable ItemStack item, Component text, List<Field> fields,
            List<Input.Quick> quicks, Input.Colors colors, @Nullable Suggestions suggestions,
            @Nullable RuleRegistry rules) {
    }

    private final Plugin plugin;
    private final Player player;
    private final Window window;
    private final Function<Map<String, String>, @Nullable Component> onAnswer;
    private final Runnable onCancel;
    /** The last answer similar names were offered for: the same one again is taken as it is. */
    private @Nullable String askedAbout;

    private InputWindow(Plugin plugin, Player player, Window window,
            Function<Map<String, String>, @Nullable Component> onAnswer, Runnable onCancel) {
        this.plugin = plugin;
        this.player = player;
        this.window = window;
        this.onAnswer = onAnswer;
        this.onCancel = onCancel;
    }

    /**
     * Closes the player's menu and shows the window.
     *
     * @param onAnswer gets every field's answer by its key; returns what's wrong with them to ask again, or null
     */
    static void open(Plugin plugin, Player player, Window window,
            Function<Map<String, String>, @Nullable Component> onAnswer, Runnable onCancel) {
        player.closeInventory();
        new InputWindow(plugin, player, window, onAnswer, onCancel).show(window.fields(), null);
    }

    /** @param problem shown above the fields */
    private void show(List<Field> fields, @Nullable Component problem) {
        List<DialogInput> inputs = new ArrayList<>();
        for (int i = 0; i < fields.size(); i++)
            addInputs(inputs, "f" + i, fields.get(i), fields.size() > 1);
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(button(Message.GUI_WINDOW_SAVE.component(player), BUTTON,
                response -> submit(filled(fields, response))));
        Suggestions suggestions = window.suggestions();
        RuleCatalog.Entry about = null;
        if (suggestions != null && suggestions.rules() != null) {
            about = suggestions.entry(fields.getFirst().current());
            Prompts.groups(window.rules(), suggestions.rules()).forEach((group, entries) -> buttons.add(button(
                    group.label.component(player), BUTTON, response -> catalog(filled(fields, response),
                            group.label.component(player), entries))));
            if (suggestions.rules() == RuleCatalog.Kind.ACTION)
                buttons.add(button(Message.GUI_WINDOW_TARGETER.component(player), BUTTON,
                        response -> targeters(filled(fields, response))));
        }
        boolean colors = window.colors() != Input.Colors.NONE;
        int width = colors ? COLOR_BUTTON : BUTTON;
        for (Input.Quick quick : window.quicks())
            buttons.add(answer(quick.label().component(player), width, fields, quick.answer()));
        if (fields.stream().anyMatch(field -> field instanceof Field.Sliders
                || field instanceof Field.Audience audience && !audience.typed()))
            buttons.add(button(Message.GUI_WINDOW_TYPE.component(player), BUTTON,
                    response -> show(asTexts(filled(fields, response)), null)));
        if (fields.stream().anyMatch(InputWindow::isTypedAudience))
            buttons.add(button(Message.GUI_WINDOW_WHO_LIST.component(player), BUTTON,
                    response -> show(filled(fields, response).stream().<Field>map(field ->
                            field instanceof Field.Audience audience ? audience.asList() : field).toList(), null)));
        if (colors) {
            boolean solid = window.colors() == Input.Colors.HEX_SOLID;
            Consumer<String> pick = color -> onAnswer.apply(Map.of(fields.getFirst().key(), color));
            colorButtons(buttons, () -> show(fields, null), solid, pick,
                    response -> filled(fields, response).getFirst().current());
        }
        for (int i = 0; i < fields.size(); i++) {
            int index = i;
            if (fields.get(i) instanceof Field.Color)
                buttons.add(button(Message.GUI_WINDOW_PICK_COLOR.component(player), BUTTON,
                        response -> pickColor(filled(fields, response), index)));
        }
        show(problem != null ? problem : about != null ? Prompts.describe(player, about) : window.text(), inputs,
                buttons, colors ? 4 : 2,
                button(Message.GUI_WINDOW_CANCEL.component(player), BUTTON, response -> onCancel.run()));
    }

    /** Saves, or first offers similar names for one that doesn't exist. */
    private void submit(List<Field> filled) {
        Suggestions suggestions = window.suggestions();
        String typed = filled.getFirst().current();
        List<String> similar = suggestions == null ? List.of() : suggestions.similar(typed, askedAbout);
        if (similar.isEmpty()) {
            save(filled);
            return;
        }
        askedAbout = typed;
        List<DialogInput> inputs = new ArrayList<>();
        addInputs(inputs, "f0", filled.getFirst(), false);
        List<ActionButton> buttons = new ArrayList<>();
        for (String name : similar)
            buttons.add(button(Component.text(name), BUTTON, response -> pick(filled, name, suggestions)));
        buttons.add(button(Message.GUI_WINDOW_SAVE.component(player), BUTTON,
                response -> submit(filled(filled, response))));
        show(Message.GUI_WINDOW_SIMILAR.component(player, typed), inputs, buttons, 2,
                button(Message.GUI_WINDOW_CANCEL.component(player), BUTTON, response -> onCancel.run()));
    }

    /** A page with a group of actions or conditions. A picked one puts its example into the field. */
    private void catalog(List<Field> fields, Component group, List<RuleCatalog.Entry> entries) {
        List<ActionButton> buttons = new ArrayList<>();
        for (RuleCatalog.Entry entry : entries)
            buttons.add(entryButton(entry, entry.name(),
                    response -> show(List.of(fields.getFirst().with(entry.example())), null)));
        show(Component.join(JoinConfiguration.newlines(), group, Message.GUI_WINDOW_HOVER.component(player)),
                List.of(), buttons, 3, button(Message.GUI_WINDOW_BACK.component(player), BUTTON,
                        response -> show(fields, null)));
    }

    /** A page with who or where the action is for. A picked one goes into the line in the field. */
    private void targeters(List<Field> fields) {
        List<ActionButton> buttons = new ArrayList<>();
        Prompts.groups(window.rules(), RuleCatalog.Kind.TARGETER).values().forEach(entries -> entries.forEach(entry ->
                buttons.add(entryButton(entry, "@" + entry.name(), response -> show(List.of(fields.getFirst().with(
                                RuleCatalog.withTargeter(fields.getFirst().current(), entry.example()))),
                        Prompts.describe(player, entry))))));
        show(Message.GUI_WINDOW_HOVER_TARGET.component(player), List.of(), buttons, 3,
                button(Message.GUI_WINDOW_BACK.component(player), BUTTON, response -> show(fields, null)));
    }

    private ActionButton entryButton(RuleCatalog.Entry entry, String name, Consumer<DialogResponseView> click) {
        return button(Component.text(name), ENTRY_BUTTON, Prompts.describe(player, entry), click);
    }

    /** Answers with a picked name, or puts it into the field if it needs more. */
    private void pick(List<Field> fields, String name, Suggestions suggestions) {
        RuleCatalog.Entry entry = suggestions.rules() == null ? null : RuleCatalog.find(suggestions.rules(), name);
        List<Field> picked = List.of(fields.getFirst().with(entry == null ? name : entry.example()));
        if (suggestions.rules() == null)
            save(picked);
        else
            show(picked, null);
    }

    /** A page with the colors for one field of a form, which comes back with the picked one. */
    private void pickColor(List<Field> fields, int index) {
        Field.Color field = (Field.Color) fields.get(index);
        Consumer<String> pick = color -> {
            List<Field> changed = new ArrayList<>(fields);
            changed.set(index, field.with(color));
            show(changed, null);
        };
        List<ActionButton> buttons = new ArrayList<>();
        for (Input.Quick quick : field.quicks())
            buttons.add(button(quick.label().component(player), COLOR_BUTTON,
                    response -> pick.accept(quick.answer())));
        colorButtons(buttons, () -> pickColor(fields, index), false, pick, response -> field.current());
        show(field.label().component(player), List.of(), buttons, 4,
                button(Message.GUI_WINDOW_BACK.component(player), BUTTON, response -> show(fields, null)));
    }

    /**
     * A button for each of Minecraft's colors and one for the mixer.
     *
     * @param back  shows the page with these buttons again
     * @param start the color the mixer starts with
     */
    private void colorButtons(List<ActionButton> buttons, Runnable back, boolean solid, Consumer<String> pick,
            Function<DialogResponseView, String> start) {
        buttons.add(button(Message.GUI_WINDOW_MIX.component(player), COLOR_BUTTON,
                response -> mix(start.apply(response), solid, pick, back)));
        for (NamedTextColor color : NamedTextColor.NAMES.values())
            buttons.add(button(Component.text(color.toString().replace('_', ' '), color), COLOR_BUTTON,
                    response -> pick.accept(solid ? color.asHexString() : color.toString())));
    }

    /** Hands over the answers, or shows the window again with them and what's wrong. */
    private void save(List<Field> filled) {
        Map<String, String> answers = new HashMap<>();
        filled.forEach(field -> answers.put(field.key(), field.current()));
        Component problem = onAnswer.apply(answers);
        if (problem != null)
            show(filled, problem);
    }

    private static boolean isTypedAudience(Field field) {
        return field instanceof Field.Audience audience && audience.typed();
    }

    private void show(Component text, List<DialogInput> inputs, List<ActionButton> buttons, int columns,
            ActionButton exit) {
        List<DialogBody> body = new ArrayList<>();
        if (window.item() != null && !window.item().getType().isAir())
            body.add(DialogBody.item(window.item())
                    .description(DialogBody.plainMessage(window.item().effectiveName()))
                    .showTooltip(false).showDecorations(false).build());
        if (!text.equals(Component.empty()))
            body.add(DialogBody.plainMessage(text, WIDTH));
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(window.title()).body(body).inputs(inputs).build())
                .type(DialogType.multiAction(buttons).columns(columns).exitAction(exit).build())));
    }

    // ---- Fields ----

    private void addInputs(List<DialogInput> inputs, String key, Field field, boolean several) {
        Component label = field.label().component(player);
        switch (field) {
            case Field.Text text -> inputs.add(DialogInput.text(key, label).width(WIDTH).labelVisible(several)
                    .initial(text.current()).maxLength(Math.max(MAX_LENGTH, text.current().length())).build());
            case Field.Color color -> inputs.add(DialogInput.text(key, label).width(WIDTH).initial(color.current())
                    .maxLength(MAX_LENGTH).build());
            case Field.Toggle toggle -> inputs.add(DialogInput.bool(key, label).initial(toggle.on()).build());
            case Field.Choice choice -> inputs.add(DialogInput.singleOption(key, label, choice.options().stream()
                    .map(option -> SingleOptionDialogInput.OptionEntry.create(option.id(), option.text(),
                            option.id().equals(choice.current()))).toList()).width(WIDTH).build());
            case Field.Audience audience when audience.typed() -> inputs.add(DialogInput.text(key, label).width(WIDTH)
                    .initial(audience.current()).maxLength(MAX_LENGTH).build());
            case Field.Audience audience -> {
                Field.Audience.Who now = Field.Audience.who(audience.current());
                inputs.add(DialogInput.singleOption(key, label, Arrays.stream(Field.Audience.Who.values())
                        .map(who -> SingleOptionDialogInput.OptionEntry.create(who.name(),
                                Prompts.name(who).component(player),
                                who == now)).toList()).width(WIDTH).build());
                inputs.add(slider(key + "_near", Message.GUI_WINDOW_WHO_DISTANCE.component(player), new Field.Bar(null,
                        1, Field.Audience.MAX_DISTANCE, 1, Field.Audience.distance(audience.current()))));
            }
            case Field.Sliders sliders -> {
                for (int i = 0; i < sliders.bars().size(); i++) {
                    Field.Bar bar = sliders.bars().get(i);
                    Component name = bar.label() == null ? label : bar.label().component(player);
                    if (bar.label() != null && several)
                        name = Message.GUI_WINDOW_PART.component(player, label, name);
                    inputs.add(slider(key + "_" + i, name, bar));
                }
            }
        }
    }

    private static DialogInput slider(String key, Component label, Field.Bar bar) {
        return DialogInput.numberRange(key, label, (float) bar.min(), (float) bar.max()).step((float) bar.step())
                .initial((float) bar.initial()).width(WIDTH).build();
    }

    /** The fields as the player filled them in. */
    private static List<Field> filled(List<Field> fields, DialogResponseView response) {
        List<Field> filled = new ArrayList<>();
        for (int i = 0; i < fields.size(); i++)
            filled.add(filled(fields.get(i), "f" + i, response));
        return filled;
    }

    private static Field filled(Field field, String key, DialogResponseView response) {
        return switch (field) {
            case Field.Text text -> text.with(or(response.getText(key), "").strip());
            case Field.Color color -> color.with(or(response.getText(key), "").strip());
            case Field.Choice choice -> choice.with(or(response.getText(key), choice.current()));
            case Field.Toggle toggle -> toggle.with(String.valueOf(or(response.getBoolean(key), toggle.on())));
            case Field.Audience audience when audience.typed() ->
                    audience.with(or(response.getText(key), "").strip());
            case Field.Audience audience -> audience.with(audience.picked(Field.Audience.Who.valueOf(
                    or(response.getText(key), Field.Audience.Who.NEAR.name())), Math.round(or(
                    response.getFloat(key + "_near"), (float) Field.Audience.distance(audience.current())))));
            case Field.Sliders sliders -> {
                List<Field.Bar> bars = new ArrayList<>();
                for (Field.Bar bar : sliders.bars())
                    bars.add(new Field.Bar(bar.label(), bar.min(), bar.max(), bar.step(),
                            or(response.getFloat(key + "_" + bars.size()), (float) bar.initial())));
                yield new Field.Sliders(sliders.key(), sliders.label(), bars, sliders.join());
            }
        };
    }

    private static <T> T or(@Nullable T value, T fallback) {
        return value != null ? value : fallback;
    }

    /** The same fields with text fields instead of sliders and lists of targeters. */
    private static List<Field> asTexts(List<Field> fields) {
        return fields.stream().map(field -> switch (field) {
            case Field.Sliders sliders -> sliders.with(sliders.current());
            case Field.Audience who -> new Field.Audience(who.key(), who.label(), who.current(), true);
            default -> field;
        }).toList();
    }

    // ---- Color mixer ----

    /** @param solid whether it also has how solid the color is ({@code #aarrggbb}) */
    private void mix(String start, boolean solid, Consumer<String> pick, Runnable back) {
        TextColor color = NamedTextColor.WHITE;
        double percent = 100;
        String value = start.toLowerCase(Locale.ROOT);
        if (value.matches("#[0-9a-f]{8}")) {
            percent = Math.round(Integer.parseInt(value.substring(1, 3), 16) / 2.55);
            color = or(TextColor.fromHexString("#" + value.substring(3)), color);
        } else if (value.startsWith("#")) {
            color = or(TextColor.fromHexString(value), color);
            percent = solid ? 25 : 100; // a background without the first two digits is a quarter solid
        } else {
            color = or(NamedTextColor.NAMES.value(value), color);
        }
        List<DialogInput> inputs = new ArrayList<>(List.of(
                slider("r", Message.GUI_WINDOW_RED.component(player), new Field.Bar(null, 0, 255, 1, color.red())),
                slider("g", Message.GUI_WINDOW_GREEN.component(player), new Field.Bar(null, 0, 255, 1, color.green())),
                slider("b", Message.GUI_WINDOW_BLUE.component(player), new Field.Bar(null, 0, 255, 1, color.blue()))));
        if (solid)
            inputs.add(slider("a", Message.GUI_WINDOW_SOLID.component(player),
                    new Field.Bar(null, 0, 100, 1, percent)));
        List<ActionButton> buttons = List.of(
                button(Message.GUI_WINDOW_SAVE.component(player), BUTTON,
                        response -> pick.accept(mixed(response, solid))),
                button(Message.GUI_WINDOW_PREVIEW.component(player), BUTTON,
                        response -> mix(mixed(response, solid), solid, pick, back)));
        show(Message.GUI_WINDOW_MIXING.component(player,
                        Component.text("██████ " + color.asHexString(), color)),
                inputs, buttons, 2, button(Message.GUI_WINDOW_BACK.component(player), BUTTON,
                        response -> back.run()));
    }

    private static String mixed(DialogResponseView response, boolean solid) {
        String hex = TextColor.color(part(response, "r"), part(response, "g"), part(response, "b")).asHexString();
        int percent = solid ? part(response, "a") : 100;
        return percent >= 100 && !solid ? hex
                : String.format("#%02x", Math.round(percent * 2.55f)) + hex.substring(1);
    }

    private static int part(DialogResponseView response, String key) {
        return Math.round(or(response.getFloat(key), 0f));
    }

    // ---- Buttons ----

    private ActionButton answer(Component label, int width, List<Field> fields, String answer) {
        return button(label, width, response -> onAnswer.apply(Map.of(fields.getFirst().key(), answer)));
    }

    private ActionButton button(Component label, int width, Consumer<DialogResponseView> click) {
        return button(label, width, null, click);
    }

    private ActionButton button(Component label, int width, @Nullable Component tooltip,
            Consumer<DialogResponseView> click) {
        return ActionButton.builder(label).tooltip(tooltip).width(width).action(DialogAction.customClick(
                (response, audience) -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline())
                        click.accept(response);
                }), ClickCallback.Options.builder().build())).build();
    }
}
