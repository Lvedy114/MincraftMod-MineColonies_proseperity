package io.github.lvedy114.minecolonies.prosperity.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class ProsperityConfig {
    public static final int MAX_LEVEL = 5;
    public static final ModConfigSpec SERVER;
    public static final ModConfigSpec.IntValue ROOM_LIMIT, PREVIEW_GAP;
    private static final ModConfigSpec.IntValue[] RADII = new ModConfigSpec.IntValue[MAX_LEVEL];
    private static final ModConfigSpec.IntValue[] BEDS = new ModConfigSpec.IntValue[MAX_LEVEL];

    static {
        var server = new ModConfigSpec.Builder();
        PREVIEW_GAP = server.comment("Show other facilities when the maximum boxes have at most this many empty blocks between them on each axis.")
                .defineInRange("facilities.previewGap", 2, 0, 32);
        server.push("housing");
        ROOM_LIMIT = server.comment("Maximum interior cells per enclosure search. Larger rooms are unverified.")
                .defineInRange("roomSearchLimit", 16384, 125, 65536);
        for (int i = 0; i < MAX_LEVEL; i++) {
            server.push("level" + (i + 1));
            RADII[i] = server.comment("Radius on each axis. Maximum side length = 2 * radius + 1.")
                    .defineInRange("radius", 2 + i * 2, 1, 32);
            BEDS[i] = server.defineInRange("bedLimit", i + 1, 1, 1024);
            server.pop();
        }
        server.pop();
        SERVER = server.build();
    }

    public static int radius(int level) { return RADII[Math.clamp(level, 1, MAX_LEVEL) - 1].get(); }
    public static int beds(int level) { return BEDS[Math.clamp(level, 1, MAX_LEVEL) - 1].get(); }
    private ProsperityConfig() {}
}
