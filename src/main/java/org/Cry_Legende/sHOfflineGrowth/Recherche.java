package org.Cry_Legende.sHOfflineGrowth;

import org.bukkit.ChunkSnapshot;
import org.bukkit.Material;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Hangable;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

/**
 * Recherche des plantes d'un chunk dans une copie de ses blocs, hors du fil du serveur. Seules les sections qui ne
 * sont pas vides sont parcourues. Le résultat donne les têtes de plantes qui peuvent encore pousser (positions
 * compactées) et le nombre de blocs de plantes actives, qui dit si le chunk reste suivi.
 */
final class Recherche {

    /**
     * @param candidats positions compactées des têtes qui peuvent encore pousser
     * @param plantes   blocs de plantes actives trouvés (têtes et corps)
     * @param detail    par plante : {blocs, têtes qui peuvent pousser}, seulement si demandé
     */
    record Trouvailles(int[] candidats, int plantes, Map<Material, int[]> detail) {
    }

    private Recherche() {
    }

    /** Position dans le chunk : y depuis le bas du monde sur 12 bits, puis x et z sur 4 bits. */
    static int compacter(int x, int hauteur, int z) {
        return (hauteur << 8) | (x << 4) | z;
    }

    static int x(int p) {
        return (p >> 4) & 15;
    }

    static int z(int p) {
        return p & 15;
    }

    static int hauteur(int p) {
        return p >>> 8;
    }

    static Trouvailles chercher(ChunkSnapshot s, int minY, int maxY, Reglages r, boolean detail) {
        int[] candidats = new int[64];
        int n = 0;
        int plantes = 0;
        Map<Material, int[]> parPlante = detail ? new EnumMap<>(Material.class) : null;
        int sections = (maxY - minY) >> 4;
        for (int si = 0; si < sections; si++) {
            if (s.isSectionEmpty(si)) {
                continue;
            }
            int y0 = minY + (si << 4);
            for (int dy = 0; dy < 16; dy++) {
                int y = y0 + dy;
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        Material m = s.getBlockType(x, y, z);
                        Especes.Espece e = Especes.de(m);
                        if (e == null || !r.active(e.cle())) {
                            continue;
                        }
                        plantes++;
                        boolean aFaire = e.tete() && aFaire(s, x, y, z, m, e, minY, maxY, r);
                        if (parPlante != null) {
                            int[] c = parPlante.computeIfAbsent(e.cle(), k -> new int[2]);
                            c[0]++;
                            if (aFaire) {
                                c[1]++;
                            }
                        }
                        if (aFaire) {
                            if (n == candidats.length) {
                                candidats = Arrays.copyOf(candidats, n * 2);
                            }
                            candidats[n++] = compacter(x, y - minY, z);
                        }
                    }
                }
            }
        }
        return new Trouvailles(Arrays.copyOf(candidats, n), plantes, parPlante);
    }

    /** Vrai si la tête peut encore pousser d'après la copie (la pousse revérifie tout sur le vrai bloc). */
    private static boolean aFaire(ChunkSnapshot s, int x, int y, int z, Material m, Especes.Espece e, int minY,
                                  int maxY, Reglages r) {
        switch (e.sorte()) {
            case CULTURE -> {
                BlockData d = s.getBlockData(x, y, z);
                if (!(d instanceof Ageable a)) {
                    return false;
                }
                if (d instanceof Bisected b && b.getHalf() == Bisected.Half.TOP) {
                    return false;
                }
                return m == Material.TORCHFLOWER_CROP || a.getAge() < a.getMaximumAge();
            }
            case COLONNE -> {
                if (y > minY && s.getBlockType(x, y - 1, z) == m) {
                    return false;
                }
                int h = 1;
                while (h < r.hauteurColonne() && y + h < maxY && s.getBlockType(x, y + h, z) == m) {
                    h++;
                }
                return h < r.hauteurColonne() && y + h < maxY && s.getBlockType(x, y + h, z).isAir();
            }
            case BAMBOU -> {
                if (y > minY) {
                    Material dessous = s.getBlockType(x, y - 1, z);
                    if (dessous == Material.BAMBOO || dessous == Material.BAMBOO_SAPLING) {
                        return false;
                    }
                }
                int max = r.hauteurBambou() - 1;
                int n = 0;
                while (n < max && y + n + 1 < maxY && s.getBlockType(x, y + n + 1, z) == Material.BAMBOO) {
                    n++;
                }
                int libre = y + n + 1;
                return n < max && libre < maxY && s.getBlockType(x, libre, z).isAir();
            }
            case LIANE -> {
                BlockData d = s.getBlockData(x, y, z);
                if (!(d instanceof Ageable a) || a.getAge() >= a.getMaximumAge()) {
                    return false;
                }
                Especes.Liane l = Especes.liane(m);
                int suivant = y + l.sens().getModY();
                return suivant >= minY && suivant < maxY && Pousse.milieu(s.getBlockData(x, suivant, z), l);
            }
            case TIGE -> {
                return true;
            }
            case ARBRE -> {
                return !(s.getBlockData(x, y, z) instanceof Hangable h && h.isHanging());
            }
        }
        return false;
    }
}
