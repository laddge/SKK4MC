package dev.skk4mc;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod(Skk4mcMod.MODID)
public final class Skk4mcMod {
    public static final String MODID = "skk4mc";

    public Skk4mcMod() {
        if (FMLEnvironment.dist.isClient()) Skk4mcClient.init();
    }
}
