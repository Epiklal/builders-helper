package org.bukkit.craftbukkit;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.UnsafeValues;
import org.bukkit.World;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;

/** Der Bukkit-Server der Shim: Events, Zeitplaner, Rezepte, Rechte, Welten und Spieler. */
public final class CraftServer implements Server {
    private static CraftServer instance;

    private final MinecraftServer server;
    private final PluginManagerImpl plugins = new PluginManagerImpl();
    private final SchedulerImpl scheduler = new SchedulerImpl();
    final CraftRecipes recipes;
    private int currentTick;

    private CraftServer(MinecraftServer server) {
        this.server = server;
        this.recipes = new CraftRecipes(server);
    }

    public static CraftServer start(MinecraftServer server) {
        instance = new CraftServer(server);
        return instance;
    }

    public static CraftServer get() {
        if (instance == null) throw new IllegalStateException("Builder's Helper server not started yet");
        return instance;
    }

    public static CraftServer getOrNull() { return instance; }

    public static void stop() { instance = null; }

    public MinecraftServer handle() { return server; }
    public CraftRecipes recipes() { return recipes; }

    // ------------------------------------------------------------------ Server

    @Override public String getMinecraftVersion() { return server.getServerVersion(); }
    @Override public String getName() { return de.bauhilfe.mod.BauHilfeMod.loader; }

