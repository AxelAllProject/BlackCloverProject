#!/usr/bin/env python3
"""Recible les coups de poing du style Iron Lotus de Battle Arts (Forixaim) sur le modele du joueur.

Pendant mains nues de battle_arts_to_bedrock.py, dont il reprend la conversion (convert) : memes os, meme
format cuit (pliage bendy-lib compris), sans piste d'arme. Iron Lotus est le seul style a mains nues de
Battle Arts. Pour l'instant, poings seuls (demande du 8 decembre 2026) : ni coup de pied (auto3), ni plongeon
accroupi (axe_dive), ni bond (dash_attack, qui finit jambes tendues comme un coup de pied saute). Restent les deux
directs, auto1 et auto2, et leurs miroirs.

Le coup final, la Projection et l'Assaut sont des montages : des morceaux de ces directs mis bout a bout, chacun
recale dans le temps pour que son contact tombe a l'instant voulu. Sur l'Assaut, ce sont les contacts du serveur
(CombatAction.ASSAULT, ticks 5, 12, 19 et 31 sur 41).

Les clips se telechargent (une fois) dans references/combat/battle_arts/iron_lotus_fist/ depuis
https://github.com/Forixaim/Epic-Fight-Battle-Styles (branche 1.21.1, assets/battle_arts/animmodels/animations/
battle_style/unique/iron_lotus/fist/).

    python3 tools/anim/battle_arts_fists_to_bedrock.py
"""
import argparse
import json
from pathlib import Path

from battle_arts_to_bedrock import BATTLE_ARTS, PLAYBACK_RATE, RETIMED_RATE, ROOT, convert

SOURCE = BATTLE_ARTS / "iron_lotus_fist"
OUTPUT = ROOT / "src/main/resources/assets/blackclover/animations/fists_battle_arts.animation.json"
CREDITS = ("Derived from Forixaim's Battle Arts animations (https://github.com/Forixaim/Epic-Fight-Battle-Styles), "
           "Iron Lotus fist style, licensed CC BY-SA (Forixaim's assets). Retargeted to the vanilla player model by "
           "tools/anim/battle_arts_fists_to_bedrock.py; this file is shared under the same license.")
# creneau: (clip, contact en s, miroir, courbe de temps). Contact : poing au bout de sa course.
# Les noms des creneaux sont ceux du serveur (CombatStyle.FISTS) : "kick" et "uppercut" y restent, joues aux poings.
CLIPS = {
    "jab": ("auto2", .20, False, 1.4),       # direct du gauche
    "hook": ("auto1", .20, False, 1.4),      # direct du droit, buste vrille, pas en avant
    "kick": ("auto2", .20, True, 1.4),       # direct du droit (auto2 en miroir)
    "uppercut": ("auto1", .20, True, 1.4),   # direct du gauche appuye (auto1 en miroir)
}
# Montages : creneau -> (longueur, morceau du contact, morceaux). Morceau : (clip, debut, contact, fin, miroir)
# dans le clip -> (debut, contact, fin) dans le montage, en s. Le contact du clip est celui du morceau designe.
ASSAULT_LENGTH = 41 / 20
MONTAGES = {
    # Un-deux : direct du gauche, puis direct du droit appuye au contact.
    "finisher": (1.42, 1, [
        (("auto2", 0.0, .20, .30, False), (0.0, .14, .22)),
        (("auto1", .06, .20, 1.42, False), (.26, .42, 1.42)),
    ]),
    # Le meme un-deux en miroir : direct du droit, puis direct du gauche appuye.
    "projection": (1.42, 1, [
        (("auto2", 0.0, .20, .30, True), (0.0, .14, .22)),
        (("auto1", .06, .20, 1.42, True), (.26, .42, 1.42)),
    ]),
    # Rafale de quatre directs, un par contact du serveur.
    "assault": (ASSAULT_LENGTH, 0, [
        (("auto2", 0.0, .20, .34, False), (0.0, .25, .36)),
        (("auto1", .06, .20, .32, False), (.40, .60, .70)),
        (("auto2", 0.0, .20, .34, True), (.74, .95, 1.08)),
        (("auto1", .06, .20, 1.42, True), (1.12, 1.55, ASSAULT_LENGTH)),
    ]),
}


def warp(t, src, dst):
    """Temps lineaire par morceaux : src (debut, contact, fin) -> dst."""
    if t <= src[1]:
        return dst[0] + (t - src[0]) * (dst[1] - dst[0]) / (src[1] - src[0])
    return dst[1] + (t - src[1]) * (dst[2] - dst[1]) / (src[2] - src[1])


def montage(source, length, hit, pieces):
    bones = {}
    for (name, start, contact, end, mirror), dst in pieces:
        clip, _ = convert(source / (name + ".json"), contact, None, start, 1.0, end, mirror)
        src = (0.0, contact - start, clip["animation_length"])
        for bone, channels in clip["bones"].items():
            for channel, keys in channels.items():
                out = bones.setdefault(bone, {}).setdefault(channel, {})
                for key, value in keys.items():
                    out["%.4f" % warp(float(key), src, dst)] = value
    return {
        "animation_length": round(length, 4),
        "impact_progress": round(pieces[hit][1][1] / length, 6),
        "time_snap": 1.0,
        "bones": bones,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--source", default=str(SOURCE), help="dossier des clips Iron Lotus telecharges")
    parser.add_argument("--out", default=str(OUTPUT))
    args = parser.parse_args()
    source = Path(args.source)
    clips = {}
    for slot, (name, contact, mirror, snap) in CLIPS.items():
        clip, hit = convert(source / (name + ".json"), contact, None, 0.0, snap, None, mirror)
        clips[slot] = clip
        print("%-10s <- %-12s%s %5.1f ticks, contact %.2f s (%.3f)"
              % (slot, name, " (miroir)" if mirror else "         ", clip["animation_length"] * 20, hit,
                 clip["impact_progress"]))
    for slot, (length, hit, pieces) in MONTAGES.items():
        clips[slot] = montage(source, length, hit, pieces)
        print("%-10s <- montage %s, contact %.2f s (%.3f)"
              % (slot, ", ".join(n + (" (miroir)" if m else "") for (n, _, _, _, m), _ in pieces),
                 pieces[hit][1][1], clips[slot]["impact_progress"]))
    for slot, clip in clips.items():
        clip["bones"].pop("weapon", None)
        # Vitesse constante, comme les coups d'epee ; un montage suit les contacts du serveur a toute cadence.
        clip["playback_rate"] = RETIMED_RATE if slot in MONTAGES else PLAYBACK_RATE
    rows = ["    %s: %s" % (json.dumps("animation.combat.fists." + n), json.dumps(c, separators=(",", ":")))
            for n, c in clips.items()]
    Path(args.out).write_text('{\n  "format_version": "1.8.0",\n  "credits": ' + json.dumps(CREDITS) + ',\n  "animations": {\n'
                              + ",\n".join(rows) + "\n  }\n}\n", encoding="utf-8")
    print("ecrit", args.out)


if __name__ == "__main__":
    main()
