package org.Cry_Legende.sHOfflineGrowth;

import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * Suivi des chunks. Chaque chunk ne garde que deux valeurs dans ses propres données : « plantes » (il contient des
 * plantes à suivre) et « decharge » (l'heure de son déchargement). Le chargement et le déchargement arrivent dans le fil
 * du monde du chunk, qui est alors seul à le toucher ; une plantation est seulement notée, la marque est posée par la
 * tâche du fil du serveur.
 */
final class EcouteChunks implements Listener {

    private final SHOfflineGrowth plugin;

    EcouteChunks(SHOfflineGrowth plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChargement(ChunkLoadEvent e) {
        if (!e.isNewChunk()) {
            charger(e.getChunk());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDechargement(ChunkUnloadEvent e) {
        decharger(e.getChunk(), true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPose(BlockPlaceEvent e) {
        Block b = e.getBlockPlaced();
        marquer(b, b.getType());
    }

    /** Un villageois fermier qui plante, par exemple. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChangement(EntityChangeBlockEvent e) {
        marquer(e.getBlock(), e.getTo());
    }

    /** Le chunk vient d'être chargé : s'il a été absent assez longtemps, son rattrapage est lancé. */
    void charger(Chunk c) {
        World w = c.getWorld();
        if (!plugin.mondeActif(w)) {
            return;
        }
        Cles cles = plugin.cles();
        PersistentDataContainer pdc = c.getPersistentDataContainer();
        Long depart = pdc.get(cles.decharge(), PersistentDataType.LONG);
        if (depart != null) {
            // Retirée tout de suite : après un arrêt brutal, la même absence ne compte pas deux fois.
            pdc.remove(cles.decharge());
        } else if (!pdc.has(cles.plantes())) {
            depart = plugin.reprise().prendre(w.getName(), c.getX(), c.getZ());
            if (depart != null) {
                pdc.set(cles.plantes(), PersistentDataType.BYTE, (byte) 1);
            }
        }
        if (depart == null) {
            return;
        }
        Reglages r = plugin.reglages();
        long ecoule = System.currentTimeMillis() - depart;
        if (ecoule >= r.absenceMs()) {
            plugin.rattrapage().lancer(c, ecoule, r);
        }
    }

    /**
     * Le chunk va être déchargé, ou le plugin s'arrête : un chunk suivi note l'heure de son départ. Un rattrapage pas
     * commencé garde l'absence d'avant pour le prochain chargement.
     *
     * @param noterHeure faux quand le plugin s'arrête sans que le serveur s'arrête : les chunks restent chargés et
     *                   continuent de pousser en jeu, seule l'absence d'un rattrapage pas fini est gardée
     */
    void decharger(Chunk c, boolean noterHeure) {
        World w = c.getWorld();
        Cles cles = plugin.cles();
        boolean marque = plugin.rattrapage().retirerMarque(w, c.getX(), c.getZ());
        long depart = plugin.rattrapage().retirer(w, c.getX(), c.getZ());
        if (depart < 0 && !marque && !plugin.mondeActif(w)) {
            return;
        }
        PersistentDataContainer pdc = c.getPersistentDataContainer();
        if (marque) {
            pdc.set(cles.plantes(), PersistentDataType.BYTE, (byte) 1);
        }
        if (depart >= 0) {
            pdc.set(cles.decharge(), PersistentDataType.LONG, depart);
            pdc.set(cles.plantes(), PersistentDataType.BYTE, (byte) 1);
        } else if (noterHeure && plugin.mondeActif(w) && pdc.has(cles.plantes())) {
            pdc.set(cles.decharge(), PersistentDataType.LONG, System.currentTimeMillis());
        }
    }

    private void marquer(Block b, Material m) {
        Especes.Espece e = Especes.de(m);
        if (e == null || !plugin.reglages().active(e.cle())) {
            return;
        }
        World w = b.getWorld();
        if (plugin.mondeActif(w)) {
            plugin.rattrapage().marquer(w, b.getX() >> 4, b.getZ() >> 4);
        }
    }
}
