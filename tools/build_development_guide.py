#!/usr/bin/env python3
"""Génère le guide PDF. Dépendance documentaire uniquement : reportlab.

Usage : python3 tools/build_development_guide.py [--output chemin.pdf]
Les exemples restent dans le document et ne sont pas enregistrés dans le mod.
"""

from argparse import ArgumentParser
from html import escape
from pathlib import Path

import reportlab
from reportlab.lib import colors
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import (
    Flowable, PageBreak, Paragraph, Preformatted,
    SimpleDocTemplate, Spacer, Table, TableStyle,
)


ROOT = Path(__file__).resolve().parents[1]
DEMO_MAGIC = '''package com.blackclover.mod.magic.demo;

import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.Spell;
import net.minecraft.resources.ResourceLocation;
import java.util.List;

public final class DemoMagic extends MagicAttribute {
    public DemoMagic() {
        super(new ResourceLocation("blackclover", "demo"),
              0x72C9A5, 3);
        setSpells(List.of(new DemoSpell(
            Spell.builder("demo_pulse")
                .mana(10).cooldown(40).charge(20))));
    }

    @Override
    public String grimoireModel() {
        return "julius_grimoire";
    }
}'''

DEMO_SPELL = '''package com.blackclover.mod.magic.demo;

import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;

public final class DemoSpell extends Spell {
    public DemoSpell(Builder builder) {
        super(builder);
    }

    @Override
    public boolean cast(ServerPlayer caster, SpellContext ctx) {
        caster.serverLevel().sendParticles(
            ParticleTypes.ENCHANT,
            caster.getX(), caster.getY() + 1, caster.getZ(),
            20, 0.5, 0.5, 0.5, 0.1);
        return true;
    }
}'''

DEMO_SCREEN = '''package com.blackclover.mod.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class GuideScreen extends Screen {
    public GuideScreen() {
        super(Component.literal("Grimoire"));
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(
            Component.literal("Fermer"), b -> onClose())
            .bounds(width / 2 - 60, height / 2, 120, 20)
            .build());
    }

    @Override
    public void render(GuiGraphics g, int x, int y, float dt) {
        renderBackground(g);
        super.render(g, x, y, dt);
        g.drawCenteredString(font, title, width / 2,
                             height / 2 - 30, 0xFFFFFF);
    }
}'''

