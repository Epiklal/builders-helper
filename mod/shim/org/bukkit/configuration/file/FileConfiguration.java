package org.bukkit.configuration.file;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sehr kleines YAML: verschachtelte Schluessel, Zahlen, true/false und Strings (auch in Anfuehrungszeichen).
 * Reicht fuer die config.yml von BauHilfe.
 */
public class FileConfiguration {
    private final Map<String, Object> root = new LinkedHashMap<>();

    public static FileConfiguration load(Reader in) throws IOException {
        FileConfiguration c = new FileConfiguration();
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[4096];
        int n;
        while ((n = in.read(buf)) > 0) sb.append(buf, 0, n);
        List<int[]> stack = new ArrayList<>();
        List<String> path = new ArrayList<>();
        for (String raw : sb.toString().split("\r?\n")) {
            String line = stripComment(raw);
            if (line.isBlank()) continue;
            int indent = 0;
            while (indent < line.length() && line.charAt(indent) == ' ') indent++;
            String t = line.trim();
            int colon = t.indexOf(':');
            if (colon < 0) continue;
            while (!stack.isEmpty() && stack.get(stack.size() - 1)[0] >= indent) {
                stack.remove(stack.size() - 1);
                path.remove(path.size() - 1);
            }
            String key = unquote(t.substring(0, colon).trim());
            String value = t.substring(colon + 1).trim();
            if (value.isEmpty()) {
                stack.add(new int[]{indent});
                path.add(key);
            } else {
                String full = path.isEmpty() ? key : String.join(".", path) + "." + key;
                c.root.put(full, parse(value));
            }
        }
        return c;
    }

    private static String stripComment(String s) {
        boolean sq = false, dq = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\'' && !dq) sq = !sq;
            else if (ch == '"' && !sq) dq = !dq;
            else if (ch == '#' && !sq && !dq && (i == 0 || Character.isWhitespace(s.charAt(i - 1)))) return s.substring(0, i);
        }
        return s;
    }

    private static String unquote(String v) {
        if (v.length() >= 2 && ((v.startsWith("\"") && v.endsWith("\"")) || (v.startsWith("'") && v.endsWith("'")))) {
            String inner = v.substring(1, v.length() - 1);
            return v.startsWith("'") ? inner.replace("''", "'") : inner.replace("\\\"", "\"").replace("\\\\", "\\");
        }
        return v;
    }

    private static Object parse(String v) {
        if (v.startsWith("\"") || v.startsWith("'")) return unquote(v);
        if (v.equalsIgnoreCase("true")) return Boolean.TRUE;
        if (v.equalsIgnoreCase("false")) return Boolean.FALSE;
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException ignored) {
        }
        try {
            return Double.parseDouble(v);
        } catch (NumberFormatException ignored) {
        }
        return v;
    }

    public Object get(String path) { return root.get(path); }
    public boolean contains(String path) { return root.containsKey(path); }

    /** Wert oder Abschnitt vorhanden? */
    public boolean isSet(String path) {
        for (String k : root.keySet()) if (k.equals(path) || k.startsWith(path + ".")) return true;
        return false;
    }

    public boolean isInt(String path) { return root.get(path) instanceof Integer; }
    public int getInt(String path) { return getInt(path, 0); }

    public int getInt(String path, int def) {
        Object o = root.get(path);
        return o instanceof Number n ? n.intValue() : def;
    }

    public boolean getBoolean(String path, boolean def) {
        Object o = root.get(path);
        return o instanceof Boolean b ? b : def;
    }

    public String getString(String path, String def) {
        Object o = root.get(path);
        return o == null ? def : String.valueOf(o);
    }

    public void set(String path, Object value) {
        if (value == null) root.remove(path);
        else root.put(path, value);
    }

    /** Schreibt flach verschachtelt zurueck (Kommentare gehen verloren). */
    public void save(Writer out) throws IOException {
        Map<String, Object> tree = new LinkedHashMap<>();
        for (var e : root.entrySet()) {
            String[] parts = e.getKey().split("\\.");
            Map<String, Object> cur = tree;
            for (int i = 0; i < parts.length - 1; i++) {
                @SuppressWarnings("unchecked")
                Map<String, Object> next = (Map<String, Object>) cur.computeIfAbsent(parts[i], k -> new LinkedHashMap<String, Object>());
                cur = next;
            }
            cur.put(parts[parts.length - 1], e.getValue());
        }
        write(out, tree, 0);
    }

    @SuppressWarnings("unchecked")
    private static void write(Writer out, Map<String, Object> m, int indent) throws IOException {
        for (var e : m.entrySet()) {
            out.write(" ".repeat(indent) + e.getKey() + ":");
            if (e.getValue() instanceof Map<?, ?> sub) {
                out.write("\n");
                write(out, (Map<String, Object>) sub, indent + 2);
            } else if (e.getValue() instanceof String s) {
                out.write(" \"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"\n");
            } else {
                out.write(" " + e.getValue() + "\n");
            }
        }
    }
}
