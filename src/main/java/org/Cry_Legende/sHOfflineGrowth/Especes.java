package org.Cry_Legende.sHOfflineGrowth;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Les plantes que le plugin sait faire pousser, rangées par sorte de pousse. Chaque bloc est rattaché à la plante de
 * config.yml qui le règle (sa clé) : le corps d'une liane, une tige accrochée à son fruit ou une pousse de bambou
 * comptent pour leur plante. Seule la « tête » (le bloc à partir duquel la plante pousse) reçoit la pousse ; les autres
 * blocs disent seulement qu'un chunk contient des plantes à suivre.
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
        for (Material m : new Material[]{Material.WHEAT, Material.CARROTS, Material.POTATOES, Material.BEETROOTS,
                Material.NETHER_WART, Material.COCOA, Material.SWEET_BERRY_BUSH, Material.TORCHFLOWER_CROP,
                Material.PITCHER_CROP}) {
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

        tige(Material.MELON_STEM, Material.MELON, Material.ATTACHED_MELON_STEM);
        tige(Material.PUMPKIN_STEM, Material.PUMPKIN, Material.ATTACHED_PUMPKIN_STEM);

        for (Material m : new Material[]{Material.OAK_SAPLING, Material.SPRUCE_SAPLING, Material.BIRCH_SAPLING,
                Material.JUNGLE_SAPLING, Material.ACACIA_SAPLING, Material.DARK_OAK_SAPLING, Material.CHERRY_SAPLING,
                Material.PALE_OAK_SAPLING, Material.MANGROVE_PROPAGULE}) {
            tete(m, Sorte.ARBRE);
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