PAGES = [
    ("Comprendre l'architecture", "01 / CARTE DU PROJET", [
        ("lead", "Black Clover: Grimoires - guide pratique de développement"),
        ("p", "Édition du 28 novembre 2026. Minecraft 1.20.1, Forge 47.4.29, Java 17 et GeckoLib 4.8.6. Ce guide décrit le code actuel et les points d'extension utiles, sans annoncer les futurs templates comme déjà disponibles."),
        ("diagram", None),
        ("table", (["Zone", "Responsabilité et point d'entrée"], [
            ["BlackClover / registry / item", "Démarrage, registres Forge, grimoire et œuf du boss."],
            ["magic", "MagicAttribute décrit un kit ; Spell un sort ; SpellCaster valide et paie le lancement."],
            ["magic/time", "Julius : TimeMagic, TimeStop, TimeState, événements et dix sorts."],
            ["data / event / network", "ManaData et capability, ticks Forge, sauvegarde et synchronisation."],
            ["config", "BCConfig : mana, régénération et renforcement ; BCGameRules : destruction."],
            ["client / entity", "HUD, touches et rendu ; boss, grimoire flottant et effets visuels."],
            ["blockbench / assets", "Sources de création et exports réellement chargés par Minecraft."],
        ])),
        ("h", "Trois notions à séparer"),
        ("p", "Un kit donne des pouvoirs au joueur. Un boss est une entité avec son IA et son modèle. Une apparence de joueur est encore un autre système : sélectionner la magie de Julius ne transforme pas le joueur en Julius."),
        ("note", "Les chemins Java de ce guide partent de src/main/java/com/blackclover/mod/. Les chemins d'assets partent de src/main/resources/assets/blackclover/. Les exemples Demo sont documentaires : ils ne sont pas ajoutés au gameplay."),
        ("p", "Parcours : kit p. 2 ; sort p. 3 ; boss p. 4 ; modèles, textures, sons et effets p. 5 ; HUD p. 6 ; menus, données et réseau p. 7 ; tests et méthode p. 8."),
    ]),
    ("Ajouter un personnage jouable", "02 / KIT MAGIQUE", [
        ("p", "Aujourd'hui, ajouter un personnage jouable revient d'abord à ajouter un MagicAttribute et ses Spell. Un catalogue de personnages, leurs portraits, leurs déblocages et leur sélection ne sont pas encore implémentés."),
        ("steps", [
            "Créer magic/demo/DemoMagic.java et DemoSpell.java (page suivante). Utiliser un identifiant unique et stable : blackclover:demo.",
            "Déclarer le kit dans MagicAttributes ; le registre fournit déjà les sorts au HUD, au réseau et au grimoire. Ne pas recréer ces systèmes.",
            "Ajouter les libellés dans lang/fr_fr.json et lang/en_us.json. Définir ensuite les ressources propres au personnage (p. 5).",
        ]),
        ("code", DEMO_MAGIC),
        ("h", "Enregistrement et traductions"),
        ("code", '''// Dans la classe MagicAttributes :
public static final MagicAttribute DEMO = register(
    new com.blackclover.mod.magic.demo.DemoMagic());

// Clés à ajouter dans chacun des deux JSON de langue :
"attribute.blackclover.demo": "Magie de démonstration",
"spell.blackclover.demo_pulse": "Impulsion magique"'''),
        ("note", "Le prototype réutilise volontairement le grimoire Julius déjà livré. Pour son propre grimoire, changer grimoireModel() et adapter aussi le renderer de l'objet en main : celui-ci est encore fixé à Julius."),
        ("p", "Test : compiler, utiliser un joueur neuf dans un monde jetable, puis /blackclover grimoire @s blackclover:demo. Lier par clic droit ; tester V/G et R. Un joueur déjà lié à un autre attribut est refusé. Ne faire /blackclover reset @s qu'en test et sans effet actif (nettoyage incomplet connu)."),
    ]),
    ("Créer et configurer un sort", "03 / ABILITY TEMPLATE EXISTANT", [
        ("p", "Étendre Spell et fournir cast(ServerPlayer, SpellContext). Le sort ci-dessous crée un effet visuel simple. Il sert à vérifier la chaîne de lancement et ne produit aucun dégât."),
        ("code", DEMO_SPELL),
        ("table", (["Paramètre / hook", "Utilisation"], [
            ["mana(10) / cooldown(40)", "10 mana ; 40 ticks = 2 secondes à 20 TPS."],
            ["charge(20)", "Charge maximale 1 seconde ; ctx.charge() fournit un ratio de 0 à 1."],
            ["cast / chargeTick", "Effet serveur à l'exécution / entretien visuel pendant la charge."],
            ["baseDamage / scaledDamage", "Surcharge des dégâts de base ; calcul existant de charge et niveau."],
            ["storedTime / ultimate", "Paramètres actuels liés au temps de Julius ; éviter de les détourner pour une nouvelle ressource."],
        ])),
        ("h", "Pour une attaque ciblée plus avancée"),
        ("p", "Réutiliser SpellUtil.raycastEntity pour trouver une cible, puis SpellUtil.hurt avec scaledDamage(ctx). Refuser une cible invalide avec return false. Ajouter un filtre explicite pour le lanceur, les alliés et les familiers. Pour une zone, distinguer la boîte de recherche du rayon réel."),
        ("note", "SpellCaster paie le mana, lance la recharge et ajoute l'XP après un retour true. Ne pas les payer une seconde fois dans cast. Le retour false doit précéder les effets de réussite. Un effet différé doit prévoir son arrêt et le cas d'une cible retirée ou changeant de monde."),
        ("p", "Test : succès, absence de cible, mana insuffisant, recharge, charge puis relâchement et grimoire absent, par les touches normales. Les GameTests existants appellent surtout cast directement et ne vérifient pas toutes ces contraintes."),
    ]),
    ("Créer un PNJ ou un boss", "04 / ENTITÉ ET IA", [
        ("p", "Référence : entity/JuliusBossEntity.java. Le boss Julius est un Monster avec GeoEntity, une IA, une barre de boss et six animations. Ses attaques ne passent pas par SpellCaster, qui exige un ServerPlayer."),
        ("table", (["À créer ou adapter", "Travail à effectuer"], [
            ["entity/DemoBossEntity.java", "Constructeur EntityType + Level, attributs, objectifs IA, attaques et cycle de mort."],
            ["registry/ModEntities.java", "EntityType avec identifiant neuf, dimensions et portée de suivi ; attributs via EntityAttributeCreationEvent."],
            ["client/render/ClientRenderers.java", "Fabrique GeoEntityRenderer avec BCGeoModel, nom de ressource et échelle."],
            ["client/TimeClientEvents.java", "Enregistrer le renderer dans registerRenderers, uniquement côté client."],
            ["item/ModItems.java (optionnel)", "Œuf ForgeSpawnEggItem ; modèle JSON parent minecraft:item/template_spawn_egg."],
            ["assets et traductions", "Géométrie, texture, animations ; clé entity.blackclover.demo_boss et nom de l'œuf."],
        ])),
        ("h", "Procédure minimale"),
        ("steps", [
            "Commencer avec déplacement, cible et une attaque. Prendre les conventions de Julius comme référence, sans copier ses pouvoirs temporels dans une classe générique.",
            "Implémenter le cache GeoEntity et registerControllers ; faire correspondre exactement les noms d'animations aux exports Blockbench.",
            "Définir les attributs avant d'invoquer l'entité. Une barre de boss doit ajouter et retirer ses observateurs dans startSeenByPlayer et stopSeenByPlayer.",
            "N'ajouter l'œuf et les récompenses qu'après le test de /summon blackclover:demo_boss. Ajouter au tag data/forge/tags/entity_types/bosses.json seulement si la catégorie boss est voulue.",
        ]),
        ("note", "Le modèle de Julius n'est pas un modèle joueur. Réutiliser les ressources pour un prototype ne remplace pas la création des exports du nouveau boss. La mécanique partagée doit accepter le type de lanceur approprié ; ne pas convertir un boss en ServerPlayer."),
        ("p", "Test : apparition, dimensions, suivi de cible, obstacles, dégâts, animations de lancement et de mort, barre de boss, récompense et rechargement du monde. Régression : Julius doit toujours fonctionner."),
    ]),
    ("Brancher les ressources et effets", "05 / BLOCKBENCH, GECKOLIB ET VFX", [
        ("h", "Modèle, texture et animation"),
        ("steps", [
            "Conserver la source dans blockbench/<nom>.bbmodel. Choisir un format compatible avec le pipeline existant ; Julius utilise les géométries et animations Bedrock lues par GeckoLib.",
            "Exporter geo/<nom>.geo.json, animations/<nom>.animation.json et textures/entity/<nom>.png. Pour un grimoire, utiliser textures/item/<nom>.png.",
            "Utiliser BCGeoModel avec le même nom de base ; préserver les noms d'os, pivots, UV et identifiants d'animations attendus par les contrôleurs.",
            "Contrôler échelle et orientation dans Blockbench, puis en jeu. Une capture Blockbench ne valide pas le rendu Minecraft. Ne pas renommer les ressources Julius.",
        ]),
        ("h", "Choisir le bon support visuel"),
        ("table", (["Besoin", "Point d'extension actuel"], [
            ["Particules vanilla", "ServerLevel.sendParticles ou SpellUtil.ring ; pas de registre supplémentaire."],
            ["Particule personnalisée", "ModParticles + textures/particle + particles/<id>.json + fournisseur dans TimeClientEvents ; TimeParticle sert de référence."],
            ["Effet 3D temporaire", "TimeEffectEntity.spawn et attachTo. Ajouter un Kind en fin d'énumération, adapter modelName(), les animations et le switch de TimeEffectRenderer. Préserver les valeurs existantes."],
            ["Son vanilla", "SpellUtil.sound avec SoundEvents ; aucun nouveau fichier audio requis."],
            ["Son personnalisé", "Ajouter un registre SoundEvent, sounds.json et sounds/<nom>.ogg ; ce circuit n'existe pas encore dans le dépôt."],
        ])),
        ("note", "Le grimoire flottant suit MagicAttribute.grimoireModel(). Le renderer de l'objet en main est encore codé pour julius_grimoire : une nouvelle apparence exige d'y lire l'attribut de l'ItemStack via GrimoireItem.attributeOf, puis de résoudre ses ressources."),
        ("p", "Le MCP Blockbench facilite l'inspection et l'export, mais n'est pas une dépendance du mod. Vérifier la connexion et le projet actif avant une action ; ne jamais modifier ou exporter un autre onglet par erreur."),
        ("p", "Test : charger les assets, vérifier les erreurs de ressources et les noms d'animations, puis observer apparition/disparition et plusieurs effets simultanés. Limiter particules envoyées point par point, recherches par tick et grandes surfaces translucides. L'émissif actuel n'éclaire pas les blocs voisins."),
    ]),
    ("Modifier ou étendre le HUD", "06 / POSITIONNEMENT ET COMPOSANTS", [
        ("p", "État actuel : client/ManaHud.java est un seul IGuiOverlay, enregistré par ClientEvents.ModBus.registerOverlays. Il lit ClientManaData. Aucun moteur de widgets configurable ni éditeur graphique n'est encore livré."),
        ("h", "Déplacer le panneau existant"),
        ("p", "Dans render, x = 6 et y = screenHeight - height - 6 placent le panneau en bas à gauche. WIDTH règle sa largeur ; BAR_H l'épaisseur des barres. Pour un placement à droite : x = screenWidth - WIDTH - 6. Modifier ce calcul ne demande pas de toucher au réseau."),
        ("h", "Convention proposée pour les neuf ancrages"),
        ("table", (["Vertical / horizontal", "Gauche ax=0", "Centre ax=0.5", "Droite ax=1"], [
            ["Haut ay=0", "Haut gauche", "Haut centre", "Haut droite"],
            ["Centre ay=0.5", "Centre gauche", "Centre", "Centre droite"],
            ["Bas ay=1", "Bas gauche", "Bas centre", "Bas droite"],
        ])),
        ("code", '''x = ax * screenWidth  - ax * displayedWidth  + offsetX
y = ay * screenHeight - ay * displayedHeight + offsetY'''),
        ("p", "Calculer dans les coordonnées GUI fournies par Minecraft. displayedWidth/Height incluent l'échelle. Pour une marge positive à droite ou en bas, utiliser un décalage négatif. Cette convention est une proposition à implémenter, pas une configuration déjà disponible."),
        ("h", "Ajouter une information ou préparer le découpage"),
        ("steps", [
            "Réutiliser les getters de ClientManaData : mana, niveau, XP, charge, sélection et recharges. Pour une barre de vie locale, lire le joueur client ; ne pas lancer un calcul de combat dans le rendu.",
            "Extraire progressivement barre de mana, ressource secondaire et panneau des sorts dans client/hud/, en gardant un overlay d'entrée. Ajouter portrait et indicateur de transformation seulement avec des données définies.",
            "Si un état serveur manque, enrichir SyncManaPacket et ClientManaData (p. 7). Les préférences de position, couleur, visibilité et échelle doivent rester dans une configuration client.",
        ]),
        ("note", "Tester plusieurs résolutions et échelles GUI, le masquage F1, le mode spectateur, les longs libellés et la pause. Un ratio de barre doit être borné entre 0 et 1 ; protéger toute division par zéro."),
    ]),
    ("Créer un menu et gérer ses données", "07 / ÉCRANS ET AUTORITÉ SERVEUR", [
        ("p", "Aucun écran personnalisé n'est encore implémenté. Pour une fiche de grimoire ou un menu consultatif, créer un Screen côté client ; un MenuType n'est utile que si la logique de conteneur le demande."),
        ("code", DEMO_SCREEN),
        ("p", "Créer client/screen/GuideScreen.java. Ajouter une KeyMapping dans BCKeys, l'enregistrer dans ClientEvents.ModBus.registerKeys, puis utiliser consumeClick dans le tick client avec mc.screen == null. Ouvrir avec Minecraft.getInstance().setScreen(new GuideScreen()). Pour plusieurs pages, réutiliser boutons, onglets et listes Java."),
        ("h", "Quand un bouton modifie le gameplay"),
        ("p", "Envoyer une intention C2S ; le serveur valide la demande et les conditions, applique le changement puis synchronise le résultat. Suivre BCNetwork et ses directions explicites. Si le format réseau change, adapter les deux encodeurs/décodeurs et la version de protocole ensemble."),
        ("p", "Pour une nouvelle donnée persistante : champ et valeur par défaut dans ManaData, lecture/écriture dans save/load, vérification du clone, puis SyncManaPacket et ClientManaData si affichage nécessaire. Préserver les clés existantes. Les effets temporaires doivent avoir un propriétaire, une dimension et une fin explicite."),
        ("note", "La sélection de personnage, les déblocages, transformations et règles de conservation ne sont pas disponibles. Faire valider progression, recharges et effets actifs avant d'activer un bouton de changement. Le menu illustré est consultatif."),
    ]),
    ("Valider et travailler sans régression", "08 / CHECKLIST DE DÉVELOPPEMENT", [
        ("h", "Commandes à lancer depuis la racine"),
        ("code", '''./gradlew build renameJar --console=plain
./gradlew runGameTestServer --console=plain
./gradlew runClient --console=plain'''),
        ("p", "Sur Windows, remplacer ./gradlew par .\\gradlew.bat. Pour réutiliser le cache de la session macOS : export GRADLE_USER_HOME=/private/tmp/blackclover-gradle-home. Pour un usage quotidien, le cache Gradle habituel convient. Les mappings GeckoLib sont préparés automatiquement ; le client macOS reçoit -XstartOnFirstThread."),
        ("steps", [
            "Lire AGENTS.md, l'architecture et les problèmes connus. Examiner git status, puis choisir une petite modification et ses critères de réussite.",
            "Créer les fichiers nécessaires ; réutiliser les services actuels. Conserver identifiants, clés NBT, ressources et ordre des sorts existants.",
            "Compiler, puis vérifier le parcours normal en survie : grimoire, coût, refus, charge, recharge, effet et nettoyage. Tester mort, dimension et reconnexion si un état est concerné.",
            "Lancer les GameTests pertinents. Compléter par un contrôle visuel : le résultat serveur ne valide pas animations, textures et HUD.",
            "Vérifier le JAR remappé dans une instance de test fermée avant copie. Sauvegarder les mondes ; ne pas remplacer un JAR pendant Minecraft.",
            "Mettre à jour la documentation, relire le diff, puis committer et pousser uniquement le travail demandé.",
        ]),
        ("h", "Ce qui est vérifié / ce qui reste ouvert"),
        ("p", "La référence du 28/11/2026 compile, produit les deux JAR et passe huit GameTests ; le client se charge après correction macOS. Les trois classes d'exemple sont vérifiées par compilation isolée, sans ajout au mod ni validation en jeu. Le serveur normal attend l'accord EULA ; le chargement du JAR distribué et la validation visuelle complète restent à faire."),
        ("note", "Risques prioritaires : recharges non sauvegardées, recharge de résurrection perdue à la déconnexion, zones sans dimension, nettoyage incomplet au reset, collision/rayon des sphères et duplication possible lors de la restauration des blocs. Ne pas transformer ces décisions de gameplay en corrections silencieuses."),
        ("h", "Références pour approfondir"),
        ("p", "Dépôt : docs/technique/ARCHITECTURE.md, TESTING.md, BASELINE.md, KNOWN_ISSUES.md et ROADMAP.md. Références de code : TimeMagic, SpellCaster, JuliusBossEntity, BCGeoModel, ManaHud, BCNetwork et ManaData."),
        ("links", [
            ("Forge 1.20.1 : écrans", "https://docs.minecraftforge.net/en/1.20.1/gui/screens/"),
            ("Forge 1.20.1 : touches", "https://docs.minecraftforge.net/en/1.20.1/misc/keymappings/"),
        ]),
        ("p", "Régénération : installer reportlab dans l'environnement documentaire, puis python3 tools/build_development_guide.py. Ce paquet Python n'est pas une dépendance du mod. Le PDF est écrit dans output/pdf/BlackClover_Guide_Developpement.pdf."),
    ]),
]


