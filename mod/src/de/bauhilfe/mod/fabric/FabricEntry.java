package de.bauhilfe.mod.fabric;

import de.bauhilfe.mod.BauHilfeMod;
import net.fabricmc.api.ModInitializer;

public final class FabricEntry implements ModInitializer {
    @Override
    public void onInitialize() {
        BauHilfeMod.init("Fabric");
    }
}
