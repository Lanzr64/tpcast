package net.lanzr.tpCast;

import net.lanzr.tpCast.config.Config;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

@Mod(tpCast.MODID)
public class tpCast {
    public static final String MODID = "tpcast";

    public tpCast(ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC, "tpcast-server.toml");
    }
}
