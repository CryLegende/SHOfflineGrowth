package org.Cry_Legende.sHOfflineGrowth;

import org.bukkit.Material;
import org.bukkit.TreeType;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Hangable;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.type.Bamboo;
import org.bukkit.block.data.type.CaveVinesPlant;
import org.bukkit.block.data.type.PitcherCrop;
import org.bukkit.block.data.type.Sapling;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.world.StructureGrowEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/**
 * Fait pousser une tête de plante selon le temps passé hors chargement. Appelé seulement depuis le fil du serveur,
 * entre deux ticks de mondes, sur un chunk chargé : aucun fil de région ne touche ces blocs en même temps.
 * <p>
 * Le nombre de stades gagnés suit la durée réglée : temps passé (en minutes, secondes entières) × stades ÷ durée. La
 * partie après la virgule est une chance de gagner un stade de plus. Chaque changement passe par l'événement que le
 * jeu lance pour la même pousse (BlockGrowEvent, BlockSpreadEvent, StructureGrowEvent) : une protection ou un réglage
 * d'île peut l'annuler, et le niveau d'île compte les nouveaux blocs.
 */
final class Pousse {

    enum Resultat {
        /** Rien à faire (déjà mûre, plus de place, pousse annulée). */
        RIEN,
        /** La plante a poussé. */
        FAIT
    }

