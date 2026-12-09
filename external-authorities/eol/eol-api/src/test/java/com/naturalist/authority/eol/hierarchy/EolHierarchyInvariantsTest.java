package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EolHierarchyInvariantsTest {

    private static final Observer observer = Observer.forClass(EolHierarchyInvariantsTest.class);
    private static final EolProvenance PROVENANCE = new EolProvenance("dh-3-2", "EOL", null);
    private static final String MD5 = "0123456789abcdef0123456789abcdef";

    private static EolTaxon taxon(String id, EolTaxonName parent) {
        return new EolTaxon(EolTaxonName.fromTaxonId(id), parent, "Life", "Life",
                null, null, EolPageId.of("1"), EolLandmark.of(3), PROVENANCE);
    }

    private static EolSynonym synonymOf(EolTaxonName accepted) {
        return new EolSynonym(EolSynonymName.fromTaxonId("SYN-000000000001"), accepted, "Vita", "Vita",
                null, null, PROVENANCE);
    }

    private static EolHierarchyRelease release(String name, String version, String md5, Long taxa, Long synonyms) {
        return release(name, version, "123", md5, taxa, synonyms);
    }

    private static EolHierarchyRelease release(String name, String version, String record, String md5, Long taxa,
                                               Long synonyms) {
        return new EolHierarchyRelease(EolReleaseName.of(name), version, record, md5, Instant.EPOCH, taxa, synonyms);
    }

    private static String violations(String method, NamedEntity<?> entity) {
        return observer.forMethod(method).namedEntity(entity, "entity").violations().stream()
                .map(v -> v.name()).collect(Collectors.joining(","));
    }

    @Test
    void lineageOfRefusesANullElement() {
        List<EolTaxon> withNull = Arrays.asList(taxon("EOL-000000000001", null), null);

        assertThatThrownBy(() -> EolLineage.of(withNull))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("rootFirst");
    }

    @Test
    void lineageStepWithBlankCanonicalNameIsAViolation() {
        EolLineage.Step step = new EolLineage.Step(EolTaxonName.fromTaxonId("EOL-000000000001"), null, " ", null, null);

        assertThat(observer.forMethod("lineageStepWithBlankCanonicalNameIsAViolation")
                .observable(new EolLineage(List.of(step)), "lineage").violations())
                .isNotEmpty();
    }

    @Test
    void synonymMatchWhoseSynonymBelongsToAnotherTaxonIsAViolation() {
        EolTaxon accepted = taxon("EOL-000000000001", null);
        EolSynonym other = synonymOf(EolTaxonName.fromTaxonId("EOL-000000000002"));
        EolNameMatch match = new EolNameMatch(accepted, EolNameMatch.Via.SYNONYM, other);

        assertThat(observer.forMethod("synonymMatchWhoseSynonymBelongsToAnotherTaxonIsAViolation")
                .observable(match, "match").violations())
                .anyMatch(v -> v.name().contains("synonymBelongsToAccepted"));
    }

    @Test
    void synonymMatchWhoseSynonymBelongsToTheAcceptedTaxonIsValid() {
        EolTaxon accepted = taxon("EOL-000000000001", null);
        EolNameMatch match = new EolNameMatch(accepted, EolNameMatch.Via.SYNONYM, synonymOf(accepted.name()));

        assertThat(observer.forMethod("synonymMatchWhoseSynonymBelongsToTheAcceptedTaxonIsValid")
                .observable(match, "match").violations()).isEmpty();
    }

    @Test
    void releaseWhoseNameDisagreesWithItsVersionIsAViolation() {
        assertThat(violations("releaseNameVersion", release("dh-9-9", "3.2", MD5, 1L, 1L)))
                .contains("nameMatchesVersion");
    }

    @Test
    void releaseWhoseNameMatchesItsVersionIsValid() {
        assertThat(violations("releaseValid", release("dh-3-2", "3.2", MD5, 1L, 1L))).isEmpty();
    }

    @Test
    void releaseWithMalformedMd5IsAViolation() {
        assertThat(violations("releaseMd5", release("dh-3-2", "3.2", "xyz", 1L, 1L)))
                .contains("archiveMd5");
    }

    @Test
    void releaseWithNullCountIsAViolation() {
        assertThat(violations("releaseNullCount", release("dh-3-2", "3.2", MD5, null, 1L)))
                .contains("taxonCount");
    }

    @Test
    void taxonThatIsItsOwnParentIsAViolation() {
        EolTaxonName self = EolTaxonName.fromTaxonId("EOL-000000000001");

        assertThat(violations("taxonOwnParent", taxon("EOL-000000000001", self)))
                .contains("notOwnParent");
    }

    @Test
    void releaseZenodoRecord() {
        assertThat(violations("releaseZenodoRecord", release("dh-3-2", "3.2", "../18341714", MD5, 1L, 1L)))
                .contains("zenodoRecord");
    }

    @Test
    void releaseVersionThatIsNotADottedNumber() {
        assertThat(violations("releaseVersionNotNumeric", release("dh-3-2a", "3.2a", MD5, 1L, 1L)))
                .contains("version");
        assertThat(violations("releaseVersionNull", release("dh-3-2", null, MD5, 1L, 1L)))
                .contains("version");
    }
}
