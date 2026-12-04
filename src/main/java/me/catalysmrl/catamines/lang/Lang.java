package me.catalysmrl.catamines.lang;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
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
 *   <li>Bundled files are copied once and never overwritten; after an update, missing keys are added to them
 *   (the old file is kept as {@code <lang>.yml.old}).</li>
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

    /** Adds keys a new plugin version brought to the server's copy of a bundled file, or creates it. */
    private void updateFile(String language, String bundledYaml, Map<String, Object> bundledTexts) throws IOException {
        Path file = folder.resolve(language + ".yml");
        if (!Files.exists(file)) {
            Files.writeString(file, bundledYaml, StandardCharsets.UTF_8);
            return;
        }
        String userYaml = Files.readString(file, StandardCharsets.UTF_8);
        Map<String, Object> userTexts;
        try {
            userTexts = LangFiles.read(userYaml);
        } catch (YAMLException e) {
            return; // reported when the files are read
        }
        List<String> missing = LangFiles.missingKeys(bundledTexts, userTexts);
        if (missing.isEmpty())
            return;
        Files.copy(file, folder.resolve(language + ".yml.old"), StandardCopyOption.REPLACE_EXISTING);
        Files.writeString(file, LangFiles.addMissing(bundledYaml, userYaml), StandardCharsets.UTF_8);
        plugin.getLogger().info("Added " + missing.size() + " new texts to lang/" + language + ".yml");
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
     * @param langTag whether {@code <lang:key>} works; off inside a {@code <lang:...>} text, so texts can't include
     *                each other endlessly
     */
    private Component parse(String text, @Nullable CommandSender viewer, boolean langTag,
            TagResolver... placeholders) {
        return parse(translations, language(viewer), text, langTag, placeholders);
    }

    /** {@link #parse(String, CommandSender, TagResolver...)} without a server, for tests. */
    static Component parse(Translations translations, String language, String text, boolean langTag,
            TagResolver... placeholders) {
        // Resolved only when a text uses them. The prefix itself is parsed without these tags (no <prefix> in it).
        TagResolver.Builder resolvers = TagResolver.builder().resolvers(placeholders)
                .tag("prefix", (args, ctx) -> Tag.inserting(plain(translations.text(language, "prefix"))));
        if (langTag) {
            resolvers.tag("lang", (args, ctx) -> {
                String key = args.popOr("<lang:key> needs a key").value();
                // Not a CataMines text: MiniMessage's own <lang:...>, Minecraft's translations (block.minecraft.stone)
                if (!translations.has(key))
                    return Tag.inserting(Component.translatable(key));
                return Tag.inserting(parse(translations, language, translations.text(language, key), false,
                        placeholders));
            });
        }
        return MiniMessage.miniMessage().deserialize(LegacyColors.toMiniMessage(text), resolvers.build());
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
        String language = language(viewer);
        return TagResolver.resolver(
                Placeholder.unparsed(name, TimeFormat.clock(seconds)),
                Placeholder.unparsed(name + "-short", TimeFormat.compact(translations, language, seconds)),
                Placeholder.unparsed(name + "-long", TimeFormat.words(translations, language, seconds)));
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
