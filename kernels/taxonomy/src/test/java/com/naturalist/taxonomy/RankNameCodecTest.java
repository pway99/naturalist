package com.naturalist.taxonomy;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.databind.InjectableValues;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.observability.ObserverCount;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RankNameCodecTest {

    private static final RankNameReconstructor RECONSTRUCTOR =
            (slug, rank) -> new FakeSpeciesName(slug);

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    /** A stand-in typed permit — models a domain rank name for the codec test. */
    record FakeSpeciesName(String value) implements RankName {
        @JsonCreator
        static FakeSpeciesName of(String v) {
            return new FakeSpeciesName(v);
        }

        @Override
        public LinealRank rank() {
            return LinealRank.SPECIES;
        }
    }

    record Holder(
            @JsonSerialize(using = RankNameSerializer.class)
            @JsonDeserialize(using = RankNameDeserializer.class)
            RankName subject) {
    }

    private static ObjectMapper mapperWithReconstructor() {
        return new ObjectMapper().setInjectableValues(
                new InjectableValues.Std().addValue(RankNameReconstructor.class, RECONSTRUCTOR));
    }

    @Test
    void subjectRoundtripsAsSelfDescribingObjectAndReconstructsTypedPermit() throws Exception {
        ObjectMapper mapper = mapperWithReconstructor();
        Holder original = new Holder(new FakeSpeciesName("battus-philenor"));

        String json = mapper.writeValueAsString(original);
        Holder decoded = mapper.readValue(json, Holder.class);

        assertThat(json).contains("\"rank\":\"SPECIES\"");
        assertThat(json).contains("\"value\":\"battus-philenor\"");
        assertThat(decoded.subject()).isInstanceOf(FakeSpeciesName.class);
        assertThat(decoded.subject().value()).isEqualTo("battus-philenor");
        assertThat(decoded.subject().rank()).isEqualTo(LinealRank.SPECIES);
    }

    @Test
    void unknownRank_answersNullAndCountsAtWarn() throws Exception {
        Holder decoded = mapperWithReconstructor()
                .readValue("{\"subject\":{\"rank\":\"GALAXY\",\"value\":\"battus-philenor\"}}", Holder.class);

        assertThat(decoded.subject()).isNull();
        assertThat(counts.violations("RankNameDeserializer.deserialize.rank"))
                .singleElement()
                .extracting(ObserverCount::level)
                .isEqualTo("warn");
    }

    @Test
    void missingRank_answersNullAndCountsAtWarn() throws Exception {
        Holder decoded = mapperWithReconstructor()
                .readValue("{\"subject\":{\"value\":\"battus-philenor\"}}", Holder.class);

        assertThat(decoded.subject()).isNull();
        assertThat(counts.violations("RankNameDeserializer.deserialize.rank"))
                .singleElement()
                .extracting(ObserverCount::level)
                .isEqualTo("warn");
    }

    @Test
    void slugThatIsNotKebab_answersNullAndCountsAtWarn() throws Exception {
        Holder decoded = mapperWithReconstructor()
                .readValue("{\"subject\":{\"rank\":\"SPECIES\",\"value\":\"Battus Philenor\"}}", Holder.class);

        assertThat(decoded.subject()).isNull();
        assertThat(counts.violations("RankNameDeserializer.deserialize.value"))
                .singleElement()
                .extracting(ObserverCount::level)
                .isEqualTo("warn");
    }

    @Test
    void missingSlug_answersNullAndCountsAtWarn() throws Exception {
        Holder decoded = mapperWithReconstructor()
                .readValue("{\"subject\":{\"rank\":\"SPECIES\"}}", Holder.class);

        assertThat(decoded.subject()).isNull();
        assertThat(counts.violations("RankNameDeserializer.deserialize.value"))
                .singleElement()
                .extracting(ObserverCount::level)
                .isEqualTo("warn");
    }

    @Test
    void mapperWithNoInjectables_failsLoudlyAndCountsAtError() {
        ObjectMapper mapper = new ObjectMapper();

        assertThatThrownBy(() -> mapper.readValue(
                "{\"subject\":{\"rank\":\"SPECIES\",\"value\":\"battus-philenor\"}}", Holder.class))
                .rootCause()
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("rankNameReconstructor");
        assertThat(counts.violations("RankNameDeserializer.deserialize.rankNameReconstructor"))
                .singleElement()
                .extracting(ObserverCount::level)
                .isEqualTo("error");
    }

    @Test
    void mapperWithoutTheReconstructor_failsLoudlyAndCountsAtError() {
        ObjectMapper mapper = new ObjectMapper().setInjectableValues(
                new InjectableValues.Std().addValue("unrelated", "value"));

        assertThatThrownBy(() -> mapper.readValue(
                "{\"subject\":{\"rank\":\"SPECIES\",\"value\":\"battus-philenor\"}}", Holder.class))
                .rootCause()
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("rankNameReconstructor");
        assertThat(counts.violations("RankNameDeserializer.deserialize.rankNameReconstructor"))
                .singleElement()
                .extracting(ObserverCount::level)
                .isEqualTo("error");
    }
}
