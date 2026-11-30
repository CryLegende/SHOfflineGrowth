package org.Cry_Legende.sHOfflineGrowth;

import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Textes de messages.yml. Le fichier du jar sert de valeurs par défaut : une clé absente du fichier du serveur garde le
 * texte du jar, une valeur vide posée exprès reste muette. Codes &amp; et &amp;#rrggbb.
 */
final class Textes {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&').hexCharacter('#').hexColors().build();

    private final YamlConfiguration fichier;

    Textes(YamlConfiguration fichier) {
        this.fichier = fichier;
    }

    /** Le texte de « cle » avec ses remplacements {nom} (paires nom, valeur), vide si absent. */
    String texte(String cle, String... remplacements) {
        String texte = fichier.getString(cle);
        if (texte == null) {
            return "";
        }
        for (int i = 0; i + 1 < remplacements.length; i += 2) {
            texte = texte.replace("{" + remplacements[i] + "}", remplacements[i + 1]);
        }
        return texte;
    }

    /** Envoie « cle » ; un message vide n'est pas envoyé. */
    void envoyer(CommandSender a, String cle, String... remplacements) {
        String texte = texte(cle, remplacements);
        if (!texte.isEmpty()) {
            a.sendMessage(LEGACY.deserialize(texte));
        }
    }
}
