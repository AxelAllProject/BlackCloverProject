"""Poses des cinq techniques de lumiere de Patry (lot lumiere-refonte), GeckoLib uniquement.

Ecrit les clips `animation.<technique>` de `patry.animation.json` et de la source Blockbench
`blockbench/patry.bbmodel`, sans toucher aux autres clips (idle, walk, air, dash, ultime).
Les temps sont ecrits en ticks (1 tick = 0,05 s) et calés sur les deroules de
`.maestro/lots/lumiere-refonte/11-competences.md` ; le clip demarre au tick 0 du sort, car
PatryEntity.onSpellCast declenche l'animation dans SpellCaster.castNpc, le tick du lancement.
Rotations Bedrock en degres. Le bras du sort est le bras gauche de Patry (le droit tient l'epee) :
bras vers l'avant = X negatif, bras ecarte = Z negatif a gauche, Z positif a droite. Aucune
translation : la racine ne bouge pas.

  python3 tools/anim/light_technique_poses.py           # ecrit les clips
  python3 tools/anim/light_technique_poses.py --check   # verifie les fichiers sans rien ecrire

A relancer apres tools/create_patry_assets.py, qui reecrit les anciens clips.
"""
import json
import sys
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src/main/resources/assets/blackclover"
ANIMATION = ASSETS / "animations/patry.animation.json"
GEO = ASSETS / "geo/patry.geo.json"
BBMODEL = ROOT / "blockbench/patry.bbmodel"
Z = [0, 0, 0]

# Instants de contact attendus par LightCombat (ticks depuis le lancement), et duree du clip.
# Rayon : 23 ticks de charge du PNJ (R = 23), puis toucher a t - R = 4 et tranchee jusqu'a 7.

def whip_poses():
    """Six claquements : fouettes alternees aux cinq premiers, coup d'en haut au dernier (voir LightCombat)."""
    cracks, end = [5, 11, 17, 23, 29], 48
    right = {"arm_left": [-82, -36, 16], "body": [8, -40, -5], "head": [2, -16, 0], "mantle": [36, 0, -16],
             "arm_right": [16, 0, 14]}
    left = {"arm_left": [-80, 26, -66], "body": [6, 30, 5], "head": [2, 14, 0], "mantle": [34, 0, 16],
            "arm_right": [10, 0, 20]}
    # Armement : bras ramene du cote oppose un tick avant chaque fouette.
    wind_right = {"arm_left": [-110, 20, -70], "body": [0, 28, 5], "head": [-8, 12, 0], "mantle": [14, 0, 14]}
    wind_left = {"arm_left": [-100, -34, 26], "body": [4, -38, -4], "head": [2, -16, 0], "mantle": [36, 0, -16]}
    poses = {bone: [(0, Z)] for bone in ("arm_left", "arm_right", "body", "head", "mantle")}
    poses["arm_left"].append((3, [-150, 10, -30]))
    for i, crack in enumerate(cracks):
        swing, wind = (right, wind_right) if i % 2 == 0 else (left, wind_left)
        for bone, value in wind.items():
            poses[bone].append((crack - 1, value))
        for bone, value in swing.items():
            poses[bone].append((crack + (1 if bone == "mantle" else 0), value))
    finale = {"arm_left": [(33, [-150, 6, -20]), (35, [-168, 0, -8]), (36, [-38, 0, -6]), (41, [-44, 0, -8])],
              "arm_right": [(36, [22, 0, 12])],
              "body": [(33, [-9, 4, 0]), (36, [15, 0, 0]), (41, [12, 0, 0])],
              "head": [(33, [-14, 0, 0]), (36, [10, 0, 0])],
              "mantle": [(33, [20, 0, 0]), (37, [44, 0, 0])]}
    for bone, keys in finale.items():
        poses[bone] += keys
    for bone in poses:
        poses[bone].append((end, Z))
    poses["leg_left"] = [(0, Z), (4, [-12, 0, -4]), (41, [-12, 0, -4]), (end, Z)]
    poses["leg_right"] = [(0, Z), (4, [10, 0, 4]), (41, [10, 0, 4]), (end, Z)]
    return poses


