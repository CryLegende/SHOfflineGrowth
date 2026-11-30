package org.Cry_Legende.sHOfflineGrowth;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CalculsTest {

    private static final long MINUTE = 60_000L;

    @Test
    void stadesSelonLeTempsPasse() {
        Random h = new Random(1);
        // Blé : 7 stades en 15 minutes.
        assertEquals(7, Pousse.etapes(15 * MINUTE, 7, 15, h));
        assertEquals(7, Pousse.etapes(500L * 24 * 60 * MINUTE, 7, 15, h));
        assertEquals(0, Pousse.etapes(0, 7, 15, h));
        // 30 minutes pour 7 stades en 60 : 3,5 stades, donc 3 ou 4.
        for (int i = 0; i < 200; i++) {
            int n = Pousse.etapes(30 * MINUTE, 7, 60, h);
            assertTrue(n == 3 || n == 4, "stades " + n);
        }
        // Durée 0 : tout de suite au dernier stade.
        assertEquals(3, Pousse.etapes(1000, 3, 0, h));
    }

    @Test
    void lesSecondesEntieresSeulementComptent() {
        Random h = new Random(2);
        // 999 ms ne font pas une seconde : rien ne pousse, même avec une durée très courte.
        assertEquals(0, Pousse.etapes(999, 7, 1, h));
    }

    @Test
    void chanceDuStadeEnPlus() {
        Random h = new Random(3);
        int plus = 0;
        int essais = 20_000;
        for (int i = 0; i < essais; i++) {
            // 0,25 stade attendu : un stade une fois sur quatre.
            plus += Pousse.etapes(MINUTE, 1, 4, h);
        }
        double part = plus / (double) essais;
        assertTrue(part > 0.22 && part < 0.28, "part " + part);
    }

    @Test
    void aspectDuBambou() {
        assertArrayEquals(new int[][]{{0, 0}, {0, 1}}, Pousse.motifBambou(1));
        assertArrayEquals(new int[][]{{0, 0}, {0, 1}, {1, 1}, {1, 2}}, Pousse.motifBambou(3));
        int[][] grand = Pousse.motifBambou(13);
        assertEquals(14, grand.length);
        assertArrayEquals(new int[]{1, 0}, grand[0]);
        assertArrayEquals(new int[]{1, 0}, grand[10]);
        assertArrayEquals(new int[]{1, 1}, grand[11]);
        assertArrayEquals(new int[]{1, 2}, grand[12]);
        assertArrayEquals(new int[]{1, 2}, grand[13]);
        for (int n = 0; n <= 20; n++) {
            assertEquals(n + 1, Pousse.motifBambou(n).length);
        }
    }

    @Test
    void positionsCompactees() {
        for (int x = 0; x < 16; x += 5) {
            for (int z = 0; z < 16; z += 3) {
                for (int y = 0; y < 4064; y += 397) {
                    int p = Recherche.compacter(x, y, z);
                    assertEquals(x, Recherche.x(p));
                    assertEquals(z, Recherche.z(p));
                    assertEquals(y, Recherche.hauteur(p));
                }
            }
        }
    }

    @Test
    void clesDeChunk() {
        long c = Rattrapage.cle(-2100, -2551);
        assertEquals(-2100, (int) c);
        assertEquals(-2551, (int) (c >> 32));
        assertEquals(Rattrapage.cle(5, -7), Rattrapage.cle(5, -7));
        assertTrue(Rattrapage.cle(5, -7) != Rattrapage.cle(-7, 5));
    }
}
