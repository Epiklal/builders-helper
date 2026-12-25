package de.bauhilfe.mod;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.craftbukkit.block.CraftBlockData;
import org.bukkit.craftbukkit.block.CraftBlockState;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** Uebersetzt Vanilla-Ablaeufe in Bukkit-Events. Wird nur von den Mixins aufgerufen, immer im Server-Thread. */
public final class Hooks {
    private Hooks() {}

    // ------------------------------------------------------------------ Grundlagen

    public static boolean on(Class<? extends Event> type) { return BauHilfeMod.active(type); }

    public static <T extends Event> T call(T e) {
        CraftServer.get().getPluginManager().callEvent(e);
        return e;
    }

    /** Beim Stoppen des Servers: keine Verweise auf alte Welten/Spieler behalten (Einzelspieler/LAN). */
    public static void reset() {
        LAST_INTERACT.clear();
        denyBlock = denyItem = false;
        breakPos = null;
        breakLevel = null;
        place = null;
        pluginRemoving = null;
        inPhysics = false;
        firePos = null;
        synchronized (PENDING) { PENDING.clear(); }
        lastPurchaser = null;
        lastPurchaseTick = -1;
    }

    public static Player player(ServerPlayer p) { return (Player) CraftEntity.of(p); }
    public static org.bukkit.entity.Entity entity(Entity e) { return CraftEntity.of(e); }
    public static Block block(Level level, BlockPos pos) { return CraftBlock.at((ServerLevel) level, pos.immutable()); }

    public static void resyncBlock(ServerPlayer p, Level level, BlockPos pos) {
        p.connection.send(new ClientboundBlockUpdatePacket(level, pos));
        BlockEntity be = level.getBlockEntity(pos);
        if (be != null) {
            var pkt = be.getUpdatePacket();
            if (pkt != null) p.connection.send(pkt);
        }
    }

    public static void resyncInventory(ServerPlayer p) {
        p.containerMenu.sendAllDataToRemote();
        p.inventoryMenu.sendAllDataToRemote();
    }

    // ------------------------------------------------------------------ Beitreten / Verlassen

    public static void join(ServerPlayer p) {
        if (on(org.bukkit.event.player.PlayerJoinEvent.class)) call(new org.bukkit.event.player.PlayerJoinEvent(player(p)));
    }

    public static void quit(ServerPlayer p) {
        if (on(org.bukkit.event.player.PlayerQuitEvent.class)) call(new org.bukkit.event.player.PlayerQuitEvent(player(p)));
        Visibility.forget(p);
        LAST_INTERACT.remove(p);
    }

    // ------------------------------------------------------------------ Rechtsklick auf Block / in die Luft

    private record LastInteract(BlockPos pos, InteractionHand hand, net.minecraft.world.item.ItemStack item, boolean denyItem, int tick) {}

    private static final Map<ServerPlayer, LastInteract> LAST_INTERACT = new WeakHashMap<>();
    private static boolean denyBlock;
    private static boolean denyItem;

    private static PlayerInteractEvent interactBlock(ServerPlayer p, Level level, net.minecraft.world.item.ItemStack stack, InteractionHand hand, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        Vec3 rel = hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
        return call(new PlayerInteractEvent(player(p), Action.RIGHT_CLICK_BLOCK, ItemStack.mirror(stack), block(level, pos),
                BlockFace.of(hit.getDirection()), EquipmentSlot.of(hand), Vector.of(rel)));
    }

    /** Am Anfang von useItemOn (nach dem Zuschauer-Zweig). Rueckgabe != null bricht alles ab. */
    public static InteractionResult useItemOn(ServerPlayer p, Level level, net.minecraft.world.item.ItemStack stack, InteractionHand hand, BlockHitResult hit) {
        denyBlock = false;
        denyItem = false;
        if (!on(PlayerInteractEvent.class)) return null;
        PlayerInteractEvent e = interactBlock(p, level, stack, hand, hit);
        denyBlock = e.useInteractedBlock() == Event.Result.DENY;
        denyItem = e.useItemInHand() == Event.Result.DENY;
        LAST_INTERACT.put(p, new LastInteract(hit.getBlockPos().immutable(), hand, stack.copy(), denyItem, CraftServer.get().getCurrentTick()));
        if (denyBlock && denyItem) {
            resyncInventory(p);
            return InteractionResult.FAIL;
        }
        return null;
    }

