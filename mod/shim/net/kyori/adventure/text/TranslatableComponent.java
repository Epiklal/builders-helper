package net.kyori.adventure.text;

import java.util.List;

public final class TranslatableComponent extends Component {
    private final String key;
    private final String fallback;
    private final List<Component> args;

    TranslatableComponent(String key, String fallback, List<Component> args) {
        this.key = key;
        this.fallback = fallback;
        this.args = List.copyOf(args);
    }

    public String key() { return key; }
    public String fallback() { return fallback; }
    public List<Component> args() { return args; }

    @Override protected Component copyBase() { return new TranslatableComponent(key, fallback, args); }
}
