package org.Cry_Legende.sHOfflineGrowth;

import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.type.Sapling;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Les plantes que le plugin sait faire pousser, rangées par sorte de pousse. Chaque bloc est rattaché à la plante de
 * config.yml qui le règle (sa clé) : le corps d'une liane, une tige accrochée à son fruit ou une pousse de bambou
 * comptent pour leur plante. Seule la « tête » (le bloc à partir duquel la plante pousse) reçoit la pousse ; les autres
 * blocs disent seulement qu'un chunk contient des plantes à suivre.
 * <p>
 * Les cultures et les pousses d'arbre viennent des listes du jeu (#crops et #saplings) : une nouvelle culture à âge ou
 * une nouvelle pousse d'une version future se règle dans config.yml sans toucher au code. Les plantes à pousse
 * particulière (colonnes, bambou, lianes, tiges) sont décrites ici.
 */
final class Especes {

    enum Sorte {
        /** Un âge qui monte jusqu'au dernier stade : blé, carottes, baies, cacao, verrues, fleur-torche, sarracénie. */
        CULTURE,
        /** Une colonne qui monte d'un bloc à la fois : canne à sucre, cactus. */
        COLONNE,
        /** Une colonne de bambou, avec ses feuilles et son épaisseur. */
        BAMBOU,
        /** Une liane dont la tête avance d'un bloc par stade : algues, lianes pleureuses, tordues, à baies lumineuses. */
        LIANE,
        /** Une tige de pastèque ou de citrouille : elle mûrit, puis fait pousser un fruit à côté d'elle. */
        TIGE,
        /** Une pousse d'arbre : deux stades, puis l'arbre. */
        ARBRE
    }

    /**
     * @param cle   la plante de config.yml qui règle ce bloc
     * @param tete  vrai pour le bloc qui reçoit la pousse
     */
    record Espece(Material cle, Sorte sorte, boolean tete) {
    }

    /** Une liane : sens de pousse, bloc du corps, et l'eau (algues) ou l'air (lianes) comme seul milieu possible. */
    record Liane(BlockFace sens, Material corps, boolean eau) {
    }

    /** Une tige : son fruit et la tige accrochée qu'elle devient quand le fruit pousse. */
    record Tige(Material fruit, Material accrochee) {
    }

    private static final Espece[] PAR_BLOC = new Espece[Material.values().length];
    private static final Map<Material, Liane> LIANES = new EnumMap<>(Material.class);
    private static final Map<Material, Tige> TIGES = new EnumMap<>(Material.class);
    private static final Map<Material, Sorte> CLES = new EnumMap<>(Material.class);

    static {
        tige(Material.MELON_STEM, Material.MELON, Material.ATTACHED_MELON_STEM);
        tige(Material.PUMPKIN_STEM, Material.PUMPKIN, Material.ATTACHED_PUMPKIN_STEM);
        // Cultures à âge : la liste #crops du jeu (sans les tiges, déjà décrites), plus celles qui n'en font pas partie.
        for (Material m : Tag.CROPS.getValues()) {
            if (!TIGES.containsKey(m) && m.createBlockData() instanceof Ageable) {
                tete(m, Sorte.CULTURE);
            }
        }
        for (Material m : new Material[]{Material.NETHER_WART, Material.COCOA, Material.SWEET_BERRY_BUSH}) {
            tete(m, Sorte.CULTURE);
        }
        tete(Material.SUGAR_CANE, Sorte.COLONNE);
        tete(Material.CACTUS, Sorte.COLONNE);

        tete(Material.BAMBOO, Sorte.BAMBOU);
        // Une pousse de bambou est la base d'un bambou à venir : elle reçoit la pousse comme une base de bambou.
        PAR_BLOC[Material.BAMBOO_SAPLING.ordinal()] = new Espece(Material.BAMBOO, Sorte.BAMBOU, true);

        liane(Material.KELP, Material.KELP_PLANT, BlockFace.UP, true);
        liane(Material.WEEPING_VINES, Material.WEEPING_VINES_PLANT, BlockFace.DOWN, false);
        liane(Material.TWISTING_VINES, Material.TWISTING_VINES_PLANT, BlockFace.UP, false);
        liane(Material.CAVE_VINES, Material.CAVE_VINES_PLANT, BlockFace.DOWN, false);

        // Pousses d'arbre : la liste #saplings du jeu, sans les azalées (elles ne poussent qu'à la poudre d'os).
        for (Material m : Tag.SAPLINGS.getValues()) {
            if (m.createBlockData() instanceof Sapling) {
                tete(m, Sorte.ARBRE);
            }
        }
    }

    private Especes() {
    }

    private static void tete(Material m, Sorte sorte) {
        PAR_BLOC[m.ordinal()] = new Espece(m, sorte, true);
        CLES.put(m, sorte);
    }

    private static void liane(Material tete, Material corps, BlockFace sens, boolean eau) {
        tete(tete, Sorte.LIANE);
        PAR_BLOC[corps.ordinal()] = new Espece(tete, Sorte.LIANE, false);
        LIANES.put(tete, new Liane(sens, corps, eau));
    }

    private static void tige(Material tige, Material fruit, Material accrochee) {
        tete(tige, Sorte.TIGE);
        PAR_BLOC[accrochee.ordinal()] = new Espece(tige, Sorte.TIGE, false);
        TIGES.put(tige, new Tige(fruit, accrochee));
    }

    /** L'espèce d'un bloc, ou null si ce n'est pas une plante connue. */
    static Espece de(Material bloc) {
        return PAR_BLOC[bloc.ordinal()];
    }

    /** Le tableau des espèces dont la plante est réglée dans config.yml, rangé comme {@link #de(Material)}. */
    static Espece[] actives(Collection<Material> cles) {
        Espece[] actives = new Espece[PAR_BLOC.length];
        for (int i = 0; i < PAR_BLOC.length; i++) {
            Espece e = PAR_BLOC[i];
            if (e != null && cles.contains(e.cle())) {
                actives[i] = e;
            }
        }
        return actives;
    }

    static Liane liane(Material tete) {
        return LIANES.get(tete);
    }

    static Tige tige(Material tete) {
        return TIGES.get(tete);
    }

    /** Les plantes réglables dans config.yml (clés de la section plantes), avec leur sorte. */
    static Map<Material, Sorte> cles() {
        return Collections.unmodifiableMap(CLES);
    }
}