    public static boolean denyBlockUse() { return denyBlock; }
    public static boolean denyItemUse() { return denyItem; }

    public static void useItemOnDone() {
        if (denyItem || denyBlock) {
            denyItem = false;
            denyBlock = false;
        }
    }

    /** Vor ItemStack.use in useItem. true = abbrechen. */
    public static boolean useItem(ServerPlayer p, Level level, net.minecraft.world.item.ItemStack stack, InteractionHand hand) {
        if (!on(PlayerInteractEvent.class)) return false;
        HitResult hr = p.pick(p.blockInteractionRange(), 1.0F, false);
        boolean cancelled;
        if (!(hr instanceof BlockHitResult bh) || hr.getType() != HitResult.Type.BLOCK) {
            PlayerInteractEvent e = call(new PlayerInteractEvent(player(p), Action.RIGHT_CLICK_AIR, ItemStack.mirror(stack), null, null, EquipmentSlot.of(hand), null));
            cancelled = e.useItemInHand() == Event.Result.DENY;
        } else {
            LastInteract last = LAST_INTERACT.remove(p);
            if (last != null && last.pos.equals(bh.getBlockPos()) && last.hand == hand
                    && net.minecraft.world.item.ItemStack.isSameItemSameComponents(last.item, stack)
                    && CraftServer.get().getCurrentTick() - last.tick <= 1) {
                cancelled = last.denyItem;
            } else {
                cancelled = interactBlock(p, level, stack, hand, bh).useItemInHand() == Event.Result.DENY;
            }
        }
        if (cancelled) resyncInventory(p);
        return cancelled;
    }

    // ------------------------------------------------------------------ Linksklick, Abbauen

    /** START_DESTROY_BLOCK. true = abbrechen. */
    public static boolean leftClickBlock(ServerPlayer p, ServerLevel level, BlockPos pos, Direction face) {
        if (on(PlayerInteractEvent.class)) {
            PlayerInteractEvent e = call(new PlayerInteractEvent(player(p), Action.LEFT_CLICK_BLOCK, ItemStack.mirror(p.getMainHandItem()),
                    block(level, pos), BlockFace.of(face), EquipmentSlot.HAND, null));
            if (e.useInteractedBlock() == Event.Result.DENY) {
                resyncBlock(p, level, pos);
                return true;
            }
        }
        return false;
    }

    public static boolean blockDamage(ServerPlayer p, ServerLevel level, BlockPos pos, float progress) {
        if (!on(BlockDamageEvent.class)) return false;
        BlockDamageEvent e = call(new BlockDamageEvent(player(p), block(level, pos), ItemStack.mirror(p.getMainHandItem()), progress >= 1.0F));
        if (e.isCancelled()) {
            resyncBlock(p, level, pos);
            return true;
        }
        return false;
    }

    public static void blockDamageAbort(ServerPlayer p, ServerLevel level, BlockPos pos) {
        if (on(BlockDamageAbortEvent.class)) call(new BlockDamageAbortEvent(player(p), block(level, pos), ItemStack.mirror(p.getMainHandItem())));
    }

    /** Laufender Abbau eines Spielers: steuert Drops und Erfahrung genau dieses Blocks. */
    private static BlockPos breakPos;
    private static ServerLevel breakLevel;
    private static boolean breakDrops = true;
    private static int breakExp = -1;

