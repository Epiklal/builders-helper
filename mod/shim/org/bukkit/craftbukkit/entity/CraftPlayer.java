package org.bukkit.craftbukkit.entity;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import org.bukkit.GameMode;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.craftbukkit.block.CraftBlockData;
import org.bukkit.craftbukkit.inventory.CraftInventoryView;
import org.bukkit.craftbukkit.inventory.CraftPlayerInventory;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.Entity;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;

public final class CraftPlayer extends CraftLivingEntity implements org.bukkit.entity.Player {
    CraftPlayer(ServerPlayer p) { super(p); }

    @Override public ServerPlayer getHandle() { return (ServerPlayer) entity; }

    @Override public String getName() { return getHandle().getGameProfile().name(); }
    @Override public GameMode getGameMode() { return GameMode.of(getHandle().gameMode()); }
    @Override public PlayerInventory getInventory() { return new CraftPlayerInventory(getHandle()); }
    @Override public InventoryView getOpenInventory() { return new CraftInventoryView(getHandle(), getHandle().containerMenu); }
    @Override public BlockFace getFacing() { return BlockFace.of(net.minecraft.core.Direction.fromYRot(getHandle().getYRot())); }
    @Override public boolean isSneaking() { return getHandle().isShiftKeyDown(); }
    @Override public boolean isFlying() { return getHandle().getAbilities().flying; }
    @Override public boolean isGliding() { return getHandle().isFallFlying(); }
    @Override public boolean isOnline() { return !getHandle().hasDisconnected() && CraftServer.get().handle().getPlayerList().getPlayer(getUniqueId()) == getHandle(); }

    @Override public Locale locale() {
        String lang = getHandle().clientInformation().language();
        return lang == null ? Locale.ENGLISH : Locale.forLanguageTag(lang.replace('_', '-'));
    }

    @Override public int getClientViewDistance() { return getHandle().clientInformation().viewDistance(); }

    @Override public Input getCurrentInput() {
        net.minecraft.world.entity.player.Input in = getHandle().getLastClientInput();
        return new Input() {
            public boolean isForward() { return in.forward(); }
            public boolean isBackward() { return in.backward(); }
            public boolean isLeft() { return in.left(); }
            public boolean isRight() { return in.right(); }
            public boolean isJump() { return in.jump(); }
            public boolean isSneak() { return in.shift(); }
            public boolean isSprint() { return in.sprint(); }
        };
    }

    @Override public boolean breakBlock(Block block) {
        return getHandle().gameMode.destroyBlock(((CraftBlock) block).pos());
    }

    @Override public boolean canSee(Entity e) { return de.bauhilfe.mod.Visibility.canSee(getHandle(), ((CraftEntity) e).getHandle()); }
    @Override public void hideEntity(Plugin plugin, Entity e) { de.bauhilfe.mod.Visibility.hide(getHandle(), ((CraftEntity) e).getHandle()); }
    @Override public void showEntity(Plugin plugin, Entity e) { de.bauhilfe.mod.Visibility.show(getHandle(), ((CraftEntity) e).getHandle()); }

    @Override public void damage(double amount, DamageSource source) {
        getHandle().hurtServer(level(), source.toVanilla(level()), (float) amount);
    }

    @Override public boolean discoverRecipe(NamespacedKey key) { return discoverRecipes(java.util.List.of(key)) > 0; }

    @Override public int discoverRecipes(Collection<NamespacedKey> keys) {
        return CraftServer.get().awardRecipes(getHandle(), keys);
    }

    @Override public InventoryView openWorkbench(Location l, boolean force) { return CraftInventoryView.open(getHandle(), "workbench", l, force); }
    @Override public InventoryView openSmithingTable(Location l, boolean force) { return CraftInventoryView.open(getHandle(), "smithing", l, force); }
    @Override public InventoryView openLoom(Location l, boolean force) { return CraftInventoryView.open(getHandle(), "loom", l, force); }
    @Override public InventoryView openCartographyTable(Location l, boolean force) { return CraftInventoryView.open(getHandle(), "cartography", l, force); }

    @Override public void playSound(Location l, Sound sound, SoundCategory c, float volume, float pitch) {
        if (sound == null) return;
        getHandle().connection.send(new ClientboundSoundPacket(sound.holder, c.vanilla, l.getX(), l.getY(), l.getZ(), volume, pitch,
                getHandle().getRandom().nextLong()));
    }

    @Override public void sendActionBar(Component message) {
        getHandle().sendSystemMessage(net.kyori.adventure.text.Component.toVanilla(message, locale()), true);
    }

    @Override public void sendMessage(String message) { getHandle().sendSystemMessage(net.minecraft.network.chat.Component.literal(message)); }
    @Override public void sendMessage(Component message) { getHandle().sendSystemMessage(net.kyori.adventure.text.Component.toVanilla(message, locale())); }
    @Override public boolean hasPermission(String permission) { return CraftServer.get().hasPermission(getHandle(), permission); }

    @Override public void sendBlockDamage(Location l, float progress, int sourceId) {
        int stage = (int) (9 * progress);
        if (progress <= 0f) stage = -1;
        getHandle().connection.send(new ClientboundBlockDestructionPacket(sourceId, new BlockPos(l.getBlockX(), l.getBlockY(), l.getBlockZ()), stage));
    }

    @Override public void sendMultiBlockChange(Map<? extends io.papermc.paper.math.Position, BlockData> changes) {
        for (var e : changes.entrySet()) {
            io.papermc.paper.math.Position p = e.getKey();
            getHandle().connection.send(new ClientboundBlockUpdatePacket(new BlockPos(p.blockX(), p.blockY(), p.blockZ()), CraftBlockData.state(e.getValue())));
        }
    }

    @Override public void sendResourcePacks(net.kyori.adventure.resource.ResourcePackRequest request) {
        request.send(getHandle());
    }

    @Override public void swingHand(EquipmentSlot hand) {
        getHandle().swing(hand == EquipmentSlot.OFF_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
    }

    @Override public void swingMainHand() { swingHand(EquipmentSlot.HAND); }

    @Override public boolean teleport(Location loc) {
        if (getHandle().isPassenger()) getHandle().stopRiding();
        return super.teleport(loc);
    }

    @Override public Spigot spigot() {
        return () -> {
            if (getHandle().isDeadOrDying() && !getHandle().hasDisconnected()) {
                getHandle().connection.handleClientCommand(new net.minecraft.network.protocol.game.ServerboundClientCommandPacket(
                        net.minecraft.network.protocol.game.ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
            }
        };
    }
}
