package net.kyori.adventure.text;

import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.format.StyleBuilderApplicable;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.translation.GlobalTranslator;

/** Kleines Adventure: Text, uebersetzbarer Text, Farbe, Dekoration, Kinder. */
public abstract class Component implements ComponentLike {
    protected TextColor color;
    protected final Map<TextDecoration, Boolean> decorations = new EnumMap<>(TextDecoration.class);
    protected final List<Component> children = new ArrayList<>();

    public static TextComponent text(String content) { return new TextComponent(content); }

    public static TextComponent text(String content, TextColor color) {
        TextComponent t = new TextComponent(content);
        t.color = color;
        return t;
    }

    public static Component empty() { return new TextComponent(""); }

    public static TranslatableComponent translatable(String key) { return new TranslatableComponent(key, null, List.of()); }

    public static TranslatableComponent translatable(String key, String fallback, List<? extends ComponentLike> args, StyleBuilderApplicable... style) {
        List<Component> a = new ArrayList<>();
        for (ComponentLike c : args) a.add(c.asComponent());
        TranslatableComponent t = new TranslatableComponent(key, fallback, a);
        for (StyleBuilderApplicable s : style) {
            if (s instanceof TextColor c) t.color = c;
            else if (s instanceof TextDecoration d) t.decorations.put(d, true);
        }
        return t;
    }

    protected abstract Component copyBase();

    protected Component copy() {
        Component c = copyBase();
        c.color = color;
        c.decorations.putAll(decorations);
        c.children.addAll(children);
        return c;
    }

    @Override public Component asComponent() { return this; }

    public Component append(Component other) {
        Component c = copy();
        c.children.add(other);
        return c;
    }

    public Component append(ComponentLike other) { return append(other.asComponent()); }

    public Component color(TextColor color) {
        Component c = copy();
        c.color = color;
        return c;
    }

    public Component decoration(TextDecoration d, boolean flag) {
        Component c = copy();
        c.decorations.put(d, flag);
        return c;
    }

    public List<Component> children() { return children; }

    // ------------------------------------------------------------------ nach Vanilla

    /** Mit locale: Texte aus dem GlobalTranslator in der Sprache des Spielers. Ohne: Fallback des Clients. */
    public static net.minecraft.network.chat.Component toVanilla(Component c, Locale locale) {
        net.minecraft.network.chat.MutableComponent out;
        if (c instanceof TextComponent t) {
            out = net.minecraft.network.chat.Component.literal(t.content());
        } else if (c instanceof TranslatableComponent t) {
            Object[] args = new Object[t.args().size()];
            for (int i = 0; i < args.length; i++) args[i] = toVanilla(t.args().get(i), locale);
            MessageFormat f = locale == null ? null : GlobalTranslator.translator().translate(t.key(), locale);
            String fallback = f != null ? clientPattern(f.toPattern()) : t.fallback();
            out = fallback == null ? net.minecraft.network.chat.Component.translatable(t.key(), args)
                    : net.minecraft.network.chat.Component.translatableWithFallback(t.key(), fallback, args);
        } else {
            out = net.minecraft.network.chat.Component.empty();
        }
        net.minecraft.network.chat.Style st = net.minecraft.network.chat.Style.EMPTY;
        if (c.color != null) st = st.withColor(c.color.value());
        for (Map.Entry<TextDecoration, Boolean> d : c.decorations.entrySet()) {
            boolean v = d.getValue();
            st = switch (d.getKey()) {
                case BOLD -> st.withBold(v);
                case ITALIC -> st.withItalic(v);
                case UNDERLINED -> st.withUnderlined(v);
                case STRIKETHROUGH -> st.withStrikethrough(v);
                case OBFUSCATED -> st.withObfuscated(v);
            };
        }
        out.setStyle(st);
        for (Component child : c.children) out.append(toVanilla(child, locale));
        return out;
    }

    /** MessageFormat-Muster ({0}, '') in das Format des Clients (%1$s) umsetzen. */
    public static String clientPattern(String mf) {
        StringBuilder sb = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < mf.length(); i++) {
            char ch = mf.charAt(i);
            if (ch == '\'') {
                if (i + 1 < mf.length() && mf.charAt(i + 1) == '\'') {
                    sb.append('\'');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (ch == '{' && !quoted) {
                int end = mf.indexOf('}', i);
                String inner = mf.substring(i + 1, end).trim();
                int comma = inner.indexOf(',');
                int n = Integer.parseInt(comma < 0 ? inner : inner.substring(0, comma).trim());
                sb.append('%').append(n + 1).append("$s");
                i = end;
            } else if (ch == '%') {
                sb.append("%%");
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    /** Reiner Text (fuer die Konsole). */
    public static String plain(Component c, Locale locale) { return toVanilla(c, locale).getString(); }
}
