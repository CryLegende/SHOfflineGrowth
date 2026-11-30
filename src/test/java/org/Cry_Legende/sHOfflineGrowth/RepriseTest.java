package org.Cry_Legende.sHOfflineGrowth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepriseTest {

    @Test
    void chaqueChunkNeSertQuUneFois(@TempDir Path dossier) throws Exception {
        Path f = dossier.resolve("reprise.txt");
        Files.writeString(f, String.join("\n",
                "# commentaire",
                "SuperiorWorld -2100 -2551 1780503053000",
                "SuperiorWorld 5 7 1780503054000",
                "ligne cassée",
                "") , StandardCharsets.UTF_8);
        Reprise r = new Reprise(f, Logger.getLogger("test"));
        r.charger();
        assertEquals(2, r.restant());
        assertEquals(1780503053000L, r.prendre("superiorworld", -2100, -2551));
        assertNull(r.prendre("SuperiorWorld", -2100, -2551));
        assertNull(r.prendre("SuperiorWorld", 7, 5));
        assertNull(r.prendre("autre", 5, 7));
        assertEquals(1, r.restant());

        r.sauver();
        List<String> lignes = Files.readAllLines(f, StandardCharsets.UTF_8);
        assertEquals(2, lignes.size());
        assertEquals("superiorworld 5 7 1780503054000", lignes.get(1));

        Reprise relue = new Reprise(f, Logger.getLogger("test"));
        relue.charger();
        assertEquals(1780503054000L, relue.prendre("SuperiorWorld", 5, 7));
        relue.sauver();
        assertFalse(Files.exists(f));
    }

    @Test
    void sansFichierRienARattraper(@TempDir Path dossier) {
        Reprise r = new Reprise(dossier.resolve("reprise.txt"), Logger.getLogger("test"));
        r.charger();
        assertEquals(0, r.restant());
        assertNull(r.prendre("SuperiorWorld", 0, 0));
        r.sauver();
        assertTrue(Files.notExists(dossier.resolve("reprise.txt")));
    }
}
