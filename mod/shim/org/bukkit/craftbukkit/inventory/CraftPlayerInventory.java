package org.bukkit.craftbukkit.inventory;

import java.util.HashMap;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

public final class CraftPlayerInventory extends CraftEntityEquipment implements PlayerInventory {
    private final ServerPlayer player;

    public CraftPlayerInventory(ServerPlayer player) {
        super(player);
        this.player = player;
    }

    private net.minecraft.world.entity.player.Inventory inv() { return player.getInventory(); }

    @Override public int getSize() { return 41; }
    @Override public ItemStack getItem(int i) { return ItemStack.mirror(inv().getItem(i)); }

    @Override public void setItem(int i, ItemStack item) {
        inv().setItem(i, item == null ? net.minecraft.world.item.ItemStack.EMPTY : item.handle().copy());
    }

    @Override public ItemStack[] getContents() {
        ItemStack[] out = new ItemStack[getSize()];
        for (int i = 0; i < out.length; i++) out[i] = getItem(i);
        return out;
    }

    @Override public HashMap<Integer, ItemStack> addItem(ItemStack... items) {
        HashMap<Integer, ItemStack> left = new HashMap<>();
        for (int i = 0; i < items.length; i++) {
            if (items[i] == null || items[i].isEmpty()) continue;
            net.minecraft.world.item.ItemStack s = items[i].handle().copy();
            inv().add(s);
            if (!s.isEmpty()) left.put(i, ItemStack.copyOf(s));
        }
        player.containerMenu.broadcastChanges();
        return left;
    }

    @Override public HashMap<Integer, ItemStack> removeItem(ItemStack... items) {
        HashMap<Integer, ItemStack> left = new HashMap<>();
        for (int i = 0; i < items.length; i++) {
            ItemStack want = items[i];
            if (want == null) continue;
            int toRemove = want.getAmount();
            for (int slot = 0; slot < inv().getContainerSize() && toRemove > 0; slot++) {
                net.minecraft.world.item.ItemStack s = inv().getItem(slot);
                if (s.isEmpty() || !net.minecraft.world.item.ItemStack.isSameItemSameComponents(s, want.handle())) continue;
                int take = Math.min(toRemove, s.getCount());
                s.shrink(take);
                if (s.isEmpty()) inv().setItem(slot, net.minecraft.world.item.ItemStack.EMPTY);
                toRemove -= take;
            }
            if (toRemove > 0) {
                ItemStack rest = want.clone();
                rest.setAmount(toRemove);
                left.put(i, rest);
            }
        }
        player.containerMenu.broadcastChanges();
        return left;
    }

    @Override public boolean containsAtLeast(ItemStack item, int amount) {
        if (item == null) return false;
        if (amount <= 0) return true;
        int n = 0;
        for (int slot = 0; slot < inv().getContainerSize(); slot++) {
            net.minecraft.world.item.ItemStack s = inv().getItem(slot);
            if (!s.isEmpty() && net.minecraft.world.item.ItemStack.isSameItemSameComponents(s, item.handle())) n += s.getCount();
            if (n >= amount) return true;
        }
        return false;
    }

    @Override public int getHeldItemSlot() { return inv().getSelectedSlot(); }

    @Override public void setHeldItemSlot(int slot) {
        inv().setSelectedSlot(slot);
        player.connection.send(new ClientboundSetHeldSlotPacket(slot));
    }

    @Override public ItemStack getItem(EquipmentSlot slot) { return ItemStack.mirror(player.getItemBySlot(slot.vanilla)); }

    @Override public void setItem(EquipmentSlot slot, ItemStack item) {
        player.setItemSlot(slot.vanilla, item == null ? net.minecraft.world.item.ItemStack.EMPTY : item.handle().copy());
    }

    @Override public void setItemInMainHand(ItemStack item) { setItem(EquipmentSlot.HAND, item); }
    @Override public void setItemInOffHand(ItemStack item) { setItem(EquipmentSlot.OFF_HAND, item); }
}
