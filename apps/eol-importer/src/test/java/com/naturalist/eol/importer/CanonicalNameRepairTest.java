package com.naturalist.eol.importer;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CanonicalNameRepairTest {

    @Test
    void nothotaxon_getsItsHybridSignBack() {
        CanonicalNameRepair.Repaired repaired = CanonicalNameRepair.repair(
                "× Pleuriditrichum A.L. Andrews & F.J. Herm.", "Pleuriditrichum", null);

        assertThat(repaired.canonicalName()).isEqualTo("× Pleuriditrichum");
        assertThat(repaired.rule()).isEqualTo(CanonicalNameRepair.Rule.HYBRID_SIGN);
    }

    @Test
    void canonicalNameTakenFromTheParenthesisedAuthor_isTheNameWithoutAuthorship() {
        CanonicalNameRepair.Repaired repaired = CanonicalNameRepair.repair(
                "Cystopteridaceae (Payer) Shmakov", "Payer", "(Payer) Shmakov");

        assertThat(repaired.canonicalName()).isEqualTo("Cystopteridaceae");
        assertThat(repaired.rule()).isEqualTo(CanonicalNameRepair.Rule.PARENTHESISED_AUTHOR);
    }

    @Test
    void rankMarkerDropped_isEolsCanonicalForm_andKept() {
        CanonicalNameRepair.Repaired repaired = CanonicalNameRepair.repair(
                "Quercus agrifolia var. oxyadenia (Torr.) J.T.Howell", "Quercus agrifolia oxyadenia",
                "(Torr.) J.T.Howell");

        assertThat(repaired.canonicalName()).isEqualTo("Quercus agrifolia oxyadenia");
        assertThat(repaired.rule()).isNull();
    }

    @Test
    void foldedDiacritic_isEolsCanonicalForm_andKept() {
        CanonicalNameRepair.Repaired repaired = CanonicalNameRepair.repair("Bursaria bütschlii", "Bursaria butschlii", null);

        assertThat(repaired.canonicalName()).isEqualTo("Bursaria butschlii");
        assertThat(repaired.rule()).isNull();
    }

    @Test
    void hybridSignAlreadyPresent_isKept() {
        CanonicalNameRepair.Repaired repaired = CanonicalNameRepair.repair("× Pleuriditrichum", "× Pleuriditrichum", null);

        assertThat(repaired.canonicalName()).isEqualTo("× Pleuriditrichum");
        assertThat(repaired.rule()).isNull();
    }
}
