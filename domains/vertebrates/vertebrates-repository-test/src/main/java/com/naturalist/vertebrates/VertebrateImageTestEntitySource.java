package com.naturalist.vertebrates;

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
import com.naturalist.observation.OrganismImage;
import com.naturalist.taxonomy.RankNameReconstructor;

import java.io.UncheckedIOException;
import java.util.List;

/**
 * Vertebrate images. The {@code parentName} is a {@link VertebrateRankName}, so referential integrity
 * is declared per-rank: each constraint extracts the parent only when it is that rank (null
 * otherwise, which the FK enforcer treats as a pass), so a species-rank parent is checked
 * against the species source, a genus parent against the genus source, and so on.
 */
public class VertebrateImageTestEntitySource
        extends TestEntitySource<VertebrateImageId, OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> {

    private static final Observer observer = Observer.forClass(VertebrateImageTestEntitySource.class);

    private final ObjectMapper mapper = TestDataHelper.newBaseMapper()
            .setInjectableValues(new InjectableValues.Std()
                    .addValue(RankNameReconstructor.class, (RankNameReconstructor) VertebrateRankName::of));

    public VertebrateImageTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("vertebrates/vertebrate-images.json", this::parse);
    }

    private List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> parse(String json) {
        try {
            JavaType t = mapper.getTypeFactory().constructParametricType(
                    OrganismImage.class, VertebrateImageId.class, VertebrateObservationId.class, VertebrateRankName.class);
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
        return OrganismImage.class;
    }

    @Override
    protected List<ForeignKeyConstraint<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>, ?>> foreignKeyConstraints() {
        return List.of(
                ForeignKeyConstraint.of("parentName (order)",
                        image -> image.parentName() instanceof VertebrateOrderName x ? x : null,
                        VertebrateOrderTestEntitySource.class),
                ForeignKeyConstraint.of("parentName (family)",
                        image -> image.parentName() instanceof VertebrateFamilyName x ? x : null,
                        VertebrateFamilyTestEntitySource.class),
                ForeignKeyConstraint.of("parentName (genus)",
                        image -> image.parentName() instanceof VertebrateGenusName x ? x : null,
                        VertebrateGenusTestEntitySource.class),
                ForeignKeyConstraint.of("parentName (species)",
                        image -> image.parentName() instanceof VertebrateSpeciesName x ? x : null,
                        VertebrateSpeciesTestEntitySource.class));
    }
}
