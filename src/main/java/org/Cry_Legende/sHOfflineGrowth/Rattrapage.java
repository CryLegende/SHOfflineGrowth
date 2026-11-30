package org.Cry_Legende.sHOfflineGrowth;

import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

/**
 * Les chunks à rattraper. Un chunk rechargé après une absence est copié par le fil de son monde, ses plantes sont
 * cherchées dans la copie par deux fils à part, puis la tâche du fil du serveur les fait pousser, quelques-unes par
 * tick dans la limite de temps réglée. Les ticks des mondes et cette tâche ne tournent jamais en même temps : la pousse
 * ne croise aucun fil de région.
 * <p>
 * Un chunk ne pousse que quand ses huit voisins sont chargés : une pousse prévient les blocs d'à côté et un arbre
 * déborde, ce qui sinon ferait charger les voisins de force (cas des chunks au bord de la vue d'un joueur). Il attend
 * ses voisins aussi longtemps qu'il faut. S'il se décharge avant d'avoir commencé à pousser, son absence est gardée en
 * entier pour son prochain chargement.
 * <p>
 * Les chunks où l'on vient de planter sont notés ici, puis marqués « plantes » par la tâche : les données d'un chunk ne
 * sont jamais écrites depuis plusieurs fils à la fois.
 */
final class Rattrapage implements Runnable {

    /** Un chunk à rattraper. */
    static final class Travail {
        final World monde;
        final int cx;
        final int cz;
        final long cle;
        /** Durée de l'absence au chargement, en millisecondes. */
        final long ecoule;
        volatile int[] candidats;
        /** Blocs de plantes trouvés par la recherche. */
        volatile int plantes;
        /** Une plante a été posée dans le chunk pendant le rattrapage. */
        volatile boolean ajoutee;
        /** Au moins une plante a déjà été traitée. */
        volatile boolean commence;
        volatile boolean annule;
        // Fil du serveur seulement
        int index;
        long prochainEssai;

        Travail(World monde, int cx, int cz, long ecoule) {
            this.monde = monde;
            this.cx = cx;
            this.cz = cz;
            this.cle = cle(cx, cz);
            this.ecoule = ecoule;
        }
    }

    /** Un chunk qui attend ses voisins est revu toutes les secondes. */
    private static final int ESSAI_TICKS = 20;

    private final SHOfflineGrowth plugin;
    private final Pousse pousse;
    private final Compteurs compteurs;
    private final ExecutorService recherche;
    private final ConcurrentHashMap<UUID, ConcurrentHashMap<Long, Travail>> enCours = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, Set<Long>> aMarquer = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<Travail> prets = new ConcurrentLinkedQueue<>();
    private final AtomicInteger enRecherche = new AtomicInteger();
    // Fil du serveur seulement
    private final ArrayDeque<Travail> enAttente = new ArrayDeque<>();
    private Travail courant;
    private long tick;
    private long erreurs;
    private BukkitTask tache;

