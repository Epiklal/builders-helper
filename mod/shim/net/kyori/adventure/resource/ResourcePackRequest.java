package net.kyori.adventure.resource;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.minecraft.network.protocol.common.ClientboundResourcePackPopPacket;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.server.level.ServerPlayer;

public final class ResourcePackRequest {
    private final List<ResourcePackInfo> packs;
    private final Component prompt;
    private final boolean replace;
    private final boolean required;

    private ResourcePackRequest(List<ResourcePackInfo> packs, Component prompt, boolean replace, boolean required) {
        this.packs = packs;
        this.prompt = prompt;
        this.replace = replace;
        this.required = required;
    }

    public static Builder resourcePackRequest() { return new Builder(); }

    public void send(ServerPlayer player) {
        if (replace) player.connection.send(new ClientboundResourcePackPopPacket(Optional.empty()));
        Optional<net.minecraft.network.chat.Component> p = prompt == null ? Optional.empty()
                : Optional.of(Component.toVanilla(prompt, org.bukkit.craftbukkit.entity.CraftEntity.of(player) instanceof org.bukkit.entity.Player bp ? bp.locale() : null));
        for (ResourcePackInfo i : packs) {
            player.connection.send(new ClientboundResourcePackPushPacket(i.id(), i.uri().toString(), i.hash() == null ? "" : i.hash(), required, p));
        }
    }

    public static final class Builder {
        private final List<ResourcePackInfo> packs = new ArrayList<>();
        private Component prompt;
        private boolean replace;
        private boolean required;

        public Builder packs(ResourcePackInfoLike first, ResourcePackInfoLike... others) {
            packs.add(first.asResourcePackInfo());
            for (ResourcePackInfoLike o : others) packs.add(o.asResourcePackInfo());
            return this;
        }

        public Builder prompt(Component prompt) { this.prompt = prompt; return this; }
        public Builder replace(boolean replace) { this.replace = replace; return this; }
        public Builder required(boolean required) { this.required = required; return this; }
        public ResourcePackRequest build() { return new ResourcePackRequest(List.copyOf(packs), prompt, replace, required); }
    }
}
