package org.Cry_Legende.sHOfflineGrowth;

import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** /shofflinegrowth status | chunk | reload. */
final class Commande implements TabExecutor {

    private static final String STATUS = "shofflinegrowth.admin.status";
    private static final String CHUNK = "shofflinegrowth.admin.chunk";
    private static final String RELOAD = "shofflinegrowth.admin.reload";

    private final SHOfflineGrowth plugin;

    Commande(SHOfflineGrowth plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender a, Command commande, String label, String[] args) {
        Textes t = plugin.textes();
        String sous = args.length == 1 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sous) {
            case "status" -> {
                if (a.hasPermission(STATUS)) {
                    status(a, t);
                    return true;
                }
            }
            case "chunk" -> {
                if (a.hasPermission(CHUNK)) {
                    chunk(a, t);
                    return true;
                }
            }
            case "reload" -> {
                if (a.hasPermission(RELOAD)) {
                    recharger(a, t);
                    return true;
                }
            }
            default -> {
            }
        }
        usage(a, t, label);
        return true;
    }

    private void usage(CommandSender a, Textes t, String label) {
        List<String> formes = permises(a);
        t.envoyer(a, "usage", "usage", "/" + label + (formes.isEmpty() ? "" : " " + String.join(" | ", formes)));
    }

    private static List<String> permises(CommandSender a) {
        List<String> l = new ArrayList<>(3);
        if (a.hasPermission(STATUS)) {
            l.add("status");
        }
        if (a.hasPermission(CHUNK)) {
            l.add("chunk");
        }
        if (a.hasPermission(RELOAD)) {
            l.add("reload");
        }
        return l;
    }

    private void status(CommandSender a, Textes t) {
        Rattrapage r = plugin.rattrapage();
        Compteurs c = plugin.compteurs();
        t.envoyer(a, "status.titre");
        t.envoyer(a, "status.attente",
                "chunks", String.valueOf(r.travaux()),
                "analyse", String.valueOf(r.enRecherche()),
                "differes", String.valueOf(r.enAttente()));
        t.envoyer(a, "status.depuis",
                "chunks", String.valueOf(c.chunks.sum()),
                "cultures", String.valueOf(c.cultures.sum()),
                "colonnes", String.valueOf(c.colonnes.sum()),
                "bambous", String.valueOf(c.bambous.sum()),
                "lianes", String.valueOf(c.lianes.sum()),
                "tiges", String.valueOf(c.tiges.sum()),
                "fruits", String.valueOf(c.fruits.sum()),
                "arbres", String.valueOf(c.arbres.sum()));
        t.envoyer(a, "status.animaux",
                "animaux", String.valueOf(c.animaux.sum()),
                "laines", String.valueOf(c.laines.sum()));
        long ticks = c.ticksActifs.get();
        t.envoyer(a, "status.temps",
                "moyenne", ms(ticks == 0 ? 0 : c.tempsNs.get() / ticks),
                "pire", ms(c.pireTickNs.get()),
                "ticks", String.valueOf(ticks));
        long recherches = c.recherches.sum();
        t.envoyer(a, "status.recherche",
                "moyenne", ms(recherches == 0 ? 0 : c.rechercheNs.sum() / recherches),
                "chunks", String.valueOf(recherches));
        int reste = plugin.reprise().restant();
        if (reste > 0) {
            t.envoyer(a, "status.reprise", "reste", String.valueOf(reste));
        }
        t.envoyer(a, "status.mondes", "mondes", String.join(", ", plugin.reglages().mondes()));
    }

    private static String ms(long ns) {
        return String.format(Locale.FRANCE, "%.2f", ns / 1_000_000.0);
    }

    private void chunk(CommandSender a, Textes t) {
        if (!(a instanceof Player p)) {
            t.envoyer(a, "joueur-seulement");
            return;
        }
        Chunk c = p.getLocation().getChunk();
        World w = c.getWorld();
        String x = String.valueOf(c.getX());
        String z = String.valueOf(c.getZ());
        if (!plugin.mondeActif(w)) {
            t.envoyer(a, "chunk.monde-inactif", "monde", w.getName());
            return;
        }
        boolean suivi = c.getPersistentDataContainer().has(plugin.cles().plantes())
                || plugin.rattrapage().marque(w, c.getX(), c.getZ());
        t.envoyer(a, suivi ? "chunk.suivi" : "chunk.pas-suivi", "x", x, "z", z, "monde", w.getName());
        Recherche.Trouvailles tr = Recherche.chercher(c.getChunkSnapshot(false, false, false, false),
                w.getMinHeight(), w.getMaxHeight(), plugin.reglages(), true);
        if (tr.plantes() == 0) {
            t.envoyer(a, "chunk.vide");
        } else {
            t.envoyer(a, "chunk.total", "plantes", String.valueOf(tr.plantes()),
                    "a-faire", String.valueOf(tr.candidats().length));
            for (Map.Entry<Material, int[]> e : tr.detail().entrySet()) {
                t.envoyer(a, "chunk.ligne", "plante", e.getKey().name(),
                        "nombre", String.valueOf(e.getValue()[0]), "a-faire", String.valueOf(e.getValue()[1]));
            }
        }
        if (plugin.rattrapage().enCours(w, c.getX(), c.getZ())) {
            t.envoyer(a, "chunk.en-cours");
        }
    }

    private void recharger(CommandSender a, Textes t) {
        try {
            Reglages r = plugin.charger();
            plugin.textes().envoyer(a, "reload.ok",
                    "plantes", String.valueOf(r.minutes().size()),
                    "animaux", String.valueOf(r.bebes().size()));
            if (!r.avertissements().isEmpty()) {
                plugin.textes().envoyer(a, "reload.avertissements",
                        "nombre", String.valueOf(r.avertissements().size()));
            }
        } catch (IllegalArgumentException e) {
            t.envoyer(a, "reload.erreur", "erreur", e.getMessage());
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender a, Command commande, String label, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String debut = args[0].toLowerCase(Locale.ROOT);
        List<String> l = new ArrayList<>();
        for (String s : permises(a)) {
            if (s.startsWith(debut)) {
                l.add(s);
            }
        }
        return l;
    }
}
