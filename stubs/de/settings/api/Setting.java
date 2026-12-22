package de.settings.api;
public interface Setting<T> {
    T get();
    T get(java.util.UUID player);
    void set(T value);
    void set(java.util.UUID player, T value);
    interface Builder<T> {
        Builder<T> name(String name);
        Builder<T> description(String... lines);
        Builder<T> icon(org.bukkit.Material icon);
        Builder<T> def(T defaultValue);
        Builder<T> player();
        Builder<T> range(Number min, Number max);
        Builder<T> step(Number step);
        Builder<T> permission(String permission);
        Setting<T> build();
    }
}
