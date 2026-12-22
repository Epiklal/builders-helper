package de.bauhilfe;

import java.util.UUID;

/**
 * Ein Einstellungswert. Kommt aus dem Settings-Plugin (wenn installiert) oder aus config.yml.
 * Spieler-Werte (get/set mit UUID) gibt es nur bei den Funktions-Schaltern.
 */
interface Opt<T> {
    T get();

    void set(T value);

    default T get(UUID player) {
        return get();
    }

    default void set(UUID player, T value) {
        set(value);
    }
}