GREEN = colors.HexColor('#146653')
INK = colors.HexColor('#192D29')
MUTED = colors.HexColor('#50645F')
PALE = colors.HexColor('#EEF5F1')
GOLD = colors.HexColor('#B18C38')


class ArchitectureDiagram(Flowable):
    def __init__(self, width):
        super().__init__()
        self.width, self.height = width, 114

    def draw(self):
        c = self.canv
        for y, label, nodes in [
            (73, 'LANCEMENT SERVEUR', ['Touches client', 'Paquet C2S', 'SpellCaster', 'Spell.cast']),
            (20, 'SYNCHRONISATION DU HUD', ['ManaData', 'SyncManaPacket', 'ClientManaData', 'ManaHud']),
        ]:
            c.setFillColor(MUTED)
            c.setFont('GuideBold', 6.8)
            c.drawString(0, y + 35, label)
            gap = 12
            box = (self.width - gap * 3) / 4
            for i, name in enumerate(nodes):
                x = i * (box + gap)
                c.setFillColor(PALE)
                c.setStrokeColor(colors.HexColor('#C8DED2'))
                c.roundRect(x, y, box, 27, 4, fill=1, stroke=1)
                c.setFillColor(INK)
                c.setFont('GuideBold', 8)
                c.drawCentredString(x + box / 2, y + 10, name)
                if i < 3:
                    c.setStrokeColor(GREEN)
                    c.line(x + box + 2, y + 13, x + box + gap - 2, y + 13)
                    tip = x + box + gap - 2
                    c.line(tip - 3, y + 16, tip, y + 13)
                    c.line(tip - 3, y + 10, tip, y + 13)


