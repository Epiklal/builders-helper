package net.kyori.adventure.resource;

import java.net.URI;
import java.util.UUID;

public record ResourcePackInfo(UUID id, URI uri, String hash) implements ResourcePackInfoLike {
    public static ResourcePackInfo resourcePackInfo(UUID id, URI uri, String hash) { return new ResourcePackInfo(id, uri, hash); }

    @Override public ResourcePackInfo asResourcePackInfo() { return this; }
}
