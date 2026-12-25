package de.bauhilfe;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.translation.GlobalTranslator;
import net.kyori.adventure.translation.Translator;
import net.kyori.adventure.util.TriState;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Texte in der Sprache des Minecraft-Clients: Deutsch fuer de_*, sonst Englisch.
 * Alle Texte sind uebersetzbare Komponenten ("bauhilfe.<key>"); Paper setzt sie beim Senden
 * an jeden Spieler in dessen Sprache ein. Texte stehen in lang_de.properties / lang_en.properties.
 */
final class Lang implements Translator {
    private static final String PREFIX = "bauhilfe.";
    private static final Lang INSTANCE = new Lang();
    private final Map<String, MessageFormat> de = new HashMap<>();
    private final Map<String, MessageFormat> en = new HashMap<>();
    private final Map<String, String> enRaw = new HashMap<>();

    static void init(JavaPlugin plugin) {
        INSTANCE.load(plugin, "lang_en.properties", Locale.ENGLISH, INSTANCE.en, true);
        INSTANCE.load(plugin, "lang_de.properties", Locale.GERMAN, INSTANCE.de, false);
        GlobalTranslator.translator().addSource(INSTANCE);
    }

    static void shutdown() {
        GlobalTranslator.translator().removeSource(INSTANCE);
    }

    private void load(JavaPlugin plugin, String file, Locale locale, Map<String, MessageFormat> into, boolean keepRaw) {
        Properties p = new Properties();
        try (InputStream in = plugin.getResource(file)) {
            if (in == null) throw new IllegalStateException(file + " fehlt im Jar");
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (java.io.IOException ex) {
            throw new IllegalStateException(ex);
        }
        for (String k : p.stringPropertyNames()) {
            String v = p.getProperty(k);
            into.put(PREFIX + k, new MessageFormat(v, locale));
            if (keepRaw) enRaw.put(k, v);
        }
    }

    /** Spieler mit deutschem Client, Konsole auf deutschem System? (nur fuer Tab-Vorschlaege; Texte laufen ueber den Translator) */
    static boolean german(CommandSender s) {
        return (s instanceof Player p ? p.locale() : Locale.getDefault()).getLanguage().equals("de");
    }

    /** Uebersetzbarer Text. Argumente: Komponenten bleiben, alles andere wird als Text eingesetzt. */
    static Component tr(String key, Object... args) {
        List<ComponentLike> a = new ArrayList<>(args.length);
        for (Object o : args) a.add(o instanceof ComponentLike c ? c : Component.text(String.valueOf(o)));
        return Component.translatable(PREFIX + key, fallback(INSTANCE.enRaw.getOrDefault(key, key)), a);
    }

    static Component tr(TextColor color, String key, Object... args) {
        return tr(key, args).color(color);
    }

    /**
     * Englischer Text im Format des Clients (%1$s ...) fuer Stellen, an denen der Server nicht uebersetzt
     * (z.B. Item-Namen) - dann sieht der Client wenigstens Englisch statt des Schluessels.
     */
    private static String fallback(String messageFormat) {
        StringBuilder sb = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < messageFormat.length(); i++) {
            char c = messageFormat.charAt(i);
            if (c == '\'') {
                if (i + 1 < messageFormat.length() && messageFormat.charAt(i + 1) == '\'') {
                    sb.append('\'');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (c == '{' && !quoted) {
                int end = messageFormat.indexOf('}', i);
                int n = Integer.parseInt(messageFormat.substring(i + 1, end).trim());
                sb.append('%').append(n + 1).append("$s");
                i = end;
            } else if (c == '%') {
                sb.append("%%");
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    @Override
    public Key name() {
        return Key.key("bauhilfe", "lang");
    }

    @Override
    public TriState hasAnyTranslations() {
        return TriState.TRUE;
    }

    @Override
    public MessageFormat translate(String key, Locale locale) {
        if (!key.startsWith(PREFIX)) return null;
        MessageFormat f = locale != null && locale.getLanguage().equals("de") ? de.get(key) : null;
        return f != null ? f : en.get(key);
    }
}
