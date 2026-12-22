package de.settings.api;
public interface SettingsCategory {
    Setting.Builder<Boolean> bool(String key);
    Setting.Builder<Integer> integer(String key);
    Setting.Builder<String> text(String key);
    boolean isMigrated(String marker);
    void markMigrated(String marker);
}
