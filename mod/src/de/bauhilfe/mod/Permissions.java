package de.bauhilfe.mod;

import java.lang.reflect.Method;
import net.minecraft.server.level.ServerPlayer;

/**
 * Rechte: LuckPerms und andere ueber die "fabric-permissions-api" (Fabric) bzw. die
 * Permission-API von NeoForge/Forge sind optional und werden per Reflection gesucht.
 * Ohne Rechte-Mod: bauhilfe.use fuer alle, alles andere fuer Operatoren.
 */
final class Permissions {
    private static Method fabricCheck;
    private static boolean searched;

    private Permissions() {}

    static boolean isOperator(ServerPlayer p) {
        return p.level().getServer().getPlayerList().isOp(p.nameAndId());
    }

    static Boolean check(ServerPlayer p, String permission) {
        if (!searched) {
            searched = true;
            try {
                Class<?> c = Class.forName("me.lucko.fabric.api.permissions.v0.Permissions");
                fabricCheck = c.getMethod("check", net.minecraft.world.entity.Entity.class, String.class, boolean.class);
            } catch (Throwable ignored) {
                fabricCheck = null;
            }
        }
        if (fabricCheck != null) {
            try {
                boolean def = permission.equals("buildershelper.use") || isOperator(p);
                return (Boolean) fabricCheck.invoke(null, p, permission, def);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }
}