    Rattrapage(SHOfflineGrowth plugin, Pousse pousse, Compteurs compteurs) {
        this.plugin = plugin;
        this.pousse = pousse;
        this.compteurs = compteurs;
        AtomicInteger numero = new AtomicInteger();
        this.recherche = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "SHOfflineGrowth-recherche-" + numero.incrementAndGet());
            t.setDaemon(true);
            t.setPriority(Thread.NORM_PRIORITY - 1);
            return t;
        });
    }

    static long cle(int cx, int cz) {
        return (cx & 0xffffffffL) | ((long) cz << 32);
    }

    void demarrer() {
        tache = plugin.getServer().getScheduler().runTaskTimer(plugin, this, 1L, 1L);
    }

    void arreter() {
        if (tache != null) {
            tache.cancel();
        }
        recherche.shutdownNow();
    }

    /** Fil du monde du chunk, au chargement : copie le chunk et lance la recherche de ses plantes. */
    void lancer(Chunk chunk, long ecoule, Reglages r) {
        World w = chunk.getWorld();
        Travail t = new Travail(w, chunk.getX(), chunk.getZ(), ecoule);
        ConcurrentHashMap<Long, Travail> m = enCours.computeIfAbsent(w.getUID(), k -> new ConcurrentHashMap<>());
        Travail ancien = m.put(t.cle, t);
        if (ancien != null) {
            ancien.annule = true;
        }
        ChunkSnapshot copie = chunk.getChunkSnapshot(false, false, false, false);
        int minY = w.getMinHeight();
        int maxY = w.getMaxHeight();
        enRecherche.incrementAndGet();
        try {
            recherche.execute(() -> {
                try {
                    Recherche.Trouvailles tr = Recherche.chercher(copie, minY, maxY, r, false);
                    t.plantes = tr.plantes();
                    t.candidats = tr.candidats();
                    if (!t.annule) {
                        prets.add(t);
                    }
                } catch (Throwable e) {
                    m.remove(t.cle, t);
                    plugin.getLogger().log(Level.WARNING, "Recherche des plantes du chunk " + t.cx + " " + t.cz
                            + " de " + w.getName() + " impossible", e);
                } finally {
                    enRecherche.decrementAndGet();
                }
            });
        } catch (RejectedExecutionException e) {
            m.remove(t.cle, t);
            enRecherche.decrementAndGet();
        }
    }

    /**
     * Fil du monde du chunk, au déchargement : retire son rattrapage pas fini.
     *
     * @return l'heure de départ à noter pour que son prochain chargement rattrape aussi cette absence-là (rien n'a
     * encore poussé), maintenant si des plantes ont déjà poussé, ou -1 s'il n'avait pas de rattrapage en cours
     */
    long retirer(World w, int cx, int cz) {
        Map<Long, Travail> m = enCours.get(w.getUID());
        if (m == null) {
            return -1;
        }
        Travail t = m.remove(cle(cx, cz));
        if (t == null) {
            return -1;
        }
        t.annule = true;
        long maintenant = System.currentTimeMillis();
        return t.commence ? maintenant : maintenant - t.ecoule;
    }

    /** Fil de l'événement : une plante vient d'être posée dans le chunk, il sera marqué « plantes » au tick suivant. */
    void marquer(World w, int cx, int cz) {
        long c = cle(cx, cz);
        aMarquer.computeIfAbsent(w.getUID(), k -> ConcurrentHashMap.newKeySet()).add(c);
        Map<Long, Travail> m = enCours.get(w.getUID());
        if (m != null) {
            Travail t = m.get(c);
            if (t != null) {
                t.ajoutee = true;
            }
        }
    }

    /** Retire la marque en attente du chunk ; vrai s'il y en avait une. */
    boolean retirerMarque(World w, int cx, int cz) {
        Set<Long> s = aMarquer.get(w.getUID());
        return s != null && s.remove(cle(cx, cz));
    }

    boolean marque(World w, int cx, int cz) {
        Set<Long> s = aMarquer.get(w.getUID());
        return s != null && s.contains(cle(cx, cz));
    }

    boolean enCours(World w, int cx, int cz) {
        Map<Long, Travail> m = enCours.get(w.getUID());
        return m != null && m.containsKey(cle(cx, cz));
    }

    int travaux() {
        int n = 0;
        for (Map<Long, Travail> m : enCours.values()) {
            n += m.size();
        }
        return n;
    }

    int enRecherche() {
        return enRecherche.get();
    }

    int enAttente() {
        return enAttente.size();
    }

    @Override
    public void run() {
        tick++;
        if (!aMarquer.isEmpty()) {
            poserMarques();
        }
        Travail prochain = enAttente.peekFirst();
        if (courant == null && prets.isEmpty() && (prochain == null || prochain.prochainEssai > tick)) {
            return;
        }
        Reglages r = plugin.reglages();
        long debut = System.nanoTime();
        long limite = debut + r.tempsParTickNs();
        while ((prochain = enAttente.peekFirst()) != null && prochain.prochainEssai <= tick) {
            enAttente.pollFirst();
            if (!prochain.annule) {
                prets.add(prochain);
            }
        }
        while (System.nanoTime() < limite) {
            Travail t = courant != null ? courant : prets.poll();
            if (t == null) {
                break;
            }
            courant = null;
            if (t.annule || !t.monde.isChunkLoaded(t.cx, t.cz)) {
                continue;
            }
            if (!voisinsCharges(t)) {
                t.prochainEssai = tick + ESSAI_TICKS;
                enAttente.addLast(t);
                continue;
            }
            if (!traiter(t, limite, r)) {
                courant = t;
                break;
            }
            finir(t);
        }
        compteurs.tick(System.nanoTime() - debut);
    }

    private static boolean voisinsCharges(Travail t) {
        for (int x = t.cx - 1; x <= t.cx + 1; x++) {
            for (int z = t.cz - 1; z <= t.cz + 1; z++) {
                if (!t.monde.isChunkLoaded(x, z)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Fait pousser les têtes du chunk jusqu'à la fin ou jusqu'à la limite de temps du tick. */
    private boolean traiter(Travail t, long limite, Reglages r) {
        int[] c = t.candidats;
        int minY = t.monde.getMinHeight();
        int bx = t.cx << 4;
        int bz = t.cz << 4;
        while (t.index < c.length) {
            if (System.nanoTime() >= limite) {
                return false;
            }
            int p = c[t.index++];
            t.commence = true;
            Block b = t.monde.getBlockAt(bx + Recherche.x(p), minY + Recherche.hauteur(p), bz + Recherche.z(p));
            try {
                pousse.pousser(b, t.ecoule, r);
            } catch (RuntimeException e) {
                // Les dix premières erreurs avec leur détail, puis une ligne toutes les mille pour ne pas noyer la console.
                long n = ++erreurs;
                if (n <= 10 || n % 1000 == 0) {
                    plugin.getLogger().log(Level.WARNING, "Pousse impossible en " + b.getX() + " " + b.getY() + " "
                            + b.getZ() + " (" + t.monde.getName() + "), erreur n°" + n, n <= 10 ? e : null);
                }
            }
        }
        return true;
    }

    /** Le chunk est rattrapé : il reste suivi s'il a des plantes. */
    private void finir(Travail t) {
        Map<Long, Travail> m = enCours.get(t.monde.getUID());
        if (m == null || !m.remove(t.cle, t)) {
            return;
        }
        PersistentDataContainer pdc = t.monde.getChunkAt(t.cx, t.cz).getPersistentDataContainer();
        if (t.plantes > 0 || t.ajoutee) {
            pdc.set(plugin.cles().plantes(), PersistentDataType.BYTE, (byte) 1);
        } else {
            pdc.remove(plugin.cles().plantes());
        }
        compteurs.chunks.increment();
    }

    /** Marque « plantes » les chunks chargés où l'on a planté depuis le tick précédent. */
    private void poserMarques() {
        for (Map.Entry<UUID, Set<Long>> e : aMarquer.entrySet()) {
            World w = plugin.getServer().getWorld(e.getKey());
            Iterator<Long> it = e.getValue().iterator();
            while (it.hasNext()) {
                long c = it.next();
                it.remove();
                int cx = (int) c;
                int cz = (int) (c >> 32);
                if (w != null && w.isChunkLoaded(cx, cz)) {
                    PersistentDataContainer pdc = w.getChunkAt(cx, cz).getPersistentDataContainer();
                    if (!pdc.has(plugin.cles().plantes())) {
                        pdc.set(plugin.cles().plantes(), PersistentDataType.BYTE, (byte) 1);
                    }
                }
            }
        }
    }
}
