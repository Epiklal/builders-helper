package net.kyori.adventure.text.format;

public interface TextColor extends StyleBuilderApplicable {
    int value();

    static TextColor color(int rgb) { return () -> rgb; }
}