    /** Am Anfang von destroyBlock. true = abbrechen (destroyBlock gibt dann false zurueck). */
    public static boolean blockBreak(ServerPlayer p, ServerLevel level, BlockPos pos) {
        breakPos = null;
        if (!on(BlockBreakEvent.class)) return false;
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return false;
        if (!p.getMainHandItem().canDestroyBlock(state, level, pos, p)) return false;
        if (p.blockActionRestricted(level, pos, p.gameMode.getGameModeForPlayer())) return false;
        if (state.getBlock() instanceof net.minecraft.world.level.block.GameMasterBlock && !p.canUseGameMasterBlocks()) return false;
        BlockBreakEvent e = call(new BlockBreakEvent(block(level, pos), player(p)));
        if (e.isCancelled()) {
            resyncBlock(p, level, pos);
            return true;
        }
        if (!e.isDropItems() || e.expChanged()) {
            breakPos = pos.immutable();
            breakLevel = level;
            breakDrops = e.isDropItems();
            breakExp = e.expChanged() ? e.getExpToDrop() : -1;
        }
        return false;
    }

    public static void blockBreakDone() { breakPos = null; }

    public static boolean suppressDrop(Level level, BlockPos pos) {
        return breakPos != null && !breakDrops && level == breakLevel && breakPos.equals(pos);
    }

    public static int exp(ServerLevel level, BlockPos pos, int amount) {
        if (breakPos != null && breakExp >= 0 && level == breakLevel && breakPos.equals(pos)) return breakExp;
        return amount;
    }

    // ------------------------------------------------------------------ Setzen

    private static final class PlaceSnapshot {
        final ServerPlayer player;
        final ServerLevel level;
        final BlockPos pos;
        final BlockPos against;
        final InteractionHand hand;
        final net.minecraft.world.item.ItemStack item;
        final Map<BlockPos, BlockState> before = new LinkedHashMap<>();

        PlaceSnapshot(ServerPlayer player, ServerLevel level, BlockPlaceContext ctx) {
            this.player = player;
            this.level = level;
            this.pos = ctx.getClickedPos().immutable();
            this.against = ctx.replacingClickedOnBlock() ? pos : pos.relative(ctx.getClickedFace().getOpposite());
            this.hand = ctx.getHand();
            this.item = ctx.getItemInHand();
            before.put(pos, level.getBlockState(pos));
            for (Direction d : Direction.values()) before.put(pos.relative(d), level.getBlockState(pos.relative(d)));
        }
    }

    private static PlaceSnapshot place;

    public static void beforePlace(BlockPlaceContext ctx) {
        place = null;
        if (ctx.getPlayer() instanceof ServerPlayer sp && ctx.getLevel() instanceof ServerLevel sl && on(BlockPlaceEvent.class)) {
            place = new PlaceSnapshot(sp, sl, ctx);
        }
    }

    /** Vor ItemStack.consume in BlockItem.place: Block steht schon. true = rueckgaengig gemacht. */
    public static boolean afterPlace() {
        PlaceSnapshot s = place;
        place = null;
        if (s == null) return false;
        Block placed = block(s.level, s.pos);
        BlockState old = s.before.get(s.pos);
        BlockPlaceEvent e = call(new BlockPlaceEvent(placed, new CraftBlockState((CraftBlock) placed, old), block(s.level, s.against),
                ItemStack.mirror(s.item), player(s.player), true, EquipmentSlot.of(s.hand)));
        if (!e.isCancelled() && e.canBuild()) return false;
        net.minecraft.world.level.block.Block placedBlock = s.level.getBlockState(s.pos).getBlock();
        // Erst die anderen Teile desselben Blocks (Bett-Kopf, Tuer oben) still zuruecksetzen, dann die Stelle
        // selbst mit Nachbar-Updates: so trennen sich Zaeune/Glasscheiben wieder, und kein Teil faellt als Item heraus.
        for (var en : s.before.entrySet()) {
            if (en.getKey().equals(s.pos)) continue;
            BlockState now = s.level.getBlockState(en.getKey());
            if (now == en.getValue() || now.getBlock() != placedBlock) continue;
            s.level.setBlock(en.getKey(), en.getValue(), 2 | 16);
            resyncBlock(s.player, s.level, en.getKey());
        }
        if (s.level.getBlockState(s.pos) != old) {
            s.level.setBlock(s.pos, old, 3);
            for (Direction d : Direction.values()) resyncBlock(s.player, s.level, s.pos.relative(d));
        }
        resyncBlock(s.player, s.level, s.pos);
        resyncInventory(s.player);
        return true;
    }

    // ------------------------------------------------------------------ Schaden, Tod, Entfernen

