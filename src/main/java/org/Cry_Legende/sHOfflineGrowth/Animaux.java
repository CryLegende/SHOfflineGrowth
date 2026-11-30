package org.Cry_Legende.sHOfflineGrowth;

import org.bukkit.entity.Ageable;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Tadpole;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Animaux hors chargement. Au déchargement, un animal qui a quelque chose à rattraper (bébé, adulte qui attend pour se
 * reproduire, mouton tondu) garde l'heure dans ses propres données ; au chargement, le temps passé est rattrapé et
 * l'heure retirée. Les deux événements arrivent dans le fil du monde, sur des entités qu'il est seul à toucher.
 */
final class Animaux implements Listener {

    /** Un bébé met 24 000 ticks (20 minutes) à grandir en jeu, un bébé renifleur le double. */
    private static final int TICKS_BEBE = 24_000;
    private static final int TICKS_BEBE_RENIFLEUR = 48_000;
    /** Un têtard devient grenouille à cet âge. */
    private static final int TICKS_TETARD = 24_000;
    /** Attente d'un adulte entre deux reproductions en jeu. */
    private static final int TICKS_REPRODUCTION = 6_000;

    private final SHOfflineGrowth plugin;

    Animaux(SHOfflineGrowth plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDechargement(EntitiesUnloadEvent e) {
        if (!plugin.mondeActif(e.getWorld())) {
            return;
        }
        Reglages r = plugin.reglages();
        long maintenant = System.currentTimeMillis();
        for (Entity en : e.getEntities()) {
            noter(en, maintenant, r);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChargement(EntitiesLoadEvent e) {
        if (!plugin.mondeActif(e.getWorld())) {
            return;
        }
        Reglages r = plugin.reglages();
        long maintenant = System.currentTimeMillis();
        for (Entity en : e.getEntities()) {
            rattraper(en, maintenant, r);
        }
    }

    void noter(Entity en, long maintenant, Reglages r) {
        if (aRattraper(en, r)) {
            en.getPersistentDataContainer().set(plugin.cles().decharge(), PersistentDataType.LONG, maintenant);
        }
    }

    /** Un animal bloqué dans son âge ou sans intelligence (PNJ, décoration) n'est jamais touché. */
    private static boolean aRattraper(Entity en, Reglages r) {
        if (!(en instanceof LivingEntity vivant) || !vivant.hasAI()) {
            return false;
        }
        if (en instanceof Tadpole t) {
            return !t.getAgeLock() && r.bebe(en.getType()) >= 0;
        }
        if (!(en instanceof Ageable a) || a.getAgeLock()) {
            return false;
        }
        if (en instanceof Sheep s && s.isSheared() && r.laineMinutes() >= 0) {
            return true;
        }
        int age = a.getAge();
        return r.bebe(en.getType()) >= 0 && (age < 0 || (age > 0 && r.reproductionMinutes() >= 0));
    }

    void rattraper(Entity en, long maintenant, Reglages r) {
        // Objets au sol, présentoirs, cadres : jamais d'heure de départ, inutile de lire leurs données.
        if (!(en instanceof LivingEntity vivant)) {
            return;
        }
        PersistentDataContainer pdc = en.getPersistentDataContainer();
        Long depart = pdc.get(plugin.cles().decharge(), PersistentDataType.LONG);
        if (depart == null) {
            return;
        }
        pdc.remove(plugin.cles().decharge());
        long ecoule = maintenant - depart;
        if (ecoule < r.absenceMs() || !vivant.hasAI()) {
            return;
        }
        double minutes = (ecoule / 1000L) / 60.0;
        boolean fait = false;
        int duree = r.bebe(en.getType());
        if (en instanceof Tadpole t) {
            if (duree >= 0 && !t.getAgeLock() && t.getAge() < TICKS_TETARD) {
                t.setAge((int) Math.min(TICKS_TETARD, t.getAge() + gain(minutes, TICKS_TETARD, duree)));
                fait = true;
            }
        } else if (en instanceof Ageable a && !a.getAgeLock()) {
            int age = a.getAge();
            if (duree >= 0 && age < 0) {
                int total = en.getType() == EntityType.SNIFFER ? TICKS_BEBE_RENIFLEUR : TICKS_BEBE;
                a.setAge((int) Math.min(0, age + gain(minutes, total, duree)));
                fait = true;
            } else if (duree >= 0 && age > 0 && r.reproductionMinutes() >= 0) {
                a.setAge((int) Math.max(0, age - gain(minutes, TICKS_REPRODUCTION, r.reproductionMinutes())));
                fait = true;
            }
            if (en instanceof Sheep s && s.isSheared() && r.laineMinutes() >= 0) {
                double chance = r.laineMinutes() == 0 ? 1 : minutes / r.laineMinutes();
                if (chance >= 1 || ThreadLocalRandom.current().nextDouble() < chance) {
                    s.setSheared(false);
                    plugin.compteurs().laines.increment();
                    fait = true;
                }
            }
        }
        if (fait) {
            plugin.compteurs().animaux.increment();
        }
    }

    /** Ticks gagnés en {@code minutes} quand {@code total} ticks prennent {@code duree} minutes (0 : tout de suite). */
    private static long gain(double minutes, int total, int duree) {
        return duree == 0 ? total : (long) (minutes * total / duree);
    }
}
