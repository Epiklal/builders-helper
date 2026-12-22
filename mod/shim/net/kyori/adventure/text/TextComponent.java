package net.kyori.adventure.text;

public final class TextComponent extends Component {
    private final String content;

    TextComponent(String content) { this.content = content; }

    public String content() { return content; }

    @Override protected Component copyBase() { return new TextComponent(content); }
}
