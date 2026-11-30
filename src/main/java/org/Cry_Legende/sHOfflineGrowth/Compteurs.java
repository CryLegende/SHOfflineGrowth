package org.Cry_Legende.sHOfflineGrowth;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/** Ce qui a poussé depuis le démarrage, pour /shofflinegrowth status. Écrits depuis plusieurs fils. */
final class Compteurs {

    final LongAdder chunks = new LongAdder();
    final LongAdder cultures = new LongAdder();
    final LongAdder colonnes = new LongAdder();
    final LongAdder bambous = new LongAdder();
    final LongAdder lianes = new LongAdder();
    final LongAdder tiges = new LongAdder();
    final LongAdder fruits = new LongAdder();
    final LongAdder arbres = new LongAdder();
    final LongAdder animaux = new LongAdder();
    final LongAdder laines = new LongAdder();

    /** Temps passé dans la tâche de pousse, seulement pendant les ticks où elle a eu du travail. */
    final AtomicLong tempsNs = new AtomicLong();
    final AtomicLong ticksActifs = new AtomicLong();
    final AtomicLong pireTickNs = new AtomicLong();

    /** Recherche des plantes dans les copies de chunks, sur les fils à part. */
    final LongAdder recherches = new LongAdder();
    final LongAdder rechercheNs = new LongAdder();

    void tick(long ns) {
        tempsNs.addAndGet(ns);
        ticksActifs.incrementAndGet();
        pireTickNs.accumulateAndGet(ns, Math::max);
    }
}
