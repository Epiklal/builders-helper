package net.kyori.adventure.translation;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import net.kyori.adventure.key.Key;

public final class GlobalTranslator implements Translator {
    private static final GlobalTranslator INSTANCE = new GlobalTranslator();
    private final CopyOnWriteArrayList<Translator> sources = new CopyOnWriteArrayList<>();

    public static GlobalTranslator translator() { return INSTANCE; }

    public boolean addSource(Translator t) { return sources.addIfAbsent(t); }
    public boolean removeSource(Translator t) { return sources.remove(t); }

    @Override public Key name() { return Key.key("adventure", "global"); }

    @Override public MessageFormat translate(String key, Locale locale) {
        for (Translator t : sources) {
            MessageFormat f = t.translate(key, locale);
            if (f != null) return f;
        }
        return null;
    }
}
