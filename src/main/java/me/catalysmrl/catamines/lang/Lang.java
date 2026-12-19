package me.catalysmrl.catamines.lang;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.Context;
import net.kyori.adventure.text.minimessage.ParsingException;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.ArgumentQueue;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;
import org.yaml.snakeyaml.error.YAMLException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The language files in {@code plugins/CataMines/lang/}, and turning texts into components.
 * <ul>
 *   <li>Bundled files are copied once. After a plugin update, new texts are added and texts the admin never
 *   changed get the new default; changed texts are kept (the old file is kept as {@code <lang>.yml.old}). Which
 *   defaults a file was given is remembered in {@code data/lang-defaults/<lang>.yml}.</li>
 *   <li>Texts are MiniMessage; {@code &} color codes work too. {@code <prefix>} inserts the prefix,
 *   {@code <lang:key>} another text of the same language.</li>
 *   <li>{@code language: auto} in {@code config.yml} uses each player's client language if there's a file for it.</li>
 * </ul>
 */
public final class Lang {

    /** Languages bundled with the plugin ({@code lang/<code>.yml} in the jar). */
    public static final List<String> BUNDLED = List.of("en");

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private static Lang instance;

    private final Plugin plugin;
    private final Path folder;
    private Translations translations = new Translations(Map.of(), Map.of(), Translations.ENGLISH);
    private boolean auto;
    private final List<String> problems = new ArrayList<>();

    public Lang(Plugin plugin) {
        this.plugin = plugin;
        this.folder = plugin.getDataFolder().toPath().resolve("lang");
        instance = this;
    }

    public static Lang get() {
        return instance;
    }

    /** (Re)loads the language files and the {@code language} setting. Problems are logged and kept. */
    public void load() {
        problems.clear();
        Map<String, Map<String, Object>> bundled = new HashMap<>();
        Map<String, Map<String, Object>> files = new HashMap<>();
        try {
            Files.createDirectories(folder);
            Files.deleteIfExists(folder.resolve("messages_en.yml")); // replaced by en.yml
            for (String language : BUNDLED) {
                String bundledYaml = resource(language);
                bundled.put(language, LangFiles.read(bundledYaml));
                updateFile(language, bundledYaml, bundled.get(language));
            }
            try (Stream<Path> stream = Files.list(folder)) {
                for (Path file : stream.filter(p -> p.getFileName().toString().endsWith(".yml")).toList()) {
                    String name = file.getFileName().toString();
                    String language = name.substring(0, name.length() - ".yml".length()).toLowerCase(Locale.ROOT);
                    try {
                        files.put(language, LangFiles.read(Files.readString(file, StandardCharsets.UTF_8)));
                    } catch (YAMLException e) {
                        problem("lang/" + name + ": invalid YAML, using the bundled texts (" + e.getMessage() + ")");
                    }
                }
            }
        } catch (IOException e) {
            problem("lang/: can't read the language files (" + e.getMessage() + ")");
        }

        String setting = plugin.getConfig().getString("language", Translations.ENGLISH).toLowerCase(Locale.ROOT);
        auto = setting.equals("auto");
        String defaultLanguage = auto ? Translations.ENGLISH : setting;
        if (!auto && !files.containsKey(defaultLanguage) && !bundled.containsKey(defaultLanguage)) {
            problem("config.yml: language '" + setting + "' has no file in lang/, using en");
            defaultLanguage = Translations.ENGLISH;
        }
        translations = new Translations(files, bundled, defaultLanguage);
    }

    /**
     * Creates the server's copy of a bundled file, or brings it up to date after a plugin update: new texts are
     * added, texts nobody changed get the new default, changed ones are kept. The defaults the file was given are
     * remembered, so the next update can tell the two apart.
     */
    private void updateFile(String language, String bundledYaml, Map<String, Object> bundledTexts) throws IOException {
        Path file = folder.resolve(language + ".yml");
        Path record = plugin.getDataFolder().toPath().resolve("data").resolve("lang-defaults")
                .resolve(language + ".yml");
        if (!Files.exists(file)) {
            Files.writeString(file, bundledYaml, StandardCharsets.UTF_8);
            remember(record, bundledTexts);
            return;
        }
        String userYaml = Files.readString(file, StandardCharsets.UTF_8);
        Map<String, Object> previous = Map.of();
        try {
            LangFiles.read(userYaml);
            if (Files.exists(record))
                previous = LangFiles.read(Files.readString(record, StandardCharsets.UTF_8));
        } catch (YAMLException e) {
            return; // an invalid file is reported when the files are read; an invalid record counts as unknown
        }
        LangFiles.Update update = LangFiles.update(bundledYaml, userYaml, previous);
        if (update.changed()) {
            Files.copy(file, folder.resolve(language + ".yml.old"), StandardCopyOption.REPLACE_EXISTING);
            Files.writeString(file, update.yaml(), StandardCharsets.UTF_8);
            plugin.getLogger().info("lang/" + language + ".yml: added " + update.added().size()
                    + " new texts, updated " + update.updated().size() + " to the new defaults");
        }
        if (!update.customized().isEmpty())
            plugin.getLogger().info("lang/" + language + ".yml: kept your own version of "
                    + String.join(", ", update.customized()) + ". Their default changed: remove a text from the "
                    + "file to get the new one.");
        if (!bundledTexts.equals(previous))
            remember(record, bundledTexts);
    }

