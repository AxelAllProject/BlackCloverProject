package com.blackclover.mod.rpg;

final class ResourceIds {
    private ResourceIds() {}

    static boolean isSimple(String id) {
        return id.length() <= 80 && id.matches("[a-z0-9_]+");
    }
}
