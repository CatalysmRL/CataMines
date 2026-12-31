package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.lang.Message;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * {@link Field}s as a list in chat, for servers without dialogs: each has a button that switches it or asks for its
 * value, then the list is sent again. Nothing is saved before [Save]. Only the last list of a player works. Main thread
 * only.
 */
final class ChatForm {

    private static final Duration LIFETIME = Duration.ofMinutes(10);
    private static final Map<UUID, ChatForm> OPEN = new HashMap<>();

    private final Plugin plugin;
    private final Player player;
    private final Component name;
    private final List<Field> fields;
    private final Function<Map<String, String>, @Nullable Component> onSave;
    private final Runnable onCancel;
    /** Counts the lists sent, so buttons of older ones do nothing. */
    private int sent;

    private ChatForm(Plugin plugin, Player player, Component name, List<Field> fields,
            Function<Map<String, String>, @Nullable Component> onSave, Runnable onCancel) {
        this.plugin = plugin;
        this.player = player;
        this.name = name;
        this.fields = new ArrayList<>(fields);
        this.onSave = onSave;
        this.onCancel = onCancel;
    }

    /**
     * Closes the player's menu and sends the list.
     *
     * @param onSave gets every field's answer by its key; returns what's wrong with them to go on, or null
     */
    static void open(Plugin plugin, Player player, Component name, List<Field> fields,
            Function<Map<String, String>, @Nullable Component> onSave, Runnable onCancel) {
        player.closeInventory();
        ChatForm form = new ChatForm(plugin, player, name, fields, onSave, onCancel);
        OPEN.put(player.getUniqueId(), form);
        form.show();
    }

    static void forget(Player player) {
        OPEN.remove(player.getUniqueId());
    }

    private void show() {
        sent++;
        Message.GUI_FORM_HEADER.send(player, name);
        player.sendMessage(Component.empty());
        boolean parts = false;
        for (int i = 0; i < fields.size(); i++) {
            int index = i;
            Field field = fields.get(i);
            // A switch with fields after it starts a new part, like the reset message below the warnings. Who gets them
            // is for all parts
            boolean part = field instanceof Field.Toggle && i > 0 && i < fields.size() - 1;
            if (part || parts && field instanceof Field.Audience)
                player.sendMessage(Component.empty());
            parts |= part;
            Component buttons = button(Message.GUI_FORM_CHANGE, () -> change(index));
            if (field instanceof Field.Audience)
                buttons = buttons.appendSpace().append(button(Message.GUI_FORM_TYPE, () -> type(index)));
            Message.GUI_FORM_LINE.send(player, field.label().component(player), value(field), buttons);
        }
        player.sendMessage(Component.empty());
        Message.GUI_FORM_END.send(player, button(Message.GUI_FORM_SAVE, this::save),
                button(Message.GUI_BUTTON_CANCEL, () -> {
                    forget(player);
                    onCancel.run();
                }));
    }

    private void save() {
        Map<String, String> answers = new HashMap<>();
        fields.forEach(field -> answers.put(field.key(), field.current()));
        Component problem = onSave.apply(answers);
        if (problem == null) {
            forget(player);
            return;
        }
        player.sendMessage(problem);
        show();
    }

    /** Switches to the next value, or asks for it. */
    private void change(int index) {
        String next = switch (fields.get(index)) {
            case Field.Toggle toggle -> String.valueOf(!toggle.on());
            case Field.Choice choice -> {
                List<String> ids = choice.options().stream().map(Field.Option::id).toList();
                yield ids.get((ids.indexOf(choice.current()) + 1) % ids.size());
            }
            case Field.Audience audience -> {
                Field.Audience.Who[] all = Field.Audience.Who.values();
                Field.Audience.Who now = Field.Audience.who(audience.current());
                yield Field.Audience.targeter(now == null ? all[0] : all[(now.ordinal() + 1) % all.length],
                        Field.Audience.distance(audience.current()));
            }
            default -> null;
        };
        if (next == null) {
            type(index);
            return;
        }
        fields.set(index, fields.get(index).with(next));
        show();
    }

    private void type(int index) {
        Field field = fields.get(index);
        boolean canBeEmpty = field instanceof Field.Text || field instanceof Field.Color;
        ChatInput.ask(plugin, player, canBeEmpty ? Message.GUI_FORM_ASK_TEXT : Message.GUI_FORM_ASK, answer -> {
            fields.set(index, field.with(canBeEmpty && answer.equalsIgnoreCase("empty") ? "" : answer));
            show();
        }, this::show, field.label().component(player));
        if (!field.current().isEmpty())
            ChatInput.showCurrent(player, field.current());
    }

    private Component value(Field field) {
        return switch (field) {
            case Field.Toggle toggle -> (toggle.on() ? Message.GUI_ON : Message.GUI_OFF).component(player);
            case Field.Choice choice -> choice.options().stream().filter(o -> o.id().equals(choice.current()))
                    .findFirst().map(Field.Option::text).orElse(Component.text(choice.current()));
            case Field.Audience audience -> Prompts.audience(player, audience.current());
            default -> Component.text(field.current().isEmpty() ? "-" : field.current());
        };
    }

    private Component button(Message label, Runnable click) {
        int list = sent;
        return label.component(player).clickEvent(ClickEvent.callback(audience ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!player.isOnline() || OPEN.get(player.getUniqueId()) != this || list != sent)
                        return;
                    ChatInput.forget(player); // a question of this list that wasn't answered
                    click.run();
                }), ClickCallback.Options.builder().uses(ClickCallback.UNLIMITED_USES).lifetime(LIFETIME).build()));
    }
}
