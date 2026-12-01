package org.Cry_Legende.sHOfflineGrowth;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Material;
import org.bukkit.TreeType;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Tadpole;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Réglages lus dans config.yml (une clé absente du fichier du serveur prend la valeur du config.yml du jar).
 * Immuables : un rechargement en construit de nouveaux et les remplace d'un coup, les fils de monde voient l'ancienne
 * ou la nouvelle version, jamais un mélange.
 *
 * @param mondes   noms des mondes actifs, en minuscules
 * @param minutes  durée de pousse complète de chaque plante active (les plantes à -1 sont absentes)
 * @param actives  par bloc (rang du matériau) : son espèce si sa plante est active, sinon null
 * @param bebes    durée pour qu'un bébé devienne adulte, par entité (les entités à -1 sont absentes)
 */
record Reglages(
        Set<String> mondes,
        long absenceMs,
        long tempsParTickNs,
        boolean physique,
        boolean evenements,
        Map<Material, Integer> minutes,
        Especes.Espece[] actives,
        int hauteurColonne,
        int hauteurBambou,
        int fruitPourcentage,
        Set<Material> solsFruit,
        Map<Material, Arbres> arbres,
        Map<EntityType, Integer> bebes,
        int reproductionMinutes,
        int laineMinutes,
        List<String> avertissements
) {

    /** Arbres d'une pousse : seule et en carré de quatre (null quand le type n'en donne pas). */
    record Arbres(TreeType seul, TreeType carre) {
    }

    static final int AUCUNE = -1;

    boolean monde(String nom) {
        return mondes.contains(nom.toLowerCase(Locale.ROOT));
    }

    /** Durée de la plante en minutes, ou -1 si elle ne pousse pas hors chargement. */
    int minutes(Material cle) {
        Integer m = minutes.get(cle);
        return m == null ? AUCUNE : m;
    }

    /** L'espèce du bloc si c'est une plante active, sinon null : une seule lecture de tableau par bloc parcouru. */
    Especes.Espece espece(Material bloc) {
        return actives[bloc.ordinal()];
    }

    int bebe(EntityType type) {
        Integer m = bebes.get(type);
        return m == null ? AUCUNE : m;
    }

    /** Lit config.yml ; les valeurs inconnues sont ignorées et rapportées dans {@link #avertissements()}. */
    static Reglages lire(YamlConfiguration config) {
        List<String> avert = new ArrayList<>();

        Set<String> mondes = new HashSet<>();
        for (String m : config.getStringList("mondes")) {
            mondes.add(m.toLowerCase(Locale.ROOT));
        }

        long absence = Math.max(0, config.getLong("rattrapage.absence-minimum-secondes")) * 1000L;
        double tick = config.getDouble("rattrapage.temps-par-tick-ms");
        if (tick < 0.1) {
            avert.add("rattrapage.temps-par-tick-ms trop petit (" + tick + "), 0.1 ms utilisé");
            tick = 0.1;
        }
        boolean physique = config.getBoolean("rattrapage.physique");
        boolean evenements = config.getBoolean("rattrapage.evenements");

        Map<Material, Integer> minutes = new EnumMap<>(Material.class);
        ConfigurationSection plantes = config.getConfigurationSection("plantes");
        if (plantes != null) {
            for (String cle : plantes.getKeys(false)) {
                Material m = Material.matchMaterial(cle);
                if (m == null || !Especes.cles().containsKey(m)) {
                    avert.add("plantes." + cle + " n'est pas une plante connue");
                    continue;
                }
                if (!plantes.isInt(cle)) {
                    avert.add("plantes." + cle + " doit être un nombre de minutes");
                    continue;
                }
                int v = plantes.getInt(cle);
                if (v >= 0) {
                    minutes.put(m, v);
                }
            }
        }
        Especes.Espece[] actives = Especes.actives(minutes.keySet());

        int colonne = config.getInt("colonnes.hauteur-max");
        if (colonne < 2) {
            avert.add("colonnes.hauteur-max doit valoir au moins 2, 2 utilisé");
            colonne = 2;
        }
        int bambou = config.getInt("bambou.hauteur-max");
        if (bambou < 2) {
            avert.add("bambou.hauteur-max doit valoir au moins 2, 2 utilisé");
            bambou = 2;
        }
        int fruit = Math.max(0, config.getInt("tiges.fruit-pourcentage"));
        Set<Material> sols = EnumSet.noneOf(Material.class);
        for (String s : config.getStringList("tiges.sols-fruit")) {
            Material m = Material.matchMaterial(s);
            if (m == null || !m.isBlock()) {
                avert.add("tiges.sols-fruit, " + s + " n'est pas un bloc");
            } else {
                sols.add(m);
            }
        }

        Map<Material, Arbres> arbres = new EnumMap<>(Material.class);
        ConfigurationSection sa = config.getConfigurationSection("arbres");
        if (sa != null) {
            for (String cle : sa.getKeys(false)) {
                Material m = Material.matchMaterial(cle);
                if (m == null || Especes.cles().get(m) != Especes.Sorte.ARBRE) {
                    avert.add("arbres." + cle + " n'est pas une pousse d'arbre");
                    continue;
                }
                TreeType seul = arbre(sa.getString(cle + ".arbre"), "arbres." + cle + ".arbre", avert);
                TreeType carre = arbre(sa.getString(cle + ".arbre-2x2"), "arbres." + cle + ".arbre-2x2", avert);
                if (seul != null || carre != null) {
                    arbres.put(m, new Arbres(seul, carre));
                }
            }
        }

        Map<EntityType, Integer> bebes = new EnumMap<>(EntityType.class);
        ConfigurationSection sb = config.getConfigurationSection("animaux.bebes");
        if (sb != null) {
            for (String cle : sb.getKeys(false)) {
                EntityType t = entite(cle);
                if (t == null) {
                    avert.add("animaux.bebes." + cle + " n'est pas une entité qui grandit");
                    continue;
                }
                int v = sb.getInt(cle, AUCUNE);
                if (v >= 0) {
                    bebes.put(t, v);
                }
            }
        }
        int reproduction = config.getInt("animaux.reproduction-minutes");
        int laine = config.getInt("animaux.laine-minutes");

        return new Reglages(Collections.unmodifiableSet(mondes), absence, (long) (tick * 1_000_000L), physique,
                evenements, Collections.unmodifiableMap(minutes), actives, colonne, bambou, fruit,
                Collections.unmodifiableSet(sols), Collections.unmodifiableMap(arbres),
                Collections.unmodifiableMap(bebes), reproduction, laine, List.copyOf(avert));
    }

    private static TreeType arbre(String nom, String chemin, List<String> avert) {
        if (nom == null || nom.isBlank()) {
            return null;
        }
        try {
            return TreeType.valueOf(nom.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            avert.add(chemin + ", " + nom + " n'est pas un type d'arbre");
            return null;
        }
    }

    /** Une entité du registre du jeu (« COW », « cow » ou « minecraft:cow ») qui a un âge de bébé. */
    private static EntityType entite(String nom) {
        EntityType t = NomsJeu.chercher(RegistryAccess.registryAccess().getRegistry(RegistryKey.ENTITY_TYPE), nom,
                null, null, "créature");
        if (t == null) {
            return null;
        }
        Class<?> c = t.getEntityClass();
        if (c == null || !(Ageable.class.isAssignableFrom(c) || Tadpole.class.isAssignableFrom(c))) {
            return null;
        }
        return t;
    }
}
