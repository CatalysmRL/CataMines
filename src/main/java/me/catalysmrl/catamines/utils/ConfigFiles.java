package me.catalysmrl.catamines.utils;

import me.catalysmrl.catamines.model.MineSettings;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adds settings a newer plugin version brought to a server's {@code config.yml}. The file is edited as text, so the
 * admin's values, comments and formatting stay as they are: each missing setting is copied from the bundled file
 * with its comments and put after the setting it follows there. No Bukkit, so it can be unit tested.
 */
public final class ConfigFiles {

    /** A {@code key:} line; list items and comments aren't keys. */
    private static final Pattern KEY = Pattern.compile(
            "^( *)(\"[^\"]*\"|'[^']*'|[^\\s#'\"\\-][^:#]*?|-[^\\s:#][^:#]*?)\\s*:(\\s.*)?$");

    private ConfigFiles() {
    }

    private static final Pattern BROADCAST_DISTANCE = Pattern.compile(
            "(?m)^( *)broadcast-distance: *([0-9]+(?:\\.[0-9]+)?) *(?:#.*)?$");

    /**
     * Turns an old {@code broadcast-distance: N} line into {@code messages-to} and {@code countdown-to} with the same
     * distance, so the new settings aren't added with the default distance instead.
     */
    public static String replaceBroadcastDistance(String yaml) {
        Matcher m = BROADCAST_DISTANCE.matcher(yaml);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String indent = m.group(1);
            String near = MineSettings.near(Double.parseDouble(m.group(2)));
            m.appendReplacement(out, Matcher.quoteReplacement(indent + "messages-to: \"" + near + "\"\n" + indent
                    + "countdown-to: \"" + near + "\""));
        }
        m.appendTail(out);
        return out.toString();
    }

    /**
     * Whether this is the config.yml of CataMines 2: it has its {@code announceUpdate} or {@code prefix} and none of
     * the current settings.
     */
    public static boolean isV2Config(String yaml) {
        Object loaded;
        try {
            loaded = new Yaml(new SafeConstructor(new LoaderOptions())).load(yaml);
        } catch (RuntimeException e) {
            return false;
        }
        if (!(loaded instanceof Map<?, ?> map))
            return false;
        boolean old = map.containsKey("announceUpdate") || map.containsKey("prefix");
        boolean current = map.containsKey("mine-defaults") || map.containsKey("update-check")
                || map.containsKey("reset-ms-per-tick");
        return old && !current;
    }

    /**
     * What {@link #addMissing} did.
     *
     * @param yaml  the new file (the same text if nothing was missing)
     * @param added dotted paths of the settings that were added
     */
    public record Update(String yaml, List<String> added) {

        public boolean changed() {
            return !added.isEmpty();
        }
    }

    /**
     * The user's file with the settings it's missing added from the bundled file.
     *
     * @param userOwned dotted paths of sections whose contents are the admin's choice (like a list of flags): if
     *                  the user's file has the section, nothing is added to it
     * @throws org.yaml.snakeyaml.error.YAMLException if the user's file is invalid YAML
     */
    public static Update addMissing(String bundledYaml, String userYaml, Set<String> userOwned) {
        new Yaml(new SafeConstructor(new LoaderOptions())).load(userYaml);
        Doc bundled = Doc.parse(bundledYaml);
        Doc user = Doc.parse(userYaml);
        TreeMap<Integer, StringBuilder> inserts = new TreeMap<>();
        List<String> added = new ArrayList<>();
        merge(bundled, bundled.root, user, user.root, "", userOwned, inserts, added);
        if (added.isEmpty())
            return new Update(userYaml, List.of());

        StringBuilder out = new StringBuilder();
        for (int i = 0; i <= user.lines.size(); i++) {
            StringBuilder insert = inserts.get(i);
            if (insert != null)
                out.append(insert);
            if (i < user.lines.size())
                out.append(user.lines.get(i)).append('\n');
        }
        return new Update(out.toString(), List.copyOf(added));
    }

    private static void merge(Doc bundled, Node from, Doc user, Node into, String prefix, Set<String> userOwned,
            TreeMap<Integer, StringBuilder> inserts, List<String> added) {
        int childIndent = into.children.isEmpty() ? (into == user.root ? 0 : into.indent + 2)
                : into.children.getFirst().indent;
        for (int i = 0; i < from.children.size(); i++) {
            Node child = from.children.get(i);
            String path = prefix.isEmpty() ? child.key : prefix + "." + child.key;
            Node own = into.child(child.key);
            if (own != null) {
                if (!own.inline && !child.children.isEmpty() && !userOwned.contains(path))
                    merge(bundled, child, user, own, path, userOwned, inserts, added);
                continue;
            }
            // After the setting it follows in the bundled file, or first in its section
            int at = into == user.root ? 0 : into.line + 1;
            for (int j = i - 1; j >= 0; j--) {
                Node before = into.child(from.children.get(j).key);
                if (before != null) {
                    at = before.end;
                    break;
                }
            }
            StringBuilder text = inserts.computeIfAbsent(at, k -> new StringBuilder());
            int shift = childIndent - child.indent;
            for (int line = child.start; line < child.end; line++) {
                // Its comments can start with an optional setting ({@code # name: value}) the file has already
                if (line < child.line && user.hasComment(bundled.lines.get(line)))
                    continue;
                text.append(reindent(bundled.lines.get(line), shift)).append('\n');
            }
            added.add(path);
        }
    }

    private static String reindent(String line, int shift) {
        if (shift > 0 && !line.isBlank())
            return " ".repeat(shift) + line;
        if (shift < 0) {
            int spaces = 0;
            while (spaces < line.length() && spaces < -shift && line.charAt(spaces) == ' ')
                spaces++;
            return line.substring(spaces);
        }
        return line;
    }

    /** A setting: its key line, the comments above it ({@code start}) and its contents up to {@code end}. */
    private static final class Node {
        final String key;
        final int indent;
        final int line;
        final boolean inline; // a value on the key's own line, like {@code flags: {}}
        int start;
        int end;
        final List<Node> children = new ArrayList<>();

        Node(String key, int indent, int line, boolean inline) {
            this.key = key;
            this.indent = indent;
            this.line = line;
            this.inline = inline;
        }

        Node child(String key) {
            for (Node child : children)
                if (child.key.equals(key))
                    return child;
            return null;
        }
    }

    private static final class Doc {
        final List<String> lines;
        final Node root;

        private Doc(List<String> lines, Node root) {
            this.lines = lines;
            this.root = root;
        }

        static Doc parse(String yaml) {
            List<String> lines = new ArrayList<>(List.of(yaml.replace("\r", "").split("\n", -1)));
            if (!lines.isEmpty() && lines.getLast().isEmpty())
                lines.removeLast(); // the text after the last line break
            Node root = new Node("", -1, -1, false);
            root.end = lines.size();
            List<Node> stack = new ArrayList<>(List.of(root));
            List<Node> all = new ArrayList<>();
            for (int i = 0; i < lines.size(); i++) {
                Matcher m = KEY.matcher(lines.get(i));
                if (!m.matches())
                    continue;
                int indent = m.group(1).length();
                String key = unquote(m.group(2).strip());
                String rest = m.group(3) == null ? "" : m.group(3).strip();
                Node node = new Node(key, indent, i, !rest.isEmpty() && !rest.startsWith("#"));
                node.start = commentsAbove(lines, i, indent);
                while (stack.getLast().indent >= indent)
                    stack.removeLast();
                stack.getLast().children.add(node);
                stack.add(node);
                all.add(node);
            }
            // A setting ends where the next one at its level or above starts (with that one's comments). Comments
            // after its contents that aren't indented deeper than itself aren't about it
            for (int n = 0; n < all.size(); n++) {
                Node node = all.get(n);
                node.end = lines.size();
                for (int next = n + 1; next < all.size(); next++) {
                    if (all.get(next).indent <= node.indent) {
                        node.end = all.get(next).start;
                        break;
                    }
                }
                while (node.end > node.line + 1 && isOutside(lines.get(node.end - 1), node.indent))
                    node.end--;
            }
            return new Doc(lines, root);
        }

        /** A blank line, or a comment that isn't indented deeper than this. */
        private static boolean isOutside(String line, int indent) {
            String stripped = line.stripLeading();
            return stripped.isEmpty() || stripped.startsWith("#") && line.length() - stripped.length() <= indent;
        }

        /** Whether the file has this comment line already, however it's indented. */
        boolean hasComment(String line) {
            String comment = line.strip();
            return comment.startsWith("#") && lines.stream().anyMatch(own -> own.strip().equals(comment));
        }

        /** The first line of the comments and blank lines right above a key that belong to it. */
        private static int commentsAbove(List<String> lines, int keyLine, int indent) {
            int start = keyLine;
            for (int i = keyLine - 1; i >= 0; i--) {
                String line = lines.get(i);
                if (line.isBlank()) {
                    start = i;
                    continue;
                }
                String stripped = line.stripLeading();
                if (!stripped.startsWith("#") || line.length() - stripped.length() != indent)
                    break;
                start = i;
            }
            return start;
        }

        private static String unquote(String key) {
            if (key.length() >= 2 && (key.startsWith("\"") && key.endsWith("\"")
                    || key.startsWith("'") && key.endsWith("'")))
                return key.substring(1, key.length() - 1);
            return key;
        }
    }
}
