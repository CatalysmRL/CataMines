package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.lang.Message;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Asks a player to type a value in chat (menus can't take text). The next chat message is the answer, not shown
 * to others; {@code cancel} [Cancel] or a minute without an answer gives up. Answers are handled on the main thread.
 */
public final class ChatInput {

    private static final long TIMEOUT_TICKS = 60 * 20L;

    private record Pending(Consumer<String> onAnswer, Runnable onCancel, BukkitTask timeout) {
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
        player.closeInventory();
        prompt.send(player, args);
        BukkitTask timeout = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (PENDING.remove(player.getUniqueId()) != null && player.isOnline())
                Message.GUI_INPUT_TIMEOUT.send(player);
        }, TIMEOUT_TICKS);
        Pending pending = new Pending(onAnswer, onCancel, timeout);
        // [Cancel] works like typing cancel, but only for this question (not a later one)
        Message.GUI_INPUT_HINT.send(player, Message.GUI_BUTTON_CANCEL.component(player).clickEvent(
                ClickEvent.callback(audience -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline() && PENDING.remove(player.getUniqueId(), pending)) {
                        pending.timeout().cancel();
                        Message.GUI_INPUT_CANCELLED.send(player);
                        pending.onCancel().run();
                    }
                }))));
        Pending old = PENDING.put(player.getUniqueId(), pending);
        if (old != null)
            old.timeout().cancel();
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
            pending.timeout().cancel();
    }
}