    private static void remember(Path record, Map<String, Object> defaults) throws IOException {
        Files.createDirectories(record.getParent());
        Files.writeString(record, LangFiles.dumpFlat(defaults), StandardCharsets.UTF_8);
    }

    private String resource(String language) throws IOException {
        try (InputStream in = plugin.getResource("lang/" + language + ".yml")) {
            if (in == null)
                throw new IOException("lang/" + language + ".yml is missing in the plugin jar");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private void problem(String problem) {
        problems.add(problem);
        plugin.getLogger().warning(problem);
    }

    public List<String> problems() {
        return List.copyOf(problems);
    }

    public Translations translations() {
        return translations;
    }

    /** The language for a sender: their client's with {@code language: auto}, else the server's. */
    public String language(@Nullable CommandSender sender) {
        if (auto && sender instanceof Player player) {
            String match = translations.match(player.locale());
            if (match != null)
                return match;
        }
        return translations.defaultLanguage();
    }

    /** A text from the language files, as a component for {@code viewer}. */
    public Component text(String key, @Nullable CommandSender viewer, TagResolver... placeholders) {
        return parse(translations.text(language(viewer), key), viewer, placeholders);
    }

    public List<Component> lines(String key, @Nullable CommandSender viewer, TagResolver... placeholders) {
        return translations.lines(language(viewer), key).stream()
                .map(line -> parse(line, viewer, placeholders)).toList();
    }

    /**
     * Any text (a language text, a mine's display name, a rule message) as a component: MiniMessage and
     * {@code &} codes, {@code <prefix>}, {@code <lang:key>} in {@code viewer}'s language.
     */
    public Component parse(String text, @Nullable CommandSender viewer, TagResolver... placeholders) {
        return parse(text, viewer, true, placeholders);
    }

    /**
     * Like {@link #parse(String, CommandSender, TagResolver...)}, for text that is MiniMessage already: rule texts
     * after {@code RuleContext.resolveText}, where the values put in are escaped (so a player-written value, like an
     * item renamed in an anvil, can't add click events or other tags) and {@code &} codes were already converted.
     */
    public Component parseResolved(String miniMessage, @Nullable CommandSender viewer, TagResolver... placeholders) {
        return parse(translations, language(viewer), miniMessage, true, false, true, placeholders);
    }

    /**
     * A mine's display name. Click events that run or suggest commands are left out: a display name is shown to
     * everyone, and whoever may set it shouldn't get to run commands as the player clicking it.
     */
    public Component parseName(String displayName, @Nullable CommandSender viewer) {
        return parse(translations, language(viewer), displayName, true, true, false);
    }

    /**
     * Like {@link #parseResolved}, for texts from a mine's settings ({@code warning-text}, {@code break-denied},
     * ...): no click events that run or suggest commands, like {@link #parseName}.
     */
    public Component parseSettingText(String miniMessage, @Nullable CommandSender viewer,
            TagResolver... placeholders) {
        return parse(translations, language(viewer), miniMessage, true, false, false, placeholders);
    }

    /**
     * A display name as MiniMessage, without command click events, to put into a rule message or hologram line. A
     * name that starts with {@code <reset>} doesn't take on the formatting of the text around it.
     */
    public String nameAsMiniMessage(String displayName, @Nullable CommandSender viewer) {
        String name = MiniMessage.miniMessage().serialize(parseName(displayName, viewer));
        return startsWithReset(displayName) ? "<reset>" + name : name;
    }

    static boolean startsWithReset(String displayName) {
        return displayName.stripLeading().regionMatches(true, 0, "<reset>", 0, 7)
                || displayName.stripLeading().regionMatches(true, 0, "&r", 0, 2);
    }

    /**
     * @param langTag whether {@code <lang:key>} works; off inside a {@code <lang:...>} text, so texts can't include
     *                each other endlessly
     */
    private Component parse(String text, @Nullable CommandSender viewer, boolean langTag,
            TagResolver... placeholders) {
        return parse(translations, language(viewer), text, langTag, true, true, placeholders);
    }

    /** {@link #parse(String, CommandSender, TagResolver...)} without a server, for tests. */
    static Component parse(Translations translations, String language, String text, boolean langTag,
            TagResolver... placeholders) {
        return parse(translations, language, text, langTag, true, true, placeholders);
    }

    /**
     * @param legacy        whether {@code &} codes are converted (not in text that is MiniMessage already)
     * @param commandClicks whether click events may run or suggest commands
     */
    static Component parse(Translations translations, String language, String text, boolean langTag,
            boolean legacy, boolean commandClicks, TagResolver... placeholders) {
        // Resolved only when a text uses them. The prefix itself is parsed without these tags (no <prefix> in it).
        TagResolver.Builder resolvers = TagResolver.builder().resolvers(placeholders)
                .tag("prefix", (args, ctx) -> Tag.inserting(plain(translations.text(language, "prefix"))));
        if (!commandClicks)
            resolvers.tag("click", Lang::clickWithoutCommands);
        if (langTag) {
            resolvers.tag("lang", (args, ctx) -> {
                String key = args.popOr("<lang:key> needs a key").value();
                // Not a CataMines text: MiniMessage's own <lang:...>, Minecraft's translations (block.minecraft.stone)
                if (!translations.has(key))
                    return Tag.inserting(Component.translatable(key));
                return Tag.inserting(parse(translations, language, translations.text(language, key), false,
                        true, commandClicks, placeholders));
            });
        }
        return MiniMessage.miniMessage().deserialize(legacy ? LegacyColors.toMiniMessage(text) : text,
                resolvers.build());
    }

    /** {@code <click:...>} as usual, except that run_command and suggest_command do nothing (the text stays). */
    private static Tag clickWithoutCommands(ArgumentQueue args, Context ctx) throws ParsingException {
        String action = args.hasNext() ? args.peek().lowerValue() : "";
        if (action.equals("run_command") || action.equals("suggest_command"))
            return Tag.styling(style -> {
            });
        return StandardTags.clickEvent().resolve("click", args, ctx);
    }

    /** MiniMessage and {@code &} codes only, no {@code <prefix>}/{@code <lang:...>}. */
    private static Component plain(String text) {
        return MiniMessage.miniMessage().deserialize(LegacyColors.toMiniMessage(text));
    }

    /** {@code <time>}, {@code <time-short>}, {@code <time-long>} for a number of seconds, in {@code viewer}'s language. */
    public TagResolver time(long seconds, @Nullable CommandSender viewer) {
        return time("time", seconds, viewer);
    }

    /** Like {@link #time(long, CommandSender)}, named {@code <name>}, {@code <name-short>}, {@code <name-long>}. */
    public TagResolver time(String name, long seconds, @Nullable CommandSender viewer) {
        // Each format is only made if the text uses it (action bars send this every second)
        return TagResolver.resolver(
                TagResolver.resolver(name, (args, ctx) -> Tag.selfClosingInserting(
                        Component.text(TimeFormat.clock(seconds)))),
                TagResolver.resolver(name + "-short", (args, ctx) -> Tag.selfClosingInserting(
                        Component.text(TimeFormat.compact(translations, language(viewer), seconds)))),
                TagResolver.resolver(name + "-long", (args, ctx) -> Tag.selfClosingInserting(
                        Component.text(TimeFormat.words(translations, language(viewer), seconds)))));
    }

    /** A time as text in one of the styles: {@code clock}, {@code short} or {@code long}. */
    public String time(long seconds, String style, @Nullable CommandSender viewer) {
        return switch (style) {
            case "short" -> TimeFormat.compact(translations, language(viewer), seconds);
            case "long" -> TimeFormat.words(translations, language(viewer), seconds);
            default -> TimeFormat.clock(seconds);
        };
    }

    /** For places that need a plain legacy string (PlaceholderAPI). */
    public static String legacy(Component component) {
        return LEGACY.serialize(component);
    }
}