CLIPS = {
    # Retour client du 2026-12-02 : 24 lames tirees deux par tick (10 a 21), cratere a 23 ; fouet de six
    # claquements (5, 11, 17, 23, 29, 36) sur 48 ticks.
    "light_sword_of_judgment": {"ticks": 30, "contacts": list(range(10, 22)) + [23]},
    "bright_judgment_whip": {"ticks": 48, "contacts": [5, 11, 17, 23, 29, 36]},
    "heaven_splitting_flash": {"ticks": 30, "contacts": [14, 17, 20, 23, 26]},
    "light_shaft_of_divine_punishment": {"ticks": 45, "contacts": [27]},
    "healing_ray_of_light": {"ticks": 42, "contacts": [10, 15, 20, 25, 30, 35]},
}

POSES = {
    # Epees : bras leve qui arme (0-7), tenue tremblante (7-9), lancer vers la cible a 10, rafale jusqu'a 21,
    # bras qui s'abat sur le cratere de convergence a 23.
    "light_sword_of_judgment": {
        "arm_left": [(0, Z), (3, [-118, 0, -34]), (7, [-152, -8, -22]), (8, [-149, -4, -24]), (9, [-153, -9, -21])]
                    # Un coup de poignet a chaque tick de la rafale (deux lames par tick).
                    + [(t, [-82, -14, -8] if t % 2 == 0 else [-87, -9, -10]) for t in range(10, 22)]
                    + [(23, [-60, -6, -6]), (26, [-70, -8, -8]), (30, Z)],
        "arm_right": [(0, Z), (7, [12, 0, 16]), (10, [18, 0, 12]), (21, [14, 0, 12]), (23, [20, 0, 10]), (30, Z)],
        "body": [(0, Z), (7, [-7, 6, 0]), (10, [8, -10, 0]), (21, [6, -8, 0]), (23, [14, -6, 0]), (30, Z)],
        "head": [(0, Z), (7, [-12, 0, 0]), (10, [4, -6, 0]), (21, [2, -6, 0]), (23, [8, -4, 0]), (30, Z)],
        "mantle": [(0, Z), (7, [10, 0, -6]), (11, [32, 0, 6]), (21, [18, 0, 2]), (23, [40, 0, 0]), (30, Z)],
    },
    # Fouet : poing leve qui fait naitre le manche (0-4), puis cinq fouettes alternees (gauche -> droite aux
    # ticks 5, 17, 29 ; droite -> gauche aux ticks 11, 23), armement au-dessus de la tete (33-35) et
    # fouette de haut en bas au tick 36, tenue et retour a 48.
    "bright_judgment_whip": whip_poses(),
    # Eclair : lumiere concentree sur la poitrine (0-6, mains jointes devant le torse), bras qui s'ouvrent
    # pour deployer la couronne (7-11), pose tenue pendant les cinq decharges (14-26), retombee (27-29).
    "heaven_splitting_flash": {
        "arm_left": [(0, Z), (6, [-66, -38, 4]), (7, [-70, -30, -8]), (11, [-118, 0, -58]),
                     (14, [-116, 0, -60]), (26, [-120, 0, -57]), (27, [-118, 0, -58]), (30, Z)],
        "arm_right": [(0, Z), (6, [-66, 38, -4]), (7, [-70, 30, 8]), (11, [-118, 0, 58]),
                      (14, [-116, 0, 60]), (26, [-120, 0, 57]), (27, [-118, 0, 58]), (30, Z)],
        "body": [(0, Z), (6, [7, 0, 0]), (11, [-9, 0, 0]), (14, [-8, 0, 0]), (17, [-10, 0, 0]),
                 (20, [-8, 0, 0]), (23, [-10, 0, 0]), (26, [-8, 0, 0]), (30, Z)],
        "head": [(0, Z), (6, [14, 0, 0]), (11, [-10, 0, 0]), (27, [-8, 0, 0]), (30, Z)],
        "mantle": [(0, Z), (6, [6, 0, 0]), (11, [32, 0, 0]), (27, [24, 0, -4]), (30, Z)],
    },
    # Rayon : sphere tenue a deux mains pendant la charge du PNJ (0-22, les mains s'ecartent quand elle
    # grossit), poussee des deux bras a la liberation (23), toucher a 27, pose tenue 12 ticks (23-34),
    # puis relachee sur le filament et la retombee (35-44).
    "light_shaft_of_divine_punishment": {
        "arm_left": [(0, Z), (5, [-64, 24, 20]), (14, [-67, 19, 22]), (22, [-70, 12, 26]),
                     (23, [-88, 6, 0]), (24, [-92, 8, -2]), (34, [-90, 8, 0]), (39, [-58, 4, -2]), (45, Z)],
        "arm_right": [(0, Z), (5, [-64, -24, -20]), (14, [-67, -19, -22]), (22, [-70, -12, -26]),
                      (23, [-88, -6, 0]), (24, [-92, -8, 2]), (34, [-90, -8, 0]), (39, [-58, -4, 2]), (45, Z)],
        "body": [(0, Z), (5, [-12, 0, 0]), (22, [-15, 0, 0]), (23, [10, 0, 0]), (24, [15, 0, 0]),
                 (27, [18, 0, 0]), (34, [13, 0, 0]), (39, [6, 0, 0]), (45, Z)],
        "head": [(0, Z), (5, [10, 0, 0]), (22, [8, 0, 0]), (24, [-4, 0, 0]), (34, [-4, 0, 0]), (45, Z)],
        "leg_left": [(0, Z), (5, [-14, 0, -4]), (34, [-16, 0, -4]), (45, Z)],
        "leg_right": [(0, Z), (5, [12, 0, 4]), (34, [14, 0, 4]), (45, Z)],
        "mantle": [(0, Z), (5, [10, 0, 0]), (22, [17, 0, 0]), (25, [56, 0, 0]), (34, [42, 0, 0]),
                   (39, [24, 0, 0]), (45, Z)],
    },
    # Soin : main libre (gauche) tendue vers le torse en posture basse, immobile de 6 a 35, legere
    # respiration a chaque pulsation (tous les 5 ticks), retour sur la dispersion client (36-41).
    "healing_ray_of_light": {
        "arm_left": [(0, Z), (6, [-56, -38, 4]), (10, [-58, -40, 4]), (15, [-56, -38, 4]), (20, [-58, -40, 4]),
                     (25, [-56, -38, 4]), (30, [-58, -40, 4]), (35, [-56, -38, 4]), (42, Z)],
        "arm_right": [(0, Z), (6, [8, 0, 12]), (35, [8, 0, 12]), (42, Z)],
        "body": [(0, Z), (6, [10, 0, 0]), (10, [12, 0, 0]), (15, [10, 0, 0]), (20, [12, 0, 0]),
                 (25, [10, 0, 0]), (30, [12, 0, 0]), (35, [10, 0, 0]), (42, Z)],
        "head": [(0, Z), (6, [16, 0, 0]), (35, [14, 0, 0]), (42, Z)],
        "leg_left": [(0, Z), (6, [-10, 0, -3]), (35, [-10, 0, -3]), (42, Z)],
        "leg_right": [(0, Z), (6, [6, 0, 3]), (35, [6, 0, 3]), (42, Z)],
        "mantle": [(0, Z), (6, [6, 0, 0]), (35, [8, 0, 0]), (42, Z)],
    },
}


