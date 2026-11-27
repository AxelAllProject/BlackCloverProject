package com.blackclover.mod.magic;

import com.blackclover.mod.data.ManaData;

/** Informations passees a un sort au moment du lancement. charge va de 0 (pas charge) a 1 (charge max). */
public record SpellContext(ManaData data, float charge, int level) {}
