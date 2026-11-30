package org.Cry_Legende.sHOfflineGrowth;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

/**
 * Clés rangées dans les données des chunks et des entités.
 *
 * @param plantes  sur un chunk : il contient des plantes à suivre (booléen)
 * @param decharge sur un chunk ou un animal : heure de son déchargement, en millisecondes depuis 1970
 */
record Cles(NamespacedKey plantes, NamespacedKey decharge) {

    Cles(Plugin plugin) {
        this(new NamespacedKey(plugin, "plantes"), new NamespacedKey(plugin, "decharge"));
    }
}