def seconds(tick):
    return round(tick * .05, 2)


def clip(name):
    length = seconds(CLIPS[name]["ticks"])
    return {"animation_length": length, "bones": {
        bone: {"rotation": {str(seconds(t)): v for t, v in keys}} for bone, keys in POSES[name].items()}}


def save(path, data):
    # Meme mise en forme que tools/create_patry_assets.py : les diffs restent lisibles.
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def check():
    """Verifie les clips ecrits : duree, os existants, raccord neutre, cles sur les contacts, pas de racine."""
    bones = {b["name"] for b in json.loads(GEO.read_text())["minecraft:geometry"][0]["bones"]}
    clips = json.loads(ANIMATION.read_text())["animations"]
    model = json.loads(BBMODEL.read_text())
    bb_names = {a["name"]: a for a in model.get("animations", [])}
    errors = []
    for name, spec in CLIPS.items():
        key = f"animation.{name}"
        data = clips.get(key)
        if data is None:
            errors.append(f"{key} absent de patry.animation.json")
            continue
        if data != clip(name):
            errors.append(f"{key} differe de la choregraphie du script")
        length = seconds(spec["ticks"])
        if abs(data["animation_length"] - length) > 1e-6:
            errors.append(f"{key} dure {data['animation_length']} s au lieu de {length}")
        if "root" in data["bones"] or any("position" in channels for channels in data["bones"].values()):
            errors.append(f"{key} translate un os")
        stamps = set()
        for bone, channels in data["bones"].items():
            if bone not in bones:
                errors.append(f"{key} anime un os inconnu : {bone}")
            keys = {float(t): v for t, v in channels["rotation"].items()}
            stamps |= set(keys)
            if keys.get(0.0) != Z or keys.get(length) != Z:
                errors.append(f"{key}/{bone} ne part pas ou ne revient pas a la pose neutre")
            if max(keys) > length + 1e-6:
                errors.append(f"{key}/{bone} a une cle apres la fin du clip")
        for contact in spec["contacts"]:
            if seconds(contact) not in stamps:
                errors.append(f"{key} n'a pas de cle au contact du tick {contact}")
        bb = bb_names.get(key)
        if bb is None or abs(bb["length"] - length) > 1e-6:
            errors.append(f"{key} absent ou de mauvaise duree dans blockbench/patry.bbmodel")
    return errors


