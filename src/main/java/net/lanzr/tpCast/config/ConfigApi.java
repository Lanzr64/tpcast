package net.lanzr.tpCast.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.ArrayList;
import java.util.List;

public final class ConfigApi {
    static final List<ConfigEntry<?, ?>> ENTRIES = new ArrayList<>();

    private ConfigApi() {
    }

    public static class ConfigEntry<T extends ModConfigSpec.ConfigValue<P>, P> {
        private final T configValue;
        // Player events may still read configuration after NeoForge unloads it.
        private volatile P value;

        public ConfigEntry(T configValue) {
            this.configValue = configValue;
            this.value = configValue.getDefault();
            ENTRIES.add(this);
        }

        void refresh() {
            value = configValue.get();
        }

        public P get() {
            return value;
        }
    }
}
