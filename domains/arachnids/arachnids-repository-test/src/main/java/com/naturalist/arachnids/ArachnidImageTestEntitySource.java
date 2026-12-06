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
import com.naturalist.observation.OrganismImage;
import com.naturalist.taxonomy.RankNameReconstructor;

import java.io.UncheckedIOException;
import java.util.List;

/**
 * Arachnid images. The {@code parentName} is a {@link ArachnidRankName}, so referential integrity
 * is declared per-rank: each constraint extracts the parent only when it is that rank (null
 * otherwise, which the FK enforcer treats as a pass), so a species-rank parent is checked
 * against the species source, a genus parent against the genus source, and so on. Mirrors
 * {@code InsectImageTestEntitySource}, extended with the order rung the arachnid rank chain
 * carries.
 */
public class ArachnidImageTestEntitySource
        extends TestEntitySource<ArachnidImageId, OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> {

    private static final Observer observer = Observer.forClass(ArachnidImageTestEntitySource.class);

    private final ObjectMapper mapper = TestDataHelper.newBaseMapper()
            .setInjectableValues(new InjectableValues.Std()
                    .addValue(RankNameReconstructor.class, (RankNameReconstructor) ArachnidRankName::of));

    public ArachnidImageTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("arachnids/arachnid-images.json", this::parse);
    }

    private List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> parse(String json) {
        try {
            JavaType t = mapper.getTypeFactory().constructParametricType(
                    OrganismImage.class, ArachnidImageId.class, ArachnidObservationId.class, ArachnidRankName.class);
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
    protected List<ForeignKeyConstraint<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>, ?>> foreignKeyConstraints() {
        return List.of(
                ForeignKeyConstraint.of("parentName (order)",
                        image -> image.parentName() instanceof ArachnidOrderName x ? x : null,
                        ArachnidOrderTestEntitySource.class),
                ForeignKeyConstraint.of("parentName (family)",
                        image -> image.parentName() instanceof ArachnidFamilyName x ? x : null,
                        ArachnidFamilyTestEntitySource.class),
                ForeignKeyConstraint.of("parentName (genus)",
                        image -> image.parentName() instanceof ArachnidGenusName x ? x : null,
                        ArachnidGenusTestEntitySource.class),
                ForeignKeyConstraint.of("parentName (species)",
                        image -> image.parentName() instanceof ArachnidSpeciesName x ? x : null,
                        ArachnidSpeciesTestEntitySource.class));
    }
}