def main():
    data = json.loads(ANIMATION.read_text())
    for name in CLIPS:
        data["animations"][f"animation.{name}"] = clip(name)
    save(ANIMATION, data)
    # Source Blockbench de Patry : memes clips, pour qu'une retouche parte de la version jouee.
    model = json.loads(BBMODEL.read_text())
    groups = {g["name"]: g["uuid"] for g in model.get("groups", []) if isinstance(g, dict)}
    clips = model.get("animations", [])
    for name in CLIPS:
        key = f"animation.{name}"
        animators = {}
        for bone, keys in POSES[name].items():
            animators[groups[bone]] = {"name": bone, "type": "bone", "keyframes": [
                {"channel": "rotation", "time": seconds(t), "interpolation": "linear",
                 "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, f"blackclover/patry/{name}/{bone}/rotation/{t}")),
                 "data_points": [dict(zip("xyz", map(str, v)))]} for t, v in keys]}
        index = next((i for i, a in enumerate(clips) if a.get("name") == key), None)
        old = clips[index] if index is not None else {}
        entry = {"uuid": old.get("uuid", str(uuid.uuid5(uuid.NAMESPACE_URL, f"blackclover/patry/{key}"))),
                 "name": key, "loop": "once", "length": seconds(CLIPS[name]["ticks"]), "snapping": 20,
                 "animators": animators}
        if index is None:
            clips.append(entry)
        else:
            clips[index] = entry
    model["animations"] = clips
    save(BBMODEL, model)
    errors = check()
    for error in errors:
        print("ERREUR", error)
    print(f"{len(CLIPS)} clips de lumiere ecrits", "avec erreurs" if errors else "et verifies")
    return 1 if errors else 0


if __name__ == "__main__":
    if "--check" in sys.argv:
        problems = check()
        for problem in problems:
            print("ERREUR", problem)
        print("verification", "en echec" if problems else "reussie")
        sys.exit(1 if problems else 0)
    sys.exit(main())
