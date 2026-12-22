package org.bukkit.entity;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.CommandSender;
import org.bukkit.damage.DamageSource;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;

public interface Player extends LivingEntity, CommandSender {
    @Override String getName();
    GameMode getGameMode();
    PlayerInventory getInventory();
    InventoryView getOpenInventory();
    BlockFace getFacing();
    boolean isSneaking();
    boolean isFlying();
    boolean isGliding();
    boolean isOnline();
    Locale locale();
    int getClientViewDistance();
    Input getCurrentInput();
    boolean breakBlock(Block block);
    boolean canSee(Entity entity);
    void hideEntity(Plugin plugin, Entity entity);
    void showEntity(Plugin plugin, Entity entity);
    void damage(double amount, DamageSource source);
    boolean discoverRecipe(NamespacedKey recipe);
    int discoverRecipes(Collection<NamespacedKey> recipes);
    InventoryView openWorkbench(Location location, boolean force);
    InventoryView openSmithingTable(Location location, boolean force);
    InventoryView openLoom(Location location, boolean force);
    InventoryView openCartographyTable(Location location, boolean force);
    void playSound(Location location, Sound sound, SoundCategory category, float volume, float pitch);
    void sendActionBar(Component message);
    void sendBlockDamage(Location location, float progress, int sourceId);
    void sendMultiBlockChange(Map<? extends io.papermc.paper.math.Position, BlockData> changes);
    void sendResourcePacks(net.kyori.adventure.resource.ResourcePackRequest request);
    void swingHand(EquipmentSlot hand);
    void swingMainHand();
    Spigot spigot();

    interface Spigot {
        void respawn();
    }
}