    @Override public Collection<? extends Player> getOnlinePlayers() {
        List<Player> out = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) out.add((Player) CraftEntity.of(p));
        return out;
    }

    public Player getPlayer(UUID id) {
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        return p == null ? null : (Player) CraftEntity.of(p);
    }

    @Override public Player getPlayerExact(String name) {
        ServerPlayer p = server.getPlayerList().getPlayerByName(name);
        return p == null ? null : (Player) CraftEntity.of(p);
    }

    public Entity getEntity(UUID id) {
        for (ServerLevel l : server.getAllLevels()) {
            net.minecraft.world.entity.Entity e = l.getEntity(id);
            if (e != null) return CraftEntity.of(e);
        }
        return null;
    }

    public World getWorld(UUID id) {
        for (World w : getWorlds()) if (w.getUID().equals(id)) return w;
        return null;
    }

    @Override public List<World> getWorlds() {
        List<World> out = new ArrayList<>();
        for (ServerLevel l : server.getAllLevels()) out.add(CraftWorld.of(l));
        return out;
    }

    @Override public PluginManager getPluginManager() { return plugins; }
    @Override public BukkitScheduler getScheduler() { return scheduler; }
    public int getCurrentTick() { return currentTick; }

    public UnsafeValues getUnsafe() { return CraftUnsafe.INSTANCE; }

    public Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment(ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key) {
        return server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(key).orElse(null);
    }

    // ------------------------------------------------------------------ Rechte

    /** default true fuer bauhilfe.use, sonst Operator (Stufe 2). Andere Mods koennen per BauHilfeMod.permissions eingreifen. */
    public boolean hasPermission(ServerPlayer p, String permission) {
        Boolean r = de.bauhilfe.mod.BauHilfeMod.checkPermission(p, permission);
        if (r != null) return r;
        if (permission.equals("buildershelper.use")) return true;
        return de.bauhilfe.mod.BauHilfeMod.isOperator(p);
    }

    // ------------------------------------------------------------------ Rezepte

    public boolean addRecipe(Recipe r) { return recipes.add(r); }
    public boolean removeRecipe(NamespacedKey key) { return recipes.remove(key); }

    @Override public Recipe getCraftingRecipe(ItemStack[] matrix, World world) {
        recipes.flush();
        NonNullList<net.minecraft.world.item.ItemStack> items = NonNullList.withSize(9, net.minecraft.world.item.ItemStack.EMPTY);
        for (int i = 0; i < Math.min(9, matrix.length); i++) {
            if (matrix[i] != null) items.set(i, matrix[i].handle().copy());
        }
        CraftingInput in = CraftingInput.of(3, 3, items);
        ServerLevel level = ((CraftWorld) world).getHandle();
        Optional<RecipeHolder<net.minecraft.world.item.crafting.CraftingRecipe>> h =
                server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, in, level);
        return h.map(holder -> CraftRecipes.wrap(holder, in)).orElse(null);
    }

    public int awardRecipes(ServerPlayer p, Collection<NamespacedKey> keys) {
        recipes.flush();
        List<RecipeHolder<?>> list = new ArrayList<>();
        for (NamespacedKey k : keys) {
            server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, k.toIdentifier())).ifPresent(list::add);
        }
        return list.isEmpty() ? 0 : p.awardRecipes(list);
    }

    // ------------------------------------------------------------------ Tick

    public void tick() {
        currentTick++;
        recipes.flush();
        scheduler.tick(currentTick);
    }

    public void shutdown() {
        scheduler.shutdown();
        CraftWorld.saveAll();
    }

    // ------------------------------------------------------------------ PluginManager

    static final class Handler {
        final Object listener;
        final MethodHandle mh;
        final EventPriority priority;
        final boolean ignoreCancelled;
        final String where;

        Handler(Object listener, MethodHandle mh, EventPriority priority, boolean ignoreCancelled, String where) {
            this.listener = listener;
            this.mh = mh;
            this.priority = priority;
            this.ignoreCancelled = ignoreCancelled;
            this.where = where;
        }
    }

    final class PluginManagerImpl implements PluginManager {
        private final Map<Class<?>, List<Handler>> handlers = new ConcurrentHashMap<>();

        @Override public void registerEvents(Listener listener, Plugin plugin) {
            MethodHandles.Lookup lookup = MethodHandles.lookup();
            for (Class<?> c = listener.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                for (Method m : c.getDeclaredMethods()) {
                    EventHandler eh = m.getAnnotation(EventHandler.class);
                    if (eh == null || m.getParameterCount() != 1 || !Event.class.isAssignableFrom(m.getParameterTypes()[0])) continue;
                    try {
                        m.setAccessible(true);
                        MethodHandle mh = lookup.unreflect(m).bindTo(listener);
                        Handler h = new Handler(listener, mh, eh.priority(), eh.ignoreCancelled(), c.getSimpleName() + "." + m.getName());
                        List<Handler> l = new ArrayList<>(handlers.getOrDefault(m.getParameterTypes()[0], List.of()));
                        l.add(h);
                        l.sort(Comparator.comparingInt(x -> x.priority.ordinal()));
                        handlers.put(m.getParameterTypes()[0], List.copyOf(l));
                    } catch (IllegalAccessException ex) {
                        de.bauhilfe.mod.BauHilfeMod.LOG.error("Cannot register {}", m, ex);
                    }
                }
            }
        }

        public boolean hasListeners(Class<? extends Event> type) { return handlers.containsKey(type); }

        @Override public void callEvent(Event event) {
            List<Handler> l = handlers.get(event.getClass());
            if (l == null) return;
            for (Handler h : l) {
                if (h.ignoreCancelled && event instanceof Cancellable c && c.isCancelled()) continue;
                try {
                    h.mh.invoke(event);
                } catch (Throwable t) {
                    de.bauhilfe.mod.BauHilfeMod.LOG.error("Error in Builder's Helper listener {} for {}", h.where, event.getEventName(), t);
                }
                if (TRACE) de.bauhilfe.mod.BauHilfeMod.LOG.info("trace {} -> {} cancelled={}{}", event.getEventName(), h.where,
                        event instanceof Cancellable c && c.isCancelled(), where(event));
            }
        }

        private static String where(Event event) {
            try {
                Object b = event instanceof org.bukkit.event.player.PlayerInteractEvent pe ? pe.getClickedBlock()
                        : event.getClass().getMethod("getBlock").invoke(event);
                if (!(b instanceof org.bukkit.block.Block bl)) return "";
                return " at " + bl.getX() + "," + bl.getY() + "," + bl.getZ() + " " + bl.getType()
                        + (event instanceof org.bukkit.event.player.PlayerInteractEvent pe ? " " + pe.getAction() : "");
            } catch (ReflectiveOperationException ex) {
                return "";
            }
        }

        private static final boolean TRACE = Boolean.getBoolean("bauhilfe.trace");

        @Override public boolean isPluginEnabled(String name) {
            return (name.equalsIgnoreCase("BuildersHelper") || name.equalsIgnoreCase("BauHilfe")) && de.bauhilfe.mod.BauHilfeMod.pluginEnabled();
        }

        @Override public void disablePlugin(Plugin plugin) { de.bauhilfe.mod.BauHilfeMod.disable(); }
    }

    public boolean hasListeners(Class<? extends Event> type) { return plugins.hasListeners(type); }

    // ------------------------------------------------------------------ Scheduler

    static final class Task implements BukkitTask, Comparable<Task> {
        private static final AtomicInteger IDS = new AtomicInteger(1);
        final int id = IDS.getAndIncrement();
        final Consumer<BukkitTask> body;
        long nextRun;
        final long period;
        volatile boolean cancelled;

        Task(Consumer<BukkitTask> body, long nextRun, long period) {
            this.body = body;
            this.nextRun = nextRun;
            this.period = period;
        }

        @Override public int getTaskId() { return id; }
        @Override public boolean isCancelled() { return cancelled; }
        @Override public void cancel() { cancelled = true; }
        @Override public int compareTo(Task o) { return nextRun != o.nextRun ? Long.compare(nextRun, o.nextRun) : Integer.compare(id, o.id); }
    }

    final class SchedulerImpl implements BukkitScheduler {
        private final ConcurrentLinkedQueue<Task> incoming = new ConcurrentLinkedQueue<>();
        private final java.util.PriorityQueue<Task> queue = new java.util.PriorityQueue<>();
        // Begrenzt: beim Erkunden kommt fuer jeden neuen Chunk eine Aufgabe (Woll-Suche), sonst entstehen hunderte Threads.
        private final ExecutorService async = asyncPool();

        private static ExecutorService asyncPool() {
            int n = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2));
            java.util.concurrent.ThreadPoolExecutor ex = new java.util.concurrent.ThreadPoolExecutor(n, n, 30, java.util.concurrent.TimeUnit.SECONDS,
                    new java.util.concurrent.LinkedBlockingQueue<>(), r -> {
                        Thread t = new Thread(r, "BuildersHelper-async");
                        t.setDaemon(true);
                        return t;
                    });
            ex.allowCoreThreadTimeOut(true);
            return ex;
        }

        private Task schedule(Consumer<BukkitTask> body, long delay, long period) {
            Task t = new Task(body, currentTick + Math.max(1, delay), period);
            incoming.add(t);
            return t;
        }

        @Override public BukkitTask runTask(Plugin p, Runnable r) { return schedule(t -> r.run(), 1, -1); }
        @Override public BukkitTask runTaskLater(Plugin p, Runnable r, long delay) { return schedule(t -> r.run(), delay, -1); }
        @Override public BukkitTask runTaskTimer(Plugin p, Runnable r, long delay, long period) { return schedule(t -> r.run(), delay, Math.max(1, period)); }

        @Override @SuppressWarnings("unchecked")
        public void runTaskTimer(Plugin p, Consumer<? super BukkitTask> c, long delay, long period) {
            schedule((Consumer<BukkitTask>) c, delay, Math.max(1, period));
        }

        @Override public BukkitTask runTaskAsynchronously(Plugin p, Runnable r) {
            Task t = new Task(x -> r.run(), 0, -1);
            async.execute(() -> {
                if (!t.cancelled) {
                    try { r.run(); } catch (Throwable ex) { de.bauhilfe.mod.BauHilfeMod.LOG.error("Error in async Builder's Helper task", ex); }
                }
            });
            return t;
        }

        void tick(long now) {
            Task n;
            while ((n = incoming.poll()) != null) queue.add(n);
            while (!queue.isEmpty() && queue.peek().nextRun <= now) {
                Task t = queue.poll();
                if (t.cancelled) continue;
                try {
                    t.body.accept(t);
                } catch (Throwable ex) {
                    de.bauhilfe.mod.BauHilfeMod.LOG.error("Error in Builder's Helper task", ex);
                }
                if (t.period > 0 && !t.cancelled) {
                    t.nextRun = now + t.period;
                    queue.add(t);
                }
            }
        }

        void shutdown() {
            queue.clear();
            incoming.clear();
            async.shutdownNow();
        }
    }
}
