package org.bukkit.inventory;

import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Huelle um einen Vanilla-ItemStack. Aus Inventaren kommt sie als Spiegel (Aenderungen wirken direkt),
 * wie CraftItemStack.asCraftMirror.
 */
public class ItemStack implements Cloneable {
    private net.minecraft.world.item.ItemStack handle;

    private ItemStack(net.minecraft.world.item.ItemStack handle) { this.handle = handle; }

    public ItemStack(Material type) { this(type, 1); }

    public ItemStack(Material type, int amount) {
        this(type == null || type.isAir() || type.item() == null
                ? net.minecraft.world.item.ItemStack.EMPTY
                : new net.minecraft.world.item.ItemStack(type.item(), amount));
    }

    public static ItemStack mirror(net.minecraft.world.item.ItemStack s) { return new ItemStack(s == null ? net.minecraft.world.item.ItemStack.EMPTY : s); }
    public static ItemStack copyOf(net.minecraft.world.item.ItemStack s) { return new ItemStack(s == null ? net.minecraft.world.item.ItemStack.EMPTY : s.copy()); }
    public static ItemStack empty() { return new ItemStack(net.minecraft.world.item.ItemStack.EMPTY); }

    public net.minecraft.world.item.ItemStack handle() { return handle; }

    public Material getType() {
        return handle.isEmpty() ? Material.AIR : Material.of(handle.getItem());
    }

    public void setType(Material type) {
        handle = new net.minecraft.world.item.ItemStack(type.item(), Math.max(1, handle.getCount()));
    }

    public int getAmount() { return handle.isEmpty() ? 0 : handle.getCount(); }

    public void setAmount(int amount) {
        if (handle == net.minecraft.world.item.ItemStack.EMPTY) return;
        handle.setCount(amount);
    }

    public int getMaxStackSize() { return handle.getMaxStackSize(); }
    public boolean isEmpty() { return handle.isEmpty(); }

    public boolean hasItemMeta() { return !handle.isEmpty() && !handle.getComponentsPatch().isEmpty(); }
    public ItemMeta getItemMeta() { return handle.isEmpty() ? null : new org.bukkit.craftbukkit.inventory.CraftItemMeta(handle.copy()); }

    public boolean setItemMeta(ItemMeta meta) {
        if (handle.isEmpty()) return false;
        ((org.bukkit.craftbukkit.inventory.CraftItemMeta) meta).applyTo(handle);
        return true;
    }

    public boolean editMeta(Consumer<? super ItemMeta> consumer) {
        ItemMeta m = getItemMeta();
        if (m == null) return false;
        consumer.accept(m);
        return setItemMeta(m);
    }

    public boolean isSimilar(ItemStack other) {
        if (other == null) return false;
        if (other == this) return true;
        if (handle.isEmpty() || other.handle.isEmpty()) return handle.isEmpty() == other.handle.isEmpty();
        return net.minecraft.world.item.ItemStack.isSameItemSameComponents(handle, other.handle);
    }

    public boolean containsEnchantment(Enchantment e) { return getEnchantmentLevel(e) > 0; }

    public int getEnchantmentLevel(Enchantment e) {
        var h = CraftServer.get().enchantment(e.key());
        return h == null ? 0 : net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(h, handle);
    }

    @Override public ItemStack clone() { return new ItemStack(handle.copy()); }

    @Override public boolean equals(Object o) {
        return o instanceof ItemStack s && getAmount() == s.getAmount() && isSimilar(s);
    }

    @Override public int hashCode() { return getType().hashCode() * 31 + getAmount(); }
    @Override public String toString() { return "ItemStack{" + getType() + " x " + getAmount() + "}"; }
}
