package net.kyori.adventure.text.format;

public final class NamedTextColor implements TextColor {
    public static final NamedTextColor BLACK = new NamedTextColor(0x000000);
    public static final NamedTextColor DARK_BLUE = new NamedTextColor(0x0000aa);
    public static final NamedTextColor DARK_GREEN = new NamedTextColor(0x00aa00);
    public static final NamedTextColor DARK_AQUA = new NamedTextColor(0x00aaaa);
    public static final NamedTextColor DARK_RED = new NamedTextColor(0xaa0000);
    public static final NamedTextColor DARK_PURPLE = new NamedTextColor(0xaa00aa);
    public static final NamedTextColor GOLD = new NamedTextColor(0xffaa00);
    public static final NamedTextColor GRAY = new NamedTextColor(0xaaaaaa);
    public static final NamedTextColor DARK_GRAY = new NamedTextColor(0x555555);
    public static final NamedTextColor BLUE = new NamedTextColor(0x5555ff);
    public static final NamedTextColor GREEN = new NamedTextColor(0x55ff55);
    public static final NamedTextColor AQUA = new NamedTextColor(0x55ffff);
    public static final NamedTextColor RED = new NamedTextColor(0xff5555);
    public static final NamedTextColor LIGHT_PURPLE = new NamedTextColor(0xff55ff);
    public static final NamedTextColor YELLOW = new NamedTextColor(0xffff55);
    public static final NamedTextColor WHITE = new NamedTextColor(0xffffff);

    private final int value;

    private NamedTextColor(int value) { this.value = value; }

    @Override public int value() { return value; }
}
