package com.blackclover.mod.combat;

/**
 * Une technique de melee decrite comme une donnee : le joueur et tous les PNJ l'executent par le meme
 * {@link CombatEngine}. Un coup de combo, une technique au clavier ou un art a venir partagent ce format ;
 * seule la variante magique d'un personnage s'y ajoutera, sans nouvelle classe.
 *
 * <p>Le temps d'un coup suit trois temps (voir {@code docs/guides/GUIDE_02_COMBAT_DYNAMIQUE.md}, section 3.3) :
 * l'anticipation jusqu'au contact, la sortie qui finit sur une pose tenue {@code hold} ticks, puis le retour
 * en garde. {@code ticks} couvre l'anticipation, la sortie et le retour ; la pose tenue s'y ajoute. Un coup
 * enchaine dans le combo coupe sa sortie peu apres le contact ({@code [combat] recoveryCancelTicks}) : la
 * pose tenue ne se voit que lorsqu'on s'arrete, ce qui donne le contraste rafale, puis arret net.</p>
 *
 * @param animation nom du clip, {@code animation.combat.<style>.<animation>}
 * @param ticks     budget du mouvement, pose tenue exclue
 * @param contacts  ticks de contact depuis le debut du coup ; le premier est l'impact principal
 * @param hold      ticks de pose tenue apres la sortie
 * @param damage    degats de base
 * @param reach     portee horizontale, en blocs
 * @param halfAngle demi-angle du cone de frappe, en degres
 * @param verticalReach ecart vertical tolere avec la cible, en blocs
 * @param knockback recul inflige
 * @param lift      projection verticale de la cible
 * @param advance   avancee du corps pendant l'anticipation, en blocs, appliquee par le serveur
 * @param targets   cibles touchees au plus par contact
 * @param posture   posture infligee par contact, voir {@link CombatPosture}
 */
public record Technique(String animation, int ticks, int[] contacts, int hold, double damage, double reach,
                        double halfAngle, double verticalReach, double knockback, double lift, double advance,
                        int targets, double posture) {

    public Technique {
        if (ticks < 3 || contacts.length == 0 || hold < 0 || targets < 1 || posture < 0) {
            throw new IllegalArgumentException("Technique invalide : " + animation);
        }
        int previous = 0;
        for (int contact : contacts) {
            if (contact <= previous || contact >= ticks) throw new IllegalArgumentException("Contacts invalides : " + animation);
            previous = contact;
        }
        contacts = contacts.clone();
    }

    /** Coup de combo au sol : un seul contact, une seule cible sauf mention contraire. */
    static Technique strike(String animation, int ticks, int contact, int hold, double damage, double reach,
                            double halfAngle, double knockback, double advance, double posture) {
        return new Technique(animation, ticks, new int[]{contact}, hold, damage, reach, halfAngle, 1.45,
                knockback, 0, advance, 1, posture);
    }

    Technique sweeping(int count) {
        return new Technique(animation, ticks, contacts, hold, damage, reach, halfAngle, verticalReach, knockback,
                lift, advance, count, posture);
    }

    public int impactTick() { return contacts[0]; }

    public int contactCount() { return contacts.length; }

    public int contact(int index) { return contacts[index]; }

    /** Duree totale du coup, pose tenue comprise. */
    public int duration() { return ticks + hold; }
}
