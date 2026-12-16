package com.blackclover.mod.magic;

import com.blackclover.mod.magic.element.Element;
import com.blackclover.mod.magic.element.ElementMagic;
import com.blackclover.mod.magic.time.TimeMagic;
import com.blackclover.mod.magic.sword.SwordMagic;
import com.blackclover.mod.magic.light.LightMagic;
import com.blackclover.mod.magic.named.NamedMagic;
import com.blackclover.mod.magic.dark.YamiMagic;
import com.blackclover.mod.magic.gravity.GravityMagic;
import com.blackclover.mod.magic.shadow.ShadowMagic;
import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Registre des attributs magiques. Pour ajouter un personnage : creer un MagicAttribute et l'enregistrer ici. */
public final class MagicAttributes {
    private static final Map<ResourceLocation, MagicAttribute> REGISTRY = new LinkedHashMap<>();

    public static final MagicAttribute TIME = register(new TimeMagic());
    public static final MagicAttribute SWORD = register(new SwordMagic());
    public static final MagicAttribute LIGHT = register(new LightMagic());
    public static final MagicAttribute DARK = register(new YamiMagic());
    public static final MagicAttribute GRAVITY = register(new GravityMagic());
    public static final MagicAttribute SHADOW = register(new ShadowMagic());

    /** Magies des PNJ nommes non jouables, reservees a eux. */
    public static final MagicAttribute CHAIN = register(NamedMagic.chain());
    public static final MagicAttribute ICE = register(NamedMagic.ice());
    public static final MagicAttribute SMOKE = register(NamedMagic.smoke());
    public static final MagicAttribute CRYSTAL = register(NamedMagic.crystal());
    /** Lot D, l'attaque de la capitale (docs/gameplay/ATTAQUE_CAPITALE.md). */
    public static final MagicAttribute WRAITH = register(NamedMagic.wraith());
    public static final MagicAttribute SPACE = register(NamedMagic.space());
    public static final MagicAttribute GEL = register(NamedMagic.gel());
    public static final MagicAttribute ASH = register(NamedMagic.ash());
    public static final MagicAttribute CORPSE = register(NamedMagic.corpse());

    /** Magies des mages sans nom : une par element, reservees aux PNJ. */
    private static final Map<Element, ElementMagic> ELEMENTS = new EnumMap<>(Element.class);

    static {
        for (Element element : Element.values()) ELEMENTS.put(element, register(new ElementMagic(element)));
    }

    private MagicAttributes() {}

    public static ElementMagic of(Element element) { return ELEMENTS.get(element); }

    public static <T extends MagicAttribute> T register(T attribute) {
        if (REGISTRY.put(attribute.id(), attribute) != null) {
            throw new IllegalStateException("Attribut magique en double : " + attribute.id());
        }
        return attribute;
    }

    public static MagicAttribute get(ResourceLocation id) {
        return id == null ? null : REGISTRY.get(id);
    }

    public static Collection<MagicAttribute> all() {
        return Collections.unmodifiableCollection(REGISTRY.values());
    }

    /** Force le chargement de la classe (et donc l'enregistrement des attributs). */
    public static void init() {}
}
