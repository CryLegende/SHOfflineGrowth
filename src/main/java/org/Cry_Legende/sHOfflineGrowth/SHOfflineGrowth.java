package org.Cry_Legende.sHOfflineGrowth;

import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SHOfflineGrowth extends JavaPlugin {

    /** Remplacés d'un coup au rechargement : les fils de monde voient l'ancienne ou la nouvelle version. */
    private volatile Reglages reglages;
    private volatile Textes textes;
    private final ConcurrentHashMap<UUID, Boolean> mondesActifs = new ConcurrentHashMap<>();

    private Cles cles;
    private Compteurs compteurs;
    private Reprise reprise;
    private Rattrapage rattrapage;
    private EcouteChunks chunks;
    private Animaux animaux;

    @Override
    public void onEnable() {
        declarerPermissions();
        saveDefaultConfig();
        if (!new File(getDataFolder(), "messages.yml").exists()) {
            saveResource("messages.yml", false);
        }
        try {
            charger();
        } catch (IllegalArgumentException e) {
            getLogger().severe("Configuration invalide, plugin désactivé. " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        cles = new Cles(this);
        compteurs = new Compteurs();
        reprise = new Reprise(new File(getDataFolder(), "reprise.txt").toPath(), getLogger());
        reprise.charger();
        rattrapage = new Rattrapage(this, new Pousse(compteurs), compteurs);
        chunks = new EcouteChunks(this);
        animaux = new Animaux(this);

        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(chunks, this);
        pm.registerEvents(animaux, this);
        PluginCommand commande = Objects.requireNonNull(getCommand("shofflinegrowth"));
        Commande executeur = new Commande(this);
        commande.setExecutor(executeur);
        commande.setTabCompleter(executeur);
        rattrapage.demarrer();
        getServer().getScheduler().runTaskTimerAsynchronously(this, reprise::sauver, 12_000L, 12_000L);

        // Chunks et animaux déjà chargés avant le plugin (zone d'apparition au démarrage, chargement à chaud).
        long maintenant = System.currentTimeMillis();
        int vus = 0;
        for (World w : getServer().getWorlds()) {
            if (!mondeActif(w)) {
                continue;
            }
            for (Chunk c : w.getLoadedChunks()) {
                chunks.charger(c);
                vus++;
            }
            for (Entity en : w.getEntities()) {
                animaux.rattraper(en, maintenant, reglages);
            }
        }
        getLogger().info(reglages.minutes().size() + " plante(s) et " + reglages.bebes().size()
                + " animal(aux) réglés, mondes " + String.join(", ", reglages.mondes())
                + (vus > 0 ? ", " + vus + " chunk(s) déjà chargé(s) vus" : "") + ".");
    }

    @Override
    public void onDisable() {
        if (rattrapage == null) {
            return;
        }
        rattrapage.arreter();
        // Serveur qui s'arrête : il enregistre les chunks et les entités après l'arrêt des plugins, l'heure notée ici
        // est gardée. Plugin seul arrêté (chargement à chaud) : tout reste chargé et pousse en jeu, rien à noter sauf
        // l'absence des rattrapages pas finis.
        boolean arret = getServer().isStopping();
        long maintenant = System.currentTimeMillis();
        for (World w : getServer().getWorlds()) {
            for (Chunk c : w.getLoadedChunks()) {
                chunks.decharger(c, arret);
            }
            if (arret && mondeActif(w)) {
                for (Entity en : w.getEntities()) {
                    animaux.noter(en, maintenant, reglages);
                }
            }
        }
        reprise.sauver();
    }

    Reglages reglages() {
        return reglages;
    }

    Textes textes() {
        return textes;
    }

    Cles cles() {
        return cles;
    }

    Compteurs compteurs() {
        return compteurs;
    }

    Reprise reprise() {
        return reprise;
    }

    Rattrapage rattrapage() {
        return rattrapage;
    }

    boolean mondeActif(World w) {
        Boolean actif = mondesActifs.get(w.getUID());
        if (actif == null) {
            actif = reglages.monde(w.getName());
            mondesActifs.put(w.getUID(), actif);
        }
        return actif;
    }

    /**
     * Relit config.yml et messages.yml ; un fichier illisible lève une erreur et ne change rien. Les fichiers du jar
     * servent de valeurs par défaut : un réglage absent du fichier du serveur garde la valeur d'origine.
     */
    Reglages charger() {
        YamlConfiguration config = lire("config.yml");
        config.setDefaults(defauts("config.yml"));
        YamlConfiguration messages = lire("messages.yml");
        messages.setDefaults(defauts("messages.yml"));
        Reglages nouveaux = Reglages.lire(config);
        for (String avertissement : nouveaux.avertissements()) {
            getLogger().warning("config.yml, " + avertissement + ".");
        }
        textes = new Textes(messages);
        reglages = nouveaux;
        mondesActifs.clear();
        return nouveaux;
    }

    private YamlConfiguration lire(String nom) {
        YamlConfiguration fichier = new YamlConfiguration();
        try {
            fichier.load(new File(getDataFolder(), nom));
        } catch (Exception e) {
            throw new IllegalArgumentException(nom + " illisible, " + e.getMessage());
        }
        return fichier;
    }

    private YamlConfiguration defauts(String nom) {
        try (Reader r = new InputStreamReader(Objects.requireNonNull(getResource(nom)), StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(r);
        } catch (Exception e) {
            return new YamlConfiguration();
        }
    }

    /**
     * Un premier chargement à chaud (plugman) n'enregistre pas les permissions de plugin.yml : on les déclare
     * nous-mêmes quand elles manquent. Ne fait rien au démarrage normal du serveur.
     */
    private void declarerPermissions() {
        PluginManager pm = getServer().getPluginManager();
        int n = 0;
        for (org.bukkit.permissions.Permission p : getPluginMeta().getPermissions()) {
            if (pm.getPermission(p.getName()) == null) {
                pm.addPermission(p);
                n++;
            }
        }
        if (n > 0) {
            getLogger().info(n + " permission(s) déclarée(s) au serveur, absentes après un chargement à chaud.");
        }
    }
}
