package com.blackclover.mod.rpg;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.MagicAttributes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Character identity references a playable MagicAttribute. Several characters can share a magic kit. */
public final class RpgCharacters {
    public record Character(ResourceLocation id, MagicAttribute magic, Component name) {}

    private static final Map<ResourceLocation, Character> REGISTERED = new LinkedHashMap<>();
    public static final Character JULIUS = register("julius_novachrono", MagicAttributes.TIME);
    public static final Character PATRY = register("patry", MagicAttributes.LIGHT);
    public static final Character YAMI = register("yami_sukehiro", MagicAttributes.DARK);
    public static final Character LUCIFERO = register("lucifero", MagicAttributes.GRAVITY);
    public static final Character NACHT = register("nacht_faust", MagicAttributes.SHADOW);

    private RpgCharacters() {}

    public static Character register(String id, MagicAttribute magic) {
        ResourceLocation key = ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, id);
        Character value = new Character(key, magic, Component.translatableWithFallback("rpg.blackclover.character." + id, id));
        if (REGISTERED.putIfAbsent(key, value) != null) throw new IllegalStateException("Duplicate RPG character " + key);
        return value;
    }

    /** Personnages proposes a la creation. Une magie reservee aux PNJ ({@link MagicAttribute#offeredToPlayers}) n'y est pas. */
    public static List<Character> all() {
        Map<ResourceLocation, Character> options = new LinkedHashMap<>(REGISTERED);
        for (MagicAttribute magic : MagicAttributes.all()) {
            boolean represented = REGISTERED.values().stream().anyMatch(character -> character.magic() == magic);
            if (!represented && magic.offeredToPlayers()) options.putIfAbsent(magic.id(), new Character(magic.id(), magic, magic.displayName()));
        }
        return List.copyOf(options.values());
    }

    /**
     * Fiche PNJ du personnage canonique (meme identifiant que le personnage), ou null. Le joueur qui a obtenu tous
     * les exploits atteint son grade et ses statistiques : Lucifero devient Demon supreme (docs/gameplay/RPG.md).
     */
    public static RpgNpcDefinition canon(ResourceLocation id) {
        if (id == null || !id.getNamespace().equals(BlackClover.MODID)) return null;
        for (RpgNpcDefinition definition : RpgNpcDefinition.values()) if (definition.id().equals(id.getPath())) return definition;
        return null;
    }

    public static Character get(ResourceLocation id) {
        if (id == null) return null;
        for (Character character : all()) if (character.id().equals(id)) return character;
        // Anciennes sauvegardes liees a une magie qui n'est plus proposee : leur nom se lit encore.
        MagicAttribute legacy = MagicAttributes.get(id);
        return legacy == null ? null : new Character(id, legacy, legacy.displayName());
    }
}