def build(output):
    font_dir = Path(reportlab.__file__).parent / 'fonts'
    pdfmetrics.registerFont(TTFont('Guide', str(font_dir / 'Vera.ttf')))
    pdfmetrics.registerFont(TTFont('GuideBold', str(font_dir / 'VeraBd.ttf')))
    pdfmetrics.registerFontFamily('Guide', normal='Guide', bold='GuideBold', italic='Guide', boldItalic='GuideBold')
    styles = {
        'body': ParagraphStyle('body', fontName='Guide', fontSize=9.5, leading=13.8, textColor=INK, spaceAfter=8),
        'lead': ParagraphStyle('lead', fontName='GuideBold', fontSize=11, leading=15, textColor=GREEN, spaceAfter=10),
        'heading': ParagraphStyle('heading', fontName='GuideBold', fontSize=10.2, leading=14, textColor=GREEN, spaceBefore=5, spaceAfter=6),
        'code': ParagraphStyle('code', fontName='Courier', fontSize=8, leading=10.5, textColor=INK, backColor=PALE, borderPadding=9, spaceBefore=5, spaceAfter=12),
        'note': ParagraphStyle('note', fontName='Guide', fontSize=8.7, leading=12.7, textColor=INK, backColor=colors.HexColor('#F8F3E7'), borderPadding=9, spaceBefore=6, spaceAfter=13),
        'cell': ParagraphStyle('cell', fontName='Guide', fontSize=8.7, leading=12, textColor=INK),
        'tablehead': ParagraphStyle('tablehead', fontName='GuideBold', fontSize=8, leading=11, textColor=colors.white),
    }
    output.parent.mkdir(parents=True, exist_ok=True)
    width = A4[0] - 88
    doc = SimpleDocTemplate(str(output), pagesize=A4, leftMargin=44, rightMargin=44,
                            topMargin=103, bottomMargin=43, title='Black Clover - Architecture et guide de développement',
                            author='Black Clover Project', subject='Architecture actuelle et procédures de développement',
                            pageCompression=1)

    def paragraph(text, style='body'):
        return Paragraph(escape(text), styles[style])

    def decorate(c, _):
        index = c.getPageNumber() - 1
        title, kicker, _blocks = PAGES[index]
        c.bookmarkPage(f'page{index + 1}')
        c.addOutlineEntry(title, f'page{index + 1}', level=0)
        c.setFillColor(GREEN)
        c.rect(0, A4[1] - 9, A4[0], 9, fill=1, stroke=0)
        c.setFont('GuideBold', 7.5)
        c.drawString(44, A4[1] - 36, 'BLACK CLOVER / GUIDE DE DÉVELOPPEMENT')
        c.setFillColor(MUTED)
        c.setFont('Guide', 7.2)
        c.drawRightString(A4[0] - 44, A4[1] - 36, '28.11.2026')
        c.setFillColor(INK)
        c.setFont('GuideBold', 20)
        c.drawString(44, A4[1] - 66, title)
        c.setFillColor(GOLD)
        c.setFont('GuideBold', 7.3)
        c.drawString(44, A4[1] - 84, kicker)
        c.setStrokeColor(colors.HexColor('#D5E1DA'))
        c.line(44, 32, A4[0] - 44, 32)
        c.setFillColor(MUTED)
        c.setFont('Guide', 7)
        c.drawString(44, 20, 'Code actuel + procédures proposées explicitement signalées')
        c.drawRightString(A4[0] - 44, 20, f'{index + 1} / {len(PAGES)}')

    story = []
    for page_index, (_title, _kicker, blocks) in enumerate(PAGES):
        if page_index:
            story.append(PageBreak())
        for kind, value in blocks:
            if kind in ('p', 'lead', 'h', 'note'):
                story.append(paragraph(value, {'p': 'body', 'h': 'heading'}.get(kind, kind)))
            elif kind == 'code':
                story.append(Preformatted(value, styles['code']))
            elif kind == 'diagram':
                story.append(ArchitectureDiagram(width))
                story.append(Spacer(1, 5))
            elif kind == 'steps':
                for number, text in enumerate(value, 1):
                    step = Table([[paragraph(str(number), 'lead'), paragraph(text)]], colWidths=[21, width - 21])
                    step.setStyle(TableStyle([('VALIGN', (0, 0), (-1, -1), 'TOP'),
                                              ('LEFTPADDING', (0, 0), (-1, -1), 0),
                                              ('RIGHTPADDING', (0, 0), (-1, -1), 3),
                                              ('TOPPADDING', (0, 0), (-1, -1), 1),
                                              ('BOTTOMPADDING', (0, 0), (-1, -1), 4)]))
                    story.append(step)
            elif kind == 'table':
                headers, rows = value
                data = [[paragraph(cell, 'tablehead') for cell in headers]]
                data += [[paragraph(cell, 'cell') for cell in row] for row in rows]
                widths = [width * .32, width * .68] if len(headers) == 2 else [width * .28] + [width * .24] * 3
                table = Table(data, colWidths=widths, hAlign='LEFT', repeatRows=1)
                table.setStyle(TableStyle([
                    ('BACKGROUND', (0, 0), (-1, 0), GREEN),
                    ('ROWBACKGROUNDS', (0, 1), (-1, -1), [PALE, colors.white]),
                    ('VALIGN', (0, 0), (-1, -1), 'TOP'),
                    ('LEFTPADDING', (0, 0), (-1, -1), 8),
                    ('RIGHTPADDING', (0, 0), (-1, -1), 8),
                    ('TOPPADDING', (0, 0), (-1, -1), 6),
                    ('BOTTOMPADDING', (0, 0), (-1, -1), 6),
                ]))
                story.extend([table, Spacer(1, 9)])
            elif kind == 'links':
                for label, url in value:
                    story.append(Paragraph(f'<a href="{escape(url, quote=True)}" color="#146653">{escape(label)}</a>', styles['body']))
    doc.build(story, onFirstPage=decorate, onLaterPages=decorate)
    print(output)


if __name__ == '__main__':
    parser = ArgumentParser(description=__doc__)
    parser.add_argument('--output', type=Path, default=ROOT / 'output/pdf/BlackClover_Guide_Developpement.pdf')
    build(parser.parse_args().output)