    public static float damage(LivingEntity victim, DamageSource src, float amount) {
        if (!on(org.bukkit.event.entity.EntityDamageEvent.class)) return amount;
        var cause = org.bukkit.event.entity.EntityDamageEvent.DamageCause.CUSTOM;
        if (src.is(DamageTypes.FALL)) cause = org.bukkit.event.entity.EntityDamageEvent.DamageCause.FALL;
        else if (src.is(DamageTypes.HOT_FLOOR)) cause = org.bukkit.event.entity.EntityDamageEvent.DamageCause.HOT_FLOOR;
        else if (src.is(DamageTypes.LAVA)) cause = org.bukkit.event.entity.EntityDamageEvent.DamageCause.LAVA;
        else if (src.is(DamageTypes.IN_FIRE) || src.is(DamageTypes.ON_FIRE)) cause = org.bukkit.event.entity.EntityDamageEvent.DamageCause.FIRE;
        else if (src.is(DamageTypes.IN_WALL)) cause = org.bukkit.event.entity.EntityDamageEvent.DamageCause.SUFFOCATION;
        else if (src.is(DamageTypes.FELL_OUT_OF_WORLD)) cause = org.bukkit.event.entity.EntityDamageEvent.DamageCause.VOID;
        else if (src.is(DamageTypes.DROWN)) cause = org.bukkit.event.entity.EntityDamageEvent.DamageCause.DROWNING;
        else if (src.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) cause = org.bukkit.event.entity.EntityDamageEvent.DamageCause.EXPLOSION;
        else if (src.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE)) cause = org.bukkit.event.entity.EntityDamageEvent.DamageCause.PROJECTILE;
        else if (src.getEntity() != null) cause = org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_ATTACK;
        var e = call(new org.bukkit.event.entity.EntityDamageEvent(entity(victim), cause, amount));
        return e.isCancelled() ? Float.NaN : (float) e.getDamage();
    }

    /** Am Anfang von LivingEntity.die. true = Tod verhindert (Entity wird wiederbelebt). */
    public static boolean death(LivingEntity e) {
        if (e instanceof ServerPlayer || !on(org.bukkit.event.entity.EntityDeathEvent.class)) return false;
        var ev = call(new org.bukkit.event.entity.EntityDeathEvent((org.bukkit.entity.LivingEntity) entity(e), new ArrayList<>(), 0));
        if (!ev.isCancelled()) return false;
        e.setHealth((float) Math.max(1, ev.getReviveHealth()));
        return true;
    }

    private static Entity pluginRemoving;

    /** Entity#remove() aus dem Plugin: bei Paper Ursache PLUGIN, nicht DISCARD. */
    public static void pluginRemove(Entity e) {
        Entity prev = pluginRemoving;
        pluginRemoving = e;
        try {
            e.discard();
        } finally {
            pluginRemoving = prev;
        }
    }

    public static void removed(Entity e, Entity.RemovalReason reason) {
        if (!(e.level() instanceof ServerLevel) || !on(org.bukkit.event.entity.EntityRemoveEvent.class)) return;
        var cause = e == pluginRemoving ? org.bukkit.event.entity.EntityRemoveEvent.Cause.PLUGIN : switch (reason) {
            case KILLED -> org.bukkit.event.entity.EntityRemoveEvent.Cause.DEATH;
            case DISCARDED -> org.bukkit.event.entity.EntityRemoveEvent.Cause.DISCARD;
            case UNLOADED_TO_CHUNK -> org.bukkit.event.entity.EntityRemoveEvent.Cause.UNLOAD;
            case UNLOADED_WITH_PLAYER -> org.bukkit.event.entity.EntityRemoveEvent.Cause.PLAYER_QUIT;
            case CHANGED_DIMENSION -> org.bukkit.event.entity.EntityRemoveEvent.Cause.CHANGED_DIMENSION;
        };
        call(new org.bukkit.event.entity.EntityRemoveEvent(entity(e), cause));
    }

    public static void dismount(Entity rider, Entity vehicle) {
        if (vehicle != null && rider.level() instanceof ServerLevel && on(org.bukkit.event.entity.EntityDismountEvent.class)) {
            call(new org.bukkit.event.entity.EntityDismountEvent(entity(rider), entity(vehicle)));
        }
    }

    public static void spawn(Entity e) {
        if (!(e instanceof ServerPlayer) && on(org.bukkit.event.entity.EntitySpawnEvent.class)) {
            call(new org.bukkit.event.entity.EntitySpawnEvent(entity(e)));
        }
    }

    /** Wachs, Axt usw. true = abbrechen. */
    public static boolean changeBlock(Entity who, Level level, BlockPos pos, BlockState to) {
        if (!(level instanceof ServerLevel) || who == null || !on(org.bukkit.event.entity.EntityChangeBlockEvent.class)) return false;
        var e = call(new org.bukkit.event.entity.EntityChangeBlockEvent(entity(who), block(level, pos), CraftBlockData.of(to)));
        if (e.isCancelled() && who instanceof ServerPlayer sp) {
            resyncBlock(sp, level, pos);
            resyncInventory(sp);
        }
        return e.isCancelled();
    }

    // ------------------------------------------------------------------ Explosionen

    /** Liefert die Liste der zerstoerten Bloecke nach dem Event (gefiltert, oder leer bei Abbruch). */
    public static List<BlockPos> explode(ServerLevel level, Entity source, Vec3 center, float radius,
            net.minecraft.world.level.Explosion.BlockInteraction interaction, List<BlockPos> toBlow) {
        boolean decay = interaction == net.minecraft.world.level.Explosion.BlockInteraction.DESTROY_WITH_DECAY;
        // Gleiche Namen wie Paper (Windkugel = TRIGGER_BLOCK, mobGriefing aus = KEEP)
        org.bukkit.ExplosionResult result = switch (interaction) {
            case KEEP -> org.bukkit.ExplosionResult.KEEP;
            case DESTROY_WITH_DECAY -> org.bukkit.ExplosionResult.DESTROY_WITH_DECAY;
            case TRIGGER_BLOCK -> org.bukkit.ExplosionResult.TRIGGER_BLOCK;
            default -> org.bukkit.ExplosionResult.DESTROY;
        };
        boolean entityEv = source != null;
        if (entityEv ? !on(org.bukkit.event.entity.EntityExplodeEvent.class) : !on(org.bukkit.event.block.BlockExplodeEvent.class)) return toBlow;
        List<Block> blocks = new ArrayList<>(toBlow.size());
        for (BlockPos p : toBlow) blocks.add(block(level, p));
        float yield = decay ? 1.0F / Math.max(radius, 0.01F) : 1.0F;
        List<Block> after;
        boolean cancelled;
        if (entityEv) {
            var e = call(new org.bukkit.event.entity.EntityExplodeEvent(entity(source), new Location(CraftWorld.of(level), center.x, center.y, center.z), blocks, yield, result));
            after = e.blockList();
            cancelled = e.isCancelled();
        } else {
            var e = call(new org.bukkit.event.block.BlockExplodeEvent(block(level, BlockPos.containing(center)), blocks, yield, result));
            after = e.blockList();
            cancelled = e.isCancelled();
        }
        if (cancelled) return new ArrayList<>();
        List<BlockPos> out = new ArrayList<>(after.size());
        for (Block b : after) out.add(((CraftBlock) b).pos());
        return out;
    }

    /** Vor dem Ausgeben eines Items aus Werfer/Spender. true = abbrechen (Item bleibt liegen). */
    public static boolean dispense(net.minecraft.core.dispenser.BlockSource src, net.minecraft.world.item.ItemStack stack) {
        if (stack.isEmpty() || !on(org.bukkit.event.block.BlockDispenseEvent.class)) return false;
        return call(new org.bukkit.event.block.BlockDispenseEvent(block(src.level(), src.pos()), ItemStack.copyOf(stack.copyWithCount(1)))).isCancelled();
    }

    // ------------------------------------------------------------------ Physik, Kolben, Feuer

    private static boolean inPhysics;

    public static boolean physics(Level level, BlockPos pos, BlockState changed) {
        if (inPhysics || !(level instanceof ServerLevel) || !on(org.bukkit.event.block.BlockPhysicsEvent.class)) return false;
        inPhysics = true;
        try {
            var e = call(new org.bukkit.event.block.BlockPhysicsEvent(block(level, pos), () -> CraftBlockData.of(changed), null));
            return e.isCancelled();
        } finally {
            inPhysics = false;
        }
    }

    public static boolean piston(Level level, BlockPos pistonPos, Direction dir, boolean extending, List<BlockPos> toPush) {
        if (!(level instanceof ServerLevel)) return false;
        Class<? extends Event> type = extending ? org.bukkit.event.block.BlockPistonExtendEvent.class : org.bukkit.event.block.BlockPistonRetractEvent.class;
        if (!on(type)) return false;
        List<Block> blocks = new ArrayList<>();
        for (BlockPos p : toPush) blocks.add(block(level, p));
        BlockFace face = BlockFace.of(extending ? dir : dir.getOpposite());
        if (extending) return call(new org.bukkit.event.block.BlockPistonExtendEvent(block(level, pistonPos), blocks, face)).isCancelled();
        return call(new org.bukkit.event.block.BlockPistonRetractEvent(block(level, pistonPos), blocks, face)).isCancelled();
    }

    public static BlockPos firePos;

    public static boolean burn(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel) || !on(org.bukkit.event.block.BlockBurnEvent.class)) return false;
        return call(new org.bukkit.event.block.BlockBurnEvent(block(level, pos), firePos == null ? null : block(level, firePos))).isCancelled();
    }

    // ------------------------------------------------------------------ Laden von Chunks und Entities

    private static final List<Runnable> PENDING = new ArrayList<>();

    public static void chunkLoaded(net.minecraft.world.level.chunk.LevelChunk c) {
        if (!(c.getLevel() instanceof ServerLevel) || !on(org.bukkit.event.world.ChunkLoadEvent.class)) return;
        synchronized (PENDING) {
            PENDING.add(() -> {
                if (((ServerLevel) c.getLevel()).getChunkSource().getChunkNow(c.getPos().x(), c.getPos().z()) == c) call(new org.bukkit.event.world.ChunkLoadEvent(org.bukkit.craftbukkit.CraftChunk.of(c), false));
            });
        }
    }

    /** Zu Beginn jedes Ticks: gesammelte Chunk-Events ausliefern (nie mitten im Laden, sonst Deadlock). */
    public static void flushPending() {
        List<Runnable> l;
        synchronized (PENDING) {
            if (PENDING.isEmpty()) return;
            l = new ArrayList<>(PENDING);
            PENDING.clear();
        }
        for (Runnable r : l) {
            try {
                r.run();
            } catch (Throwable t) {
                BauHilfeMod.LOG.error("Error in Builder's Helper chunk load", t);
            }
        }
    }

    /** Auch fuer Chunks ohne Entities (wie Paper): nach einem Absturz fehlen dort evtl. Anzeigen, siehe respawnMissing. */
    public static void entitiesLoaded(ServerLevel level, List<?> list, long chunkKey) {
        if (!on(org.bukkit.event.world.EntitiesLoadEvent.class)) return;
        List<org.bukkit.entity.Entity> out = new ArrayList<>();
        for (Object o : list) {
            if (o instanceof Entity e && !e.isRemoved()) out.add(entity(e));
        }
        int x = net.minecraft.world.level.ChunkPos.getX(chunkKey), z = net.minecraft.world.level.ChunkPos.getZ(chunkKey);
        call(new org.bukkit.event.world.EntitiesLoadEvent(new org.bukkit.craftbukkit.CraftChunk(CraftWorld.of(level), x, z), out));
    }

    public static void chunkSent(ServerPlayer p, net.minecraft.world.level.chunk.LevelChunk c) {
        if (on(io.papermc.paper.event.packet.PlayerChunkLoadEvent.class)) {
            call(new io.papermc.paper.event.packet.PlayerChunkLoadEvent(player(p), org.bukkit.craftbukkit.CraftChunk.of(c)));
        }
    }

    // ------------------------------------------------------------------ Kleinere Spieler-Events

    public static boolean held(ServerPlayer p, int newSlot) {
        int old = p.getInventory().getSelectedSlot();
        if (old == newSlot || !on(org.bukkit.event.player.PlayerItemHeldEvent.class)) return false;
        boolean c = call(new org.bukkit.event.player.PlayerItemHeldEvent(player(p), old, newSlot)).isCancelled();
        if (c) p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket(old));
        return c;
    }

    public static boolean swap(ServerPlayer p) {
        if (!on(org.bukkit.event.player.PlayerSwapHandItemsEvent.class)) return false;
        boolean c = call(new org.bukkit.event.player.PlayerSwapHandItemsEvent(player(p), ItemStack.copyOf(p.getOffhandItem()), ItemStack.copyOf(p.getMainHandItem()))).isCancelled();
        if (c) resyncInventory(p);
        return c;
    }

    public static boolean interactEntity(ServerPlayer p, Entity target, InteractionHand hand, Vec3 at) {
        boolean cancelled = false;
        if (on(org.bukkit.event.player.PlayerInteractAtEntityEvent.class)) {
            cancelled = call(new org.bukkit.event.player.PlayerInteractAtEntityEvent(player(p), entity(target), Vector.of(at), EquipmentSlot.of(hand))).isCancelled();
        }
        if (!cancelled && on(org.bukkit.event.player.PlayerInteractEntityEvent.class)) {
            cancelled = call(new org.bukkit.event.player.PlayerInteractEntityEvent(player(p), entity(target), EquipmentSlot.of(hand))).isCancelled();
        }
        if (cancelled) {
            resyncInventory(p);
            var data = target.getEntityData().getNonDefaultValues();
            if (data != null) p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket(target.getId(), data));
        }
        return cancelled;
    }

    public static boolean attack(ServerPlayer p, Entity target) {
        if (!on(io.papermc.paper.event.player.PrePlayerAttackEntityEvent.class)) return false;
        return call(new io.papermc.paper.event.player.PrePlayerAttackEntityEvent(player(p), entity(target))).isCancelled();
    }

    public static boolean pickBlock(ServerPlayer p, BlockPos pos) {
        if (!on(io.papermc.paper.event.player.PlayerPickBlockEvent.class)) return false;
        return call(new io.papermc.paper.event.player.PlayerPickBlockEvent(player(p), block(p.level(), pos))).isCancelled();
    }

    public static boolean pickEntity(ServerPlayer p, Entity e) {
        if (e == null || !on(io.papermc.paper.event.player.PlayerPickEntityEvent.class)) return false;
        return call(new io.papermc.paper.event.player.PlayerPickEntityEvent(player(p), entity(e))).isCancelled();
    }

    public static void move(ServerPlayer p, double fx, double fy, double fz, float fyaw, float fpitch) {
        if (!on(org.bukkit.event.player.PlayerMoveEvent.class)) return;
        double dx = p.getX() - fx, dy = p.getY() - fy, dz = p.getZ() - fz;
        boolean moved = dx * dx + dy * dy + dz * dz > 1.0 / 256;
        boolean turned = Math.abs(p.getYRot() - fyaw) > 10F || Math.abs(p.getXRot() - fpitch) > 10F;
        if (!moved && !turned) return;
        CraftWorld w = CraftWorld.of(p.level());
        call(new org.bukkit.event.player.PlayerMoveEvent(player(p), new Location(w, fx, fy, fz, fyaw, fpitch),
                new Location(w, p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot())));
    }

    public static void packStatus(ServerPlayer p, java.util.UUID id, String action) {
        if (!on(org.bukkit.event.player.PlayerResourcePackStatusEvent.class)) return;
        org.bukkit.event.player.PlayerResourcePackStatusEvent.Status st;
        try {
            st = org.bukkit.event.player.PlayerResourcePackStatusEvent.Status.valueOf(action);
        } catch (IllegalArgumentException ex) {
            return;
        }
        call(new org.bukkit.event.player.PlayerResourcePackStatusEvent(player(p), id, st));
    }

    private static ServerPlayer lastPurchaser;
    private static int lastPurchaseTick = -1;
    private static boolean lastPurchaseCancelled;

    public static boolean purchase(ServerPlayer p) {
        if (!on(io.papermc.paper.event.player.PlayerPurchaseEvent.class)) return false;
        int tick = CraftServer.get().getCurrentTick();
        if (p == lastPurchaser && tick == lastPurchaseTick) return lastPurchaseCancelled;
        lastPurchaser = p;
        lastPurchaseTick = tick;
        lastPurchaseCancelled = call(new io.papermc.paper.event.player.PlayerPurchaseEvent(player(p))).isCancelled();
        if (lastPurchaseCancelled) resyncInventory(p);
        return lastPurchaseCancelled;
    }

    // ------------------------------------------------------------------ Werkbank, Crafter, Ofen

    public static net.minecraft.world.item.ItemStack prepareCraft(net.minecraft.world.inventory.CraftingContainer grid,
            net.minecraft.world.inventory.ResultContainer result, net.minecraft.world.item.crafting.RecipeHolder<?> recipe,
            net.minecraft.world.item.ItemStack vanilla) {
        if (!on(org.bukkit.event.inventory.PrepareItemCraftEvent.class)) return vanilla;
        result.setItem(0, vanilla);
        var r = org.bukkit.craftbukkit.CraftRecipes.wrapAny(recipe, null);
        var inv = new org.bukkit.craftbukkit.inventory.CraftCraftingInventory(grid, result, r);
        call(new org.bukkit.event.inventory.PrepareItemCraftEvent(inv, r, false));
        return result.getItem(0);
    }

    public static boolean crafter(ServerLevel level, BlockPos pos, net.minecraft.world.item.crafting.RecipeHolder<?> recipe, net.minecraft.world.item.ItemStack result) {
        if (!on(org.bukkit.event.block.CrafterCraftEvent.class)) return false;
        var r = org.bukkit.craftbukkit.CraftRecipes.wrapAny(recipe, null);
        if (!(r instanceof org.bukkit.inventory.CraftingRecipe cr)) return false;
        return call(new org.bukkit.event.block.CrafterCraftEvent(block(level, pos), cr, ItemStack.mirror(result))).isCancelled();
    }

    public static int burnTime(ServerLevel level, BlockPos pos, net.minecraft.world.item.ItemStack fuel, int time) {
        if (time <= 0 || !on(org.bukkit.event.inventory.FurnaceBurnEvent.class)) return time;
        var e = call(new org.bukkit.event.inventory.FurnaceBurnEvent(block(level, pos), ItemStack.mirror(fuel), time));
        return e.isCancelled() ? 0 : e.getBurnTime();
    }

    public static boolean cook(ServerLevel level, BlockPos pos, net.minecraft.world.item.ItemStack source, net.minecraft.world.item.ItemStack result) {
        if (!on(org.bukkit.event.block.BlockCookEvent.class)) return false;
        return call(new org.bukkit.event.block.BlockCookEvent(block(level, pos), ItemStack.copyOf(source), ItemStack.copyOf(result))).isCancelled();
    }

    /** Klick auf das Ergebnis des Steinschneiders. true = abbrechen. */
    public static boolean stonecutter(ServerPlayer p, net.minecraft.world.inventory.StonecutterMenu menu) {
        if (!on(org.bukkit.event.inventory.InventoryClickEvent.class)) return false;
        var inv = new org.bukkit.craftbukkit.inventory.CraftStonecutterInventory(menu.container);
        boolean c = call(new org.bukkit.event.inventory.InventoryClickEvent(inv, net.minecraft.world.inventory.StonecutterMenu.RESULT_SLOT)).isCancelled();
        if (c) resyncInventory(p);
        return c;
    }

    /** Trichter fuellt einen Komposter. false = Item geht verloren, ohne den Stand zu erhoehen. */
    public static boolean compost(ServerLevel level, BlockPos pos, net.minecraft.world.item.ItemStack item) {
        if (!on(io.papermc.paper.event.block.CompostItemEvent.class)) return true;
        return call(new io.papermc.paper.event.block.CompostItemEvent(block(level, pos), ItemStack.copyOf(item), true)).willRaiseLevel();
    }
}
