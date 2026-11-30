package org.Cry_Legende.sHOfflineGrowth;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

/**
 * Chunks quittés avant l'installation du plugin, lus une fois dans reprise.txt : une ligne « monde x z heure » par
 * chunk qui avait des plantes, l'heure étant celle de son dernier déchargement (millisecondes depuis 1970). Au premier
 * chargement d'un de ces chunks, cette heure sert de départ au rattrapage et la ligne disparaît. Le fichier est
 * réécrit de temps en temps avec les lignes restantes, et supprimé quand il n'en reste plus.
 */
final class Reprise {

    private final Path fichier;
    private final Logger log;
    private final ConcurrentHashMap<String, ConcurrentHashMap<Long, Long>> parMonde = new ConcurrentHashMap<>();
    private final AtomicInteger restant = new AtomicInteger();
    private volatile boolean modifiee;

    Reprise(Path fichier, Logger log) {
        this.fichier = fichier;
        this.log = log;
    }

    void charger() {
        if (!Files.exists(fichier)) {
            return;
        }
        int lues = 0;
        int ignorees = 0;
        try {
            for (String ligne : Files.readAllLines(fichier, StandardCharsets.UTF_8)) {
                ligne = ligne.strip();
                if (ligne.isEmpty() || ligne.startsWith("#")) {
                    continue;
                }
                String[] p = ligne.split("\\s+");
                try {
                    if (p.length != 4) {
                        throw new NumberFormatException();
                    }
                    ajouter(p[0], Integer.parseInt(p[1]), Integer.parseInt(p[2]), Long.parseLong(p[3]));
                    lues++;
                } catch (NumberFormatException e) {
                    ignorees++;
                }
            }
        } catch (IOException e) {
            log.warning("reprise.txt illisible, " + e.getMessage());
            return;
        }
        log.info(lues + " chunk(s) de reprise.txt à rattraper à leur prochain chargement"
                + (ignorees > 0 ? ", " + ignorees + " ligne(s) illisible(s) ignorée(s)" : "") + ".");
    }

    private void ajouter(String monde, int x, int z, long heure) {
        Long avant = parMonde.computeIfAbsent(monde.toLowerCase(Locale.ROOT), k -> new ConcurrentHashMap<>())
                .put(Rattrapage.cle(x, z), heure);
        if (avant == null) {
            restant.incrementAndGet();
        }
    }

    /** Fil du monde : l'heure de départ du chunk s'il est dans la reprise (et l'en retire), sinon null. */
    Long prendre(String monde, int x, int z) {
        if (restant.get() == 0) {
            return null;
        }
        Map<Long, Long> m = parMonde.get(monde.toLowerCase(Locale.ROOT));
        if (m == null) {
            return null;
        }
        Long heure = m.remove(Rattrapage.cle(x, z));
        if (heure != null) {
            restant.decrementAndGet();
            modifiee = true;
        }
        return heure;
    }

    int restant() {
        return restant.get();
    }

    /** Réécrit le fichier avec les chunks restants, ou le supprime s'il n'en reste plus. */
    synchronized void sauver() {
        if (!modifiee) {
            return;
        }
        modifiee = false;
        try {
            if (restant.get() == 0) {
                if (Files.deleteIfExists(fichier)) {
                    log.info("Tous les chunks de reprise.txt ont été revus, fichier supprimé.");
                }
                return;
            }
            Path temp = fichier.resolveSibling(fichier.getFileName() + ".tmp");
            try (BufferedWriter w = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                w.write("# Chunks à rattraper à leur prochain chargement, une ligne monde x z heure (départ en ms)\n");
                for (Map.Entry<String, ConcurrentHashMap<Long, Long>> monde : parMonde.entrySet()) {
                    for (Map.Entry<Long, Long> e : monde.getValue().entrySet()) {
                        long cle = e.getKey();
                        w.write(monde.getKey() + " " + (int) cle + " " + (int) (cle >> 32) + " " + e.getValue() + "\n");
                    }
                }
            }
            Files.move(temp, fichier, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            modifiee = true;
            log.warning("reprise.txt pas réécrit, " + e.getMessage());
        }
    }
}
