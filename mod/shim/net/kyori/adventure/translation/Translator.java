package net.kyori.adventure.translation;

import java.text.MessageFormat;
import java.util.Locale;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.util.TriState;

public interface Translator {
    Key name();
    default TriState hasAnyTranslations() { return TriState.NOT_SET; }
    MessageFormat translate(String key, Locale locale);
}
