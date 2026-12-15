package com.smartspawner;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public enum MobType {
    ZOMBIE("zombie", "Zombie"),
    SPIDER("spider", "Spider"),
    SKELETON("skeleton", "Skeleton"),
    CREEPER("creeper", "Creeper"),
    BLAZE("blaze", "Blaze"),
    ENDERMAN("enderman", "Enderman"),
    IRON_GOLEM("iron_golem", "Iron Golem");

    public final String id;
    public final String displayName;

    MobType(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public static MobType byId(String id) {
        if (id == null) {
            return null;
        }
        String s = id.toLowerCase(Locale.ROOT);
        if (s.startsWith("minecraft:")) {
            s = s.substring("minecraft:".length());
        }
        for (MobType m : values()) {
            if (m.id.equals(s)) {
                return m;
            }
        }
        return null;
    }

    public static List<String> ids() {
        List<String> out = new ArrayList<>();
        for (MobType m : values()) {
            out.add(m.id);
        }
        return out;
    }
}
