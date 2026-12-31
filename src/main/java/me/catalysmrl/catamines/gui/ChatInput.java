package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.lang.Message;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Asks a player to type a value in chat (menus can't take text). The next chat message is the answer, not shown
 * to others; {@code cancel}, [Cancel] or no answer for a minute (longer with a list to read) gives up. Answers are
 * handled on the main thread.
 */
public final class ChatInput {

    static final long TIMEOUT_TICKS = 60 * 20L;
    /** For questions with a list to read first. */
    static final long LONG_TIMEOUT_TICKS = 5 * TIMEOUT_TICKS;

    /** @param options what Tab completes in chat while it waits */
    private record Pending(Consumer<String> onAnswer, Runnable onCancel, BukkitTask timeout, List<String> options) {

        /** Main thread only. */
        void end(Player player) {
            timeout.cancel();
            if (!options.isEmpty())
                player.removeCustomChatCompletions(options);
        }
    }

    private static final Map<UUID, Pending> PENDING = new ConcurrentHashMap<>();

    private ChatInput() {
    }

    /**
     * Closes the player's menu and waits for an answer.
     *
     * @param prompt   asks for the value; the cancel hint is sent after it
     * @param onCancel after {@code cancel} or the timeout, usually reopens the menu
     */
    public static void ask(Plugin plugin, Player player, Message prompt, Consumer<String> onAnswer,
            Runnable onCancel, Object... args) {
        ask(plugin, player, List.of(), TIMEOUT_TICKS, prompt, onAnswer, onCancel, args);
    }

    /** @param options offered with Tab while typing */
    static void ask(Plugin plugin, Player player, List<String> options, long timeoutTicks, Message prompt,
            Consumer<String> onAnswer, Runnable onCancel, Object... args) {
        forget(player);
        player.closeInventory();
        prompt.send(player, args);
        BukkitTask timeout = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Pending late = PENDING.remove(player.getUniqueId());
            if (late != null && player.isOnline()) {
                late.end(player);
                Message.GUI_INPUT_TIMEOUT.send(player);
            }
        }, timeoutTicks);
        Pending pending = new Pending(onAnswer, onCancel, timeout, options);
        // [Cancel] works like typing cancel, but only for this question (not a later one)
        Message.GUI_INPUT_HINT.send(player, Message.GUI_BUTTON_CANCEL.component(player).clickEvent(
                ClickEvent.callback(audience -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline() && PENDING.remove(player.getUniqueId(), pending)) {
                        pending.end(player);
                        Message.GUI_INPUT_CANCELLED.send(player);
                        pending.onCancel().run();
                    }
                }))));
        if (!options.isEmpty()) {
            player.addCustomChatCompletions(options);
            Message.GUI_INPUT_TAB.send(player);
        }
        PENDING.put(player.getUniqueId(), pending);
    }

    /**
     * Called from the chat event (any thread).
     *
     * @return whether the message was an answer (and must not be shown in chat)
     */
    static boolean answer(Plugin plugin, Player player, String text) {
        Pending pending = PENDING.remove(player.getUniqueId());
        if (pending == null)
            return false;
        pending.timeout().cancel();
        String answer = text.trim();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline())
                return;
            pending.end(player);
            if (answer.equalsIgnoreCase("cancel")) {
                Message.GUI_INPUT_CANCELLED.send(player);
                pending.onCancel().run();
            } else {
                pending.onAnswer().accept(answer);
            }
        });
        return true;
    }

    /** Shows the current value. Clicking anywhere on the message puts it into the chat box to edit. */
    public static void showCurrent(Player player, String current) {
        for (Component line : Message.GUI_LINE_CURRENT.lines(player, Component.text(current)))
            player.sendMessage(line.clickEvent(ClickEvent.suggestCommand(current)));
    }

    static void forget(Player player) {
        Pending pending = PENDING.remove(player.getUniqueId());
        if (pending != null)
            pending.end(player);
    }
}
