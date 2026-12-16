package jp.ac.example.virtualpetwatch.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PetSpeciesTest {

    @Test
    public void idから元の種類に戻せる() {
        assertEquals(6, PetSpecies.values().length);
        for (PetSpecies species : PetSpecies.values()) {
            // firestore.rules の一覧と同じ、英小文字だけの id
            assertTrue(species.getId().matches("[a-z]+"));
            assertEquals(species, PetSpecies.fromId(species.getId()));
        }
    }

    @Test
    public void 知らない種類はnull() {
        assertNull(PetSpecies.fromId("dragon"));
        assertNull(PetSpecies.fromId(null));
    }
}
