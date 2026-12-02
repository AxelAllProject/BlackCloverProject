package com.blackclover.mod.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** Reglages d'affichage locaux (fichier config/blackclover-client.toml). Rien n'est envoye au serveur. */
public final class BCClientConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue YAMI_APPEARANCE;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("appearance");
        YAMI_APPEARANCE = b.comment("Affiche le modele de Yami a la place du skin des joueurs de la magie des tenebres")
                .define("yamiModel", true);
        b.pop();
        SPEC = b.build();
    }

    private BCClientConfig() {}
}
