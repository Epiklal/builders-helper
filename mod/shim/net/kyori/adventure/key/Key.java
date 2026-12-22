package net.kyori.adventure.key;

public interface Key {
    String namespace();
    String value();
    default String asString() { return namespace() + ":" + value(); }

    static Key key(String namespace, String value) {
        return new Key() {
            public String namespace() { return namespace; }
            public String value() { return value; }
            @Override public String toString() { return asString(); }
        };
    }
}
