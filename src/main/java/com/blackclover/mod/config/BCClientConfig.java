package com.blackclover.mod.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** Reglages d'affichage locaux (fichier config/blackclover-client.toml). Rien n'est envoye au serveur. */
public final class BCClientConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue YAMI_APPEARANCE;
    public static final ForgeConfigSpec.BooleanValue LUCIFERO_APPEARANCE;
    public static final ForgeConfigSpec.BooleanValue PATRY_APPEARANCE;
    public static final ForgeConfigSpec.BooleanValue NACHT_APPEARANCE;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("appearance");
        YAMI_APPEARANCE = b.comment("Affiche le modele de Yami a la place du skin des joueurs de la magie des tenebres")
                .define("yamiModel", true);
        LUCIFERO_APPEARANCE = b.comment("Affiche le modele de Lucifero a la place du skin des joueurs de la magie de gravite")
                .define("luciferoModel", true);
        PATRY_APPEARANCE = b.comment("Affiche le modele de Patry a la place du skin des joueurs de la magie de lumiere")
                .define("patryModel", true);
        NACHT_APPEARANCE = b.comment("Affiche le modele de Nacht a la place du skin des joueurs de la magie d'ombre (ses formes restent visibles)")
                .define("nachtModel", true);
        b.pop();
        SPEC = b.build();
    }

    private BCClientConfig() {}
}
