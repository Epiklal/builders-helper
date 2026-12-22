package org.bukkit.craftbukkit.inventory;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.level.Level;
import org.bukkit.Location;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;

public final class CraftInventoryView implements InventoryView {
    private final ServerPlayer player;
    private final AbstractContainerMenu menu;

    public CraftInventoryView(ServerPlayer player, AbstractContainerMenu menu) {
        this.player = player;
        this.menu = menu;
    }

    @Override public Inventory getTopInventory() {
        if (menu instanceof MerchantMenu mm) return new CraftMerchantInventory(((de.bauhilfe.mod.mixin.access.MerchantMenuAccess) mm).bauhilfe$tradeContainer());
        return new CraftContainerInventory(new net.minecraft.world.SimpleContainer(0));
    }

    /** Ohne Reichweiten-Pruefung, wenn force (Bukkit: checkReachable = false). */
    public static final class ForcedAccess implements ContainerLevelAccess {
        private final Level level;
        private final BlockPos pos;

        public ForcedAccess(Level level, BlockPos pos) {
            this.level = level;
            this.pos = pos;
        }

        @Override public <T> java.util.Optional<T> evaluate(java.util.function.BiFunction<Level, BlockPos, T> f) {
            return java.util.Optional.ofNullable(f.apply(level, pos));
        }
    }

    public static InventoryView open(ServerPlayer p, String kind, Location l, boolean force) {
        ServerLevel level = l == null ? p.level() : ((CraftWorld) l.getWorld()).getHandle();
        BlockPos pos = l == null ? p.blockPosition() : new BlockPos(l.getBlockX(), l.getBlockY(), l.getBlockZ());
        ContainerLevelAccess access = force ? new ForcedAccess(level, pos) : ContainerLevelAccess.create(level, pos);
        SimpleMenuProvider provider = switch (kind) {
            case "workbench" -> new SimpleMenuProvider((id, inv, pl) -> new CraftingMenu(id, inv, access), Component.translatable("container.crafting"));
            case "smithing" -> new SimpleMenuProvider((id, inv, pl) -> new SmithingMenu(id, inv, access), Component.translatable("container.upgrade"));
            case "loom" -> new SimpleMenuProvider((id, inv, pl) -> new LoomMenu(id, inv, access), Component.translatable("container.loom"));
            case "cartography" -> new SimpleMenuProvider((id, inv, pl) -> new CartographyTableMenu(id, inv, access), Component.translatable("container.cartography_table"));
            default -> throw new IllegalArgumentException(kind);
        };
        p.openMenu(provider);
        return new CraftInventoryView(p, p.containerMenu);
    }
}
