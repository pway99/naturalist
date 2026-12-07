package com.naturalist.arachnids;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.InjectableValues;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestDataHelper;
import com.naturalist.data.TestEntitySource;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.taxonomy.RankNameReconstructor;

import java.io.UncheckedIOException;
import java.util.List;

/**
 * Arachnid field observations. The {@code subject} is a {@link ArachnidRankName}, so referential
 * integrity is declared per-rank: each constraint extracts the subject only when it is that
 * rank (null otherwise, which the FK enforcer treats as a pass), so a species-rank subject
 * is checked against the species source, a genus subject against the genus source, and so on.
 */
public class ArachnidObservationTestEntitySource
        extends TestEntitySource<ArachnidObservationId, OrganismObservation<ArachnidObservationId, ArachnidRankName>> {

    private static final Observer observer = Observer.forClass(ArachnidObservationTestEntitySource.class);

    private final ObjectMapper mapper = TestDataHelper.newBaseMapper()
            .setInjectableValues(new InjectableValues.Std()
                    .addValue(RankNameReconstructor.class, (RankNameReconstructor) ArachnidRankName::of));

    public ArachnidObservationTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("arachnids/field-observations.json", this::parse);
    }

    private List<OrganismObservation<ArachnidObservationId, ArachnidRankName>> parse(String json) {
        try {
            JavaType t = mapper.getTypeFactory().constructParametricType(
                    OrganismObservation.class, ArachnidObservationId.class, ArachnidRankName.class);
            JavaType listT = mapper.getTypeFactory().constructCollectionType(List.class, t);
            return mapper.readValue(json, listT);
        } catch (JsonProcessingException e) {
            observer.noticeError("parse", "jsonParse", e, Handling.WRAPPED);
            throw new UncheckedIOException(e);
        }
    }

    @Override
    protected ObjectMapper mapper() {
        return mapper;
    }

    @Override
    protected Class<?> writableClass() {
        return OrganismObservation.class;
    }

    @Override
    protected List<ForeignKeyConstraint<OrganismObservation<ArachnidObservationId, ArachnidRankName>, ?>> foreignKeyConstraints() {
        return List.of(
                ForeignKeyConstraint.of("subject (order)",
                        o -> o.subject() instanceof ArachnidOrderName x ? x : null,
                        ArachnidOrderTestEntitySource.class),
                ForeignKeyConstraint.of("subject (family)",
                        o -> o.subject() instanceof ArachnidFamilyName x ? x : null,
                        ArachnidFamilyTestEntitySource.class),
                ForeignKeyConstraint.of("subject (genus)",
                        o -> o.subject() instanceof ArachnidGenusName x ? x : null,
                        ArachnidGenusTestEntitySource.class),
                ForeignKeyConstraint.of("subject (species)",
                        o -> o.subject() instanceof ArachnidSpeciesName x ? x : null,
                        ArachnidSpeciesTestEntitySource.class));
    }
}