    private static final BlockFace[] HORIZONTALES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};
    /** Coin nord-ouest des quatre carrés 2x2 qui contiennent une pousse, en décalage x, z depuis cette pousse. */
    private static final int[][] COINS = {{0, -1}, {-1, -1}, {-1, 0}, {0, 0}};
    private static final java.util.Set<Material> MOUSSE_PALE = java.util.EnumSet.of(Material.PALE_MOSS_BLOCK,
            Material.PALE_MOSS_CARPET, Material.PALE_HANGING_MOSS);
    /** Une sarracénie occupe deux blocs à partir de ce stade. */
    private static final int SARRACENIE_DOUBLE = 3;

    private final Compteurs compteurs;

    Pousse(Compteurs compteurs) {
        this.compteurs = compteurs;
    }

    Resultat pousser(Block b, long ecoule, Reglages r) {
        BlockData d = b.getBlockData();
        Material m = d.getMaterial();
        Especes.Espece e = Especes.de(m);
        if (e == null || !e.tete()) {
            return Resultat.RIEN;
        }
        int minutes = r.minutes(e.cle());
        if (minutes < 0) {
            return Resultat.RIEN;
        }
        Random h = ThreadLocalRandom.current();
        return switch (e.sorte()) {
            case CULTURE -> culture(b, d, m, ecoule, minutes, r, h);
            case COLONNE -> colonne(b, m, ecoule, minutes, r, h);
            case BAMBOU -> bambou(b, ecoule, minutes, r, h);
            case LIANE -> liane(b, d, m, ecoule, minutes, r, h);
            case TIGE -> tige(b, d, m, ecoule, minutes, r, h);
            case ARBRE -> arbre(b, d, m, ecoule, minutes, r, h);
        };
    }

    /**
     * Stades gagnés en {@code ecoule} millisecondes pour une plante qui en a {@code total} en {@code minutes}.
     * Durée 0 : tout de suite au dernier stade.
     */
    static int etapes(long ecoule, int total, double minutes, Random h) {
        if (total <= 0 || ecoule <= 0) {
            return 0;
        }
        if (minutes <= 0) {
            return total;
        }
        double s = (ecoule / 1000L) / 60.0 * total / minutes;
        if (s >= total) {
            return total;
        }
        int n = (int) s;
        if (h.nextDouble() < s - n) {
            n++;
        }
        return n;
    }

    // ---------------------------------------------------------------- cultures

    private Resultat culture(Block b, BlockData d, Material m, long ecoule, int minutes, Reglages r, Random h) {
        if (!(d instanceof Ageable a)) {
            return Resultat.RIEN;
        }
        if (d instanceof PitcherCrop p) {
            return sarracenie(b, p, ecoule, minutes, r, h);
        }
        // La fleur-torche a deux stades de culture, puis devient une fleur : un stade de plus que son âge maximum.
        boolean fleur = m == Material.TORCHFLOWER_CROP;
        int max = a.getMaximumAge() + (fleur ? 1 : 0);
        int age = a.getAge();
        if (age >= max) {
            return Resultat.RIEN;
        }
        int cible = Math.min(max, age + etapes(ecoule, max, minutes, h));
        if (cible <= age) {
            return Resultat.RIEN;
        }
        BlockData suite;
        if (fleur && cible == max) {
            suite = Material.TORCHFLOWER.createBlockData();
        } else {
            Ageable c = (Ageable) a.clone();
            c.setAge(cible);
            suite = c;
        }
        if (!grandir(b, suite, r)) {
            return Resultat.RIEN;
        }
        compteurs.cultures.increment();
        return Resultat.FAIT;
    }

    private Resultat sarracenie(Block b, PitcherCrop p, long ecoule, int minutes, Reglages r, Random h) {
        if (p.getHalf() != Bisected.Half.BOTTOM) {
            return Resultat.RIEN;
        }
        int max = p.getMaximumAge();
        int age = p.getAge();
        if (age >= max) {
            return Resultat.RIEN;
        }
        int cible = Math.min(max, age + etapes(ecoule, max, minutes, h));
        Block haut = b.getRelative(BlockFace.UP);
        if (cible >= SARRACENIE_DOUBLE && age < SARRACENIE_DOUBLE
                && (haut.getY() >= b.getWorld().getMaxHeight() || !haut.getType().isAir())) {
            cible = SARRACENIE_DOUBLE - 1;
        }
        if (cible <= age) {
            return Resultat.RIEN;
        }
        PitcherCrop bas = (PitcherCrop) p.clone();
        bas.setAge(cible);
        if (!grandir(b, bas, r)) {
            return Resultat.RIEN;
        }
        if (cible >= SARRACENIE_DOUBLE) {
            PitcherCrop dessus = (PitcherCrop) bas.clone();
            dessus.setHalf(Bisected.Half.TOP);
            haut.setBlockData(dessus, r.physique());
        }
        compteurs.cultures.increment();
        return Resultat.FAIT;
    }

    // ---------------------------------------------------------------- cannes à sucre et cactus

    private Resultat colonne(Block b, Material m, long ecoule, int minutes, Reglages r, Random h) {
        if (b.getRelative(BlockFace.DOWN).getType() == m) {
            return Resultat.RIEN;
        }
        int hauteurMax = r.hauteurColonne();
        int maxY = b.getWorld().getMaxHeight();
        int hauteur = 1;
        Block haut = b;
        while (hauteur < hauteurMax) {
            Block dessus = haut.getRelative(BlockFace.UP);
            if (dessus.getType() != m) {
                break;
            }
            haut = dessus;
            hauteur++;
        }
        int max = hauteurMax - 1;
        int etape = hauteur - 1;
        if (etape >= max) {
            return Resultat.RIEN;
        }
        int cible = Math.min(max, etape + etapes(ecoule, max, minutes, h));
        BlockData bloc = m.createBlockData();
        int poses = 0;
        for (int i = etape; i < cible; i++) {
            Block place = haut.getRelative(BlockFace.UP);
            if (place.getY() >= maxY || !place.getType().isAir()) {
                break;
            }
            if (m == Material.CACTUS && !cactusLibre(place)) {
                break;
            }
            if (!grandir(place, bloc, r)) {
                break;
            }
            haut = place;
            poses++;
        }
        if (poses == 0) {
            return Resultat.RIEN;
        }
        compteurs.colonnes.increment();
        return Resultat.FAIT;
    }

    /** Un cactus casse s'il touche un bloc : la case doit être entourée d'air (un chunk déchargé compte comme plein). */
    private static boolean cactusLibre(Block place) {
        World w = place.getWorld();
        for (BlockFace f : HORIZONTALES) {
            int x = place.getX() + f.getModX();
            int z = place.getZ() + f.getModZ();
            if (!w.isChunkLoaded(x >> 4, z >> 4) || !w.getBlockAt(x, place.getY(), z).getType().isAir()) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- bambou

    private Resultat bambou(Block b, long ecoule, int minutes, Reglages r, Random h) {
        Material dessous = b.getRelative(BlockFace.DOWN).getType();
        if (dessous == Material.BAMBOO || dessous == Material.BAMBOO_SAPLING) {
            return Resultat.RIEN;
        }
        int max = r.hauteurBambou() - 1;
        int maxY = b.getWorld().getMaxHeight();
        int n = 0;
        while (n < max && b.getRelative(0, n + 1, 0).getType() == Material.BAMBOO) {
            n++;
        }
        if (n >= max) {
            return Resultat.RIEN;
        }
        int cible = Math.min(max, n + etapes(ecoule, max, minutes, h));
        int libres = 0;
        while (n + libres < cible) {
            Block place = b.getRelative(0, n + libres + 1, 0);
            if (place.getY() >= maxY || !place.getType().isAir()) {
                break;
            }
            libres++;
        }
        if (libres == 0) {
            return Resultat.RIEN;
        }
        int[][] motif = motifBambou(n + libres);
        int total = n;
        for (int i = n + 1; i <= n + libres; i++) {
            if (!etendre(b.getRelative(0, i, 0), b.getRelative(0, i - 1, 0), bambou(null, motif[i]), r)) {
                break;
            }
            total = i;
        }
        if (total == n) {
            return Resultat.RIEN;
        }
        // Feuilles et épaisseur de toute la tige selon sa nouvelle hauteur (la base passe de pousse à bambou).
        int[][] fin = motifBambou(total);
        for (int i = 0; i <= total; i++) {
            Block c = b.getRelative(0, i, 0);
            BlockData actuel = c.getBlockData();
            BlockData voulu = bambou(actuel instanceof Bamboo bb ? bb : null, fin[i]);
            if (!actuel.equals(voulu)) {
                c.setBlockData(voulu, false);
            }
        }
        compteurs.bambous.increment();
        return Resultat.FAIT;
    }

    private static Bamboo bambou(Bamboo base, int[] ageFeuilles) {
        Bamboo d = base != null ? (Bamboo) base.clone() : (Bamboo) Material.BAMBOO.createBlockData();
        d.setAge(ageFeuilles[0]);
        d.setLeaves(Bamboo.Leaves.values()[ageFeuilles[1]]);
        return d;
    }

    /**
     * Aspect d'un bambou de {@code n} blocs au-dessus de sa base, du bas vers le haut : {épaisseur, feuilles} pour
     * chacun des n + 1 blocs (feuilles 0 aucune, 1 petites, 2 grandes). Les trois blocs du haut portent les feuilles,
     * la tige s'épaissit à partir de 4 blocs.
     */
    static int[][] motifBambou(int n) {
        int[][] m = new int[n + 1][];
        switch (n) {
            case 0 -> m[0] = new int[]{0, 0};
            case 1 -> {
                m[0] = new int[]{0, 0};
                m[1] = new int[]{0, 1};
            }
            case 2 -> {
                m[0] = new int[]{0, 0};
                m[1] = new int[]{0, 1};
                m[2] = new int[]{0, 1};
            }
            case 3 -> {
                m[0] = new int[]{0, 0};
                m[1] = new int[]{0, 1};
                m[2] = new int[]{1, 1};
                m[3] = new int[]{1, 2};
            }
            case 4 -> {
                m[0] = new int[]{0, 0};
                m[1] = new int[]{0, 0};
                m[2] = new int[]{1, 1};
                m[3] = new int[]{1, 2};
                m[4] = new int[]{1, 2};
            }
            default -> {
                for (int i = 0; i < n - 2; i++) {
                    m[i] = new int[]{1, 0};
                }
                m[n - 2] = new int[]{1, 1};
                m[n - 1] = new int[]{1, 2};
                m[n] = new int[]{1, 2};
            }
        }
        return m;
    }

    // ---------------------------------------------------------------- lianes et algues

    private Resultat liane(Block b, BlockData d, Material m, long ecoule, int minutes, Reglages r, Random h) {
        if (!(d instanceof Ageable a)) {
            return Resultat.RIEN;
        }
        Especes.Liane l = Especes.liane(m);
        int max = a.getMaximumAge();
        int age = a.getAge();
        if (age >= max) {
            return Resultat.RIEN;
        }
        int cible = Math.min(max, age + etapes(ecoule, max, minutes, h));
        World w = b.getWorld();
        int minY = w.getMinHeight();
        int maxY = w.getMaxHeight();
        Block tete = b;
        BlockData teteData = d;
        int pousses = 0;
        for (int nouvelAge = age + 1; nouvelAge <= cible; nouvelAge++) {
            Block suivant = tete.getRelative(l.sens());
            if (suivant.getY() < minY || suivant.getY() >= maxY || !milieu(suivant.getBlockData(), l)) {
                break;
            }
            Ageable nouvelle = (Ageable) m.createBlockData();
            nouvelle.setAge(nouvelAge);
            if (!etendre(suivant, tete, nouvelle, r)) {
                break;
            }
            // Avec la physique, le jeu a déjà changé l'ancienne tête en corps ; sinon on le fait ici.
            if (tete.getType() == m) {
                tete.setBlockData(corps(teteData, l), r.physique());
            }
            tete = suivant;
            teteData = nouvelle;
            pousses++;
        }
        if (pousses == 0) {
            return Resultat.RIEN;
        }
        compteurs.lianes.increment();
        return Resultat.FAIT;
    }

    private static BlockData corps(BlockData tete, Especes.Liane l) {
        BlockData c = l.corps().createBlockData();
        if (c instanceof CaveVinesPlant corps && tete instanceof CaveVinesPlant baies) {
            corps.setBerries(baies.hasBerries());
        }
        return c;
    }

    /**
     * La case où une liane peut avancer : de l'air, ou pour les algues de l'eau pleine, comme en jeu (une source,
     * niveau 0, ou de l'eau qui tombe, niveaux 8 et plus).
     */
    static boolean milieu(BlockData d, Especes.Liane l) {
        if (!l.eau()) {
            return d.getMaterial().isAir();
        }
        return d.getMaterial() == Material.WATER && d instanceof Levelled lv
                && (lv.getLevel() == 0 || lv.getLevel() >= 8);
    }

    // ---------------------------------------------------------------- tiges de pastèque et de citrouille

    private Resultat tige(Block b, BlockData d, Material m, long ecoule, int minutes, Reglages r, Random h) {
        if (!(d instanceof Ageable a)) {
            return Resultat.RIEN;
        }
        Especes.Tige t = Especes.tige(m);
        int max = a.getMaximumAge();
        int age = a.getAge();
        boolean fait = false;
        long reste = ecoule;
        if (age < max) {
            int cible = Math.min(max, age + etapes(ecoule, max, minutes, h));
            if (cible > age) {
                Ageable c = (Ageable) a.clone();
                c.setAge(cible);
                if (!grandir(b, c, r)) {
                    return Resultat.RIEN;
                }
                compteurs.tiges.increment();
                fait = true;
            }
            if (cible < max) {
                return fait ? Resultat.FAIT : Resultat.RIEN;
            }
            // Le temps qui reste après avoir mûri sert au fruit.
            reste = ecoule - (long) ((max - age) * (minutes * 60_000.0) / max);
        }
        double minutesFruit = minutes * r.fruitPourcentage() / 100.0;
        if (etapes(reste, 1, minutesFruit, h) < 1) {
            return fait ? Resultat.FAIT : Resultat.RIEN;
        }
        World w = b.getWorld();
        List<BlockFace> libres = new ArrayList<>(4);
        for (BlockFace f : HORIZONTALES) {
            int x = b.getX() + f.getModX();
            int z = b.getZ() + f.getModZ();
            if (!w.isChunkLoaded(x >> 4, z >> 4)) {
                continue;
            }
            Block place = w.getBlockAt(x, b.getY(), z);
            if (place.getType().isAir() && r.solsFruit().contains(place.getRelative(BlockFace.DOWN).getType())) {
                libres.add(f);
            }
        }
        if (libres.isEmpty()) {
            return fait ? Resultat.FAIT : Resultat.RIEN;
        }
        BlockFace f = libres.get(h.nextInt(libres.size()));
        if (!grandir(b.getRelative(f), t.fruit().createBlockData(), r)) {
            return fait ? Resultat.FAIT : Resultat.RIEN;
        }
        Directional accrochee = (Directional) t.accrochee().createBlockData();
        accrochee.setFacing(f);
        b.setBlockData(accrochee, r.physique());
        compteurs.fruits.increment();
        return Resultat.FAIT;
    }

    // ---------------------------------------------------------------- pousses d'arbre

    private Resultat arbre(Block b, BlockData d, Material m, long ecoule, int minutes, Reglages r, Random h) {
        if (!(d instanceof Sapling s) || (d instanceof Hangable suspendue && suspendue.isHanging())) {
            return Resultat.RIEN;
        }
        int pret = s.getMaximumStage();
        int max = pret + 1;
        int stade = s.getStage();
        int cible = Math.min(max, stade + etapes(ecoule, max, minutes, h));
        if (cible <= stade) {
            return Resultat.RIEN;
        }
        if (cible < max) {
            return stade(b, s, cible) ? Resultat.FAIT : Resultat.RIEN;
        }
        Reglages.Arbres types = r.arbres().get(m);
        if (types == null) {
            return stade(b, s, pret) ? Resultat.FAIT : Resultat.RIEN;
        }
        // L'arbre déborde du chunk : sans ses voisins chargés, le serveur les chargerait pour le poser (le rattrapage
        // attend déjà les voisins, ceci ne sert que de garde).
        if (!voisinsCharges(b)) {
            return stade(b, s, pret) ? Resultat.FAIT : Resultat.RIEN;
        }
        if (types.carre() != null && carre(b, m, types.carre(), r, h)) {
            compteurs.arbres.increment();
            return Resultat.FAIT;
        }
        if (types.seul() != null && planter(b, List.of(b), types.seul(), r, h)) {
            compteurs.arbres.increment();
            return Resultat.FAIT;
        }
        return stade(b, s, pret) ? Resultat.FAIT : Resultat.RIEN;
    }

    private static boolean stade(Block b, Sapling s, int stade) {
        if (s.getStage() >= stade) {
            return false;
        }
        Sapling c = (Sapling) s.clone();
        c.setStage(stade);
        b.setBlockData(c, false);
        return true;
    }

    private static boolean voisinsCharges(Block b) {
        World w = b.getWorld();
        int cx = b.getX() >> 4;
        int cz = b.getZ() >> 4;
        for (int x = cx - 1; x <= cx + 1; x++) {
            for (int z = cz - 1; z <= cz + 1; z++) {
                if (!w.isChunkLoaded(x, z)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Essaie les quatre carrés 2x2 qui contiennent la pousse ; l'arbre part du coin nord-ouest, comme en jeu. */
    private static boolean carre(Block b, Material m, TreeType type, Reglages r, Random h) {
        for (int[] c : COINS) {
            Block coin = b.getRelative(c[0], 0, c[1]);
            List<Block> quatre = List.of(coin, coin.getRelative(1, 0, 0), coin.getRelative(0, 0, 1),
                    coin.getRelative(1, 0, 1));
            boolean pareilles = true;
            for (Block q : quatre) {
                BlockData qd = q.getBlockData();
                if (qd.getMaterial() != m || (qd instanceof Hangable suspendue && suspendue.isHanging())) {
                    pareilles = false;
                    break;
                }
            }
            if (pareilles && planter(coin, quatre, type, r, h)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Fait pousser l'arbre comme le jeu : les pousses sont retirées le temps de préparer l'arbre (il ne pousse que dans
     * des cases libres), l'arbre est préparé à part sans rien poser, les pousses reviennent, puis StructureGrowEvent
     * reçoit la liste des blocs. S'il n'est pas annulé, les blocs de l'arbre sont posés.
     * <p>
     * Le serveur ne sait pas préparer à part un arbre qui touche de l'eau : celui-là est posé directement, après un
     * StructureGrowEvent qui ne liste que ses pousses (une protection ou un réglage d'île peut toujours l'empêcher).
     */
    private static boolean planter(Block origine, List<Block> pousses, TreeType type, Reglages r, Random h) {
        World w = origine.getWorld();
        BlockData[] avant = new BlockData[pousses.size()];
        for (int i = 0; i < avant.length; i++) {
            avant[i] = pousses.get(i).getBlockData();
            pousses.get(i).setType(Material.AIR, false);
        }
        List<BlockState> etats = new ArrayList<>();
        boolean ok;
        boolean apart = true;
        try {
            ok = w.generateTree(origine.getLocation(), h, type, (Predicate<BlockState>) etat -> {
                etats.add(etat);
                return false;
            });
        } catch (UnsupportedOperationException e) {
            ok = false;
            apart = false;
        } finally {
            remettre(pousses, avant);
        }
        if (!apart) {
            return planterDirect(origine, pousses, avant, type, r, h);
        }
        if (!ok || etats.isEmpty()) {
            return false;
        }
        if (type == TreeType.PALE_OAK || type == TreeType.PALE_OAK_CREAKING) {
            // Le chêne pâle du serveur est celui de la génération du monde, avec sa mousse ; celui d'une pousse n'en a pas.
            etats.removeIf(etat -> MOUSSE_PALE.contains(etat.getType()));
        }
        if (r.evenements() && !new StructureGrowEvent(origine.getLocation(), type, false, null, etats).callEvent()) {
            return false;
        }
        for (BlockState etat : etats) {
            etat.update(true, r.physique());
        }
        return true;
    }

    private static boolean planterDirect(Block origine, List<Block> pousses, BlockData[] avant, TreeType type,
                                         Reglages r, Random h) {
        if (r.evenements()) {
            List<BlockState> liste = new ArrayList<>(pousses.size());
            for (Block p : pousses) {
                liste.add(p.getState());
            }
            if (!new StructureGrowEvent(origine.getLocation(), type, false, null, liste).callEvent()) {
                return false;
            }
        }
        for (Block p : pousses) {
            p.setType(Material.AIR, false);
        }
        boolean ok = false;
        try {
            ok = origine.getWorld().generateTree(origine.getLocation(), h, type);
        } finally {
            if (!ok) {
                remettre(pousses, avant);
            }
        }
        return ok;
    }

    private static void remettre(List<Block> pousses, BlockData[] avant) {
        for (int i = 0; i < avant.length; i++) {
            pousses.get(i).setBlockData(avant[i], false);
        }
    }

    // ---------------------------------------------------------------- événements

    /** Pose {@code suite} comme une pousse du jeu (BlockGrowEvent) ; faux si un plugin l'a annulée. */
    private static boolean grandir(Block bloc, BlockData suite, Reglages r) {
        if (!r.evenements()) {
            bloc.setBlockData(suite, r.physique());
            return true;
        }
        BlockState etat = bloc.getState();
        etat.setBlockData(suite);
        if (!new BlockGrowEvent(bloc, etat).callEvent()) {
            return false;
        }
        etat.update(true, r.physique());
        return true;
    }

    /** Pose {@code suite} comme une plante qui s'étend depuis {@code source} (BlockSpreadEvent), comme en jeu. */
    private static boolean etendre(Block bloc, Block source, BlockData suite, Reglages r) {
        if (!r.evenements()) {
            bloc.setBlockData(suite, r.physique());
            return true;
        }
        BlockState etat = bloc.getState();
        etat.setBlockData(suite);
        if (!new BlockSpreadEvent(bloc, source, etat).callEvent()) {
            return false;
        }
        etat.update(true, r.physique());
        return true;
    }
}
