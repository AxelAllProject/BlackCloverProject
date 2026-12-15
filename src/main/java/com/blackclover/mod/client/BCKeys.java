package com.blackclover.mod.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

public final class BCKeys {
    public static final String CATEGORY = "key.categories.blackclover";

    /** Maintenir pour charger, relacher pour lancer. */
    public static final KeyMapping CAST = new KeyMapping("key.blackclover.cast",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY);
    public static final KeyMapping NEXT = new KeyMapping("key.blackclover.next",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY);
    public static final KeyMapping PREVIOUS = new KeyMapping("key.blackclover.previous",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);

    public static final KeyMapping COMBAT_STYLE = new KeyMapping("key.blackclover.combat_style",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, CATEGORY);

    public static final KeyMapping RPG = new KeyMapping("key.blackclover.rpg",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, CATEGORY);

    public static final KeyMapping DASH = new KeyMapping("key.blackclover.dash",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY);

    public static final KeyMapping TECHNIQUE = new KeyMapping("key.blackclover.technique",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, CATEGORY);
    /** Affiche ou masque l'aura de tenebres de Yami (rendu local, aucun effet sur le jeu). */
    public static final KeyMapping DARK_AURA = new KeyMapping("key.blackclover.dark_aura",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, CATEGORY);
    /** Garde d'esquive : tenue tant que la touche est enfoncee. */
    public static final KeyMapping GUARD = new KeyMapping("key.blackclover.guard",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, CATEGORY);
    /** Projection. Touche physique a gauche de X : W sur AZERTY, Z sur QWERTY. */
    public static final KeyMapping PROJECTION = new KeyMapping("key.blackclover.projection",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, CATEGORY);

    /** Ouvre ou referme la Zone de mana. Meme touche physique sur AZERTY et QWERTY. */
    public static final KeyMapping MANA_ZONE = new KeyMapping("key.blackclover.mana_zone",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, CATEGORY);

    /** Prend ou quitte la forme du personnage ; accroupi, sa seconde forme. */
    public static final KeyMapping FORM = new KeyMapping("key.blackclover.form",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, CATEGORY);

    private BCKeys() {}
}
