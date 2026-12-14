package com.naturalist.ecology.journal;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.TestDataHelper;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.insects.InsectRankName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.plants.PlantRankName;
import com.naturalist.plants.PlantsDomain;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.taxonomy.RankName;

import java.io.IOException;

/**
 * The on-disk shape of a participant's {@link EntityRef} in the ecology catalogs:
 * {@code {"domain": "insects", "rank": "SPECIES", "name": "battus-philenor"}}.
 *
 * <p>An {@code EntityRef} pairs an open {@link DomainId} with an abstract {@code EntityName}, which Jackson
 * cannot round-trip on its own, so this module writes the pair flat and rebuilds it from the slug of the
 * domain and the rank. It rebuilds the same {@link InsectsDomain} / {@link PlantsDomain} instances a command
 * does, so a participant read from a fixture equals the one the journal builds. A domain not named here is
 * refused: the catalog knows the domains the fixtures use, and a new one is added here, with its api
 * dependency in this module's pom.
 */
final class EcologyEntityRefJson {

    private static final Observer observer = Observer.forClass(EcologyEntityRefJson.class);

    private static final ObjectMapper MAPPER = TestDataHelper.newBaseMapper()
            .registerModule(new SimpleModule()
                    .addSerializer(EntityRef.class, new Writer())
                    .addDeserializer(EntityRef.class, new Reader()));

    private EcologyEntityRefJson() {
    }

    /** The mapper every ecology journal source reads and writes its catalog with. */
    static ObjectMapper mapper() {
        return MAPPER;
    }

    private static final class Writer extends StdSerializer<EntityRef> {

        Writer() {
            super(EntityRef.class);
        }

        @Override
        public void serialize(EntityRef ref, JsonGenerator generator, SerializerProvider provider)
                throws IOException {
            observer.arguments("serialize", i -> i
                    .valueObject(ref, "ref")
                    .isTrue(ref, r -> r.name() instanceof RankName, "rankedName"))
                    .throwWhenInvalid();
            generator.writeStartObject();
            generator.writeStringField("domain", ref.domain().value());
            generator.writeStringField("rank", ((RankName) ref.name()).rank().name());
            generator.writeStringField("name", NamedValues.value(ref.name()));
            generator.writeEndObject();
        }
    }

    private static final class Reader extends StdDeserializer<EntityRef> {

        Reader() {
            super(EntityRef.class);
        }

        @Override
        public EntityRef deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            JsonNode node = parser.readValueAsTree();
            String domain = node.path("domain").asText(null);
            String rank = node.path("rank").asText(null);
            String name = node.path("name").asText(null);
            MethodObserver methodObserver = observer.forMethod("deserialize");
            methodObserver.arguments(i -> i
                    .notBlank(domain, "domain")
                    .notBlank(rank, "rank")
                    .notBlank(name, "name"))
                    .throwWhenInvalid();
            // readable but not recognised: counted at WARN, and the reference is left null for its consumer to judge
            if (methodObserver.arguments(i -> i
                    .enumValue(rank, LinealRank.class, "rank")
                    .isTrue(domain.equals("insects") || domain.equals("plants"), "knownDomain")
                    .kebabFormat(name, "name"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return null;
            }
            LinealRank linealRank = Enums.named(LinealRank.class, rank);
            if (domain.equals("insects")) {
                if (methodObserver.state(s -> s
                        .isTrue(linealRank, InsectRankName::isInsectRank, "insectRank"))
                        .observe(Level.WARN)
                        .isNotValid()) {
                    return null;
                }
                return new EntityRef(new InsectsDomain(), (EntityName) InsectRankName.of(name, linealRank));
            }
            if (methodObserver.state(s -> s
                    .isTrue(linealRank, PlantRankName::isPlantRank, "plantRank"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return null;
            }
            return new EntityRef(new PlantsDomain(), (EntityName) PlantRankName.of(name, linealRank));
        }
    }
}
