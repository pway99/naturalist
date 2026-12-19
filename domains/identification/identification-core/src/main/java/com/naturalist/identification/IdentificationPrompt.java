package com.naturalist.identification;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.ddd.WebAddress;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.Identification;
import com.naturalist.vision.ToolResult;
import com.naturalist.vision.ToolSchema;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The one neutral vision call every photo makes: a naturalist's prompt naming the target words, the
 * {@code propose_identification} tool with each receiver's extras block, and the parse of the model's reply.
 */
final class IdentificationPrompt {

    static final String TOOL_NAME = "propose_identification";

    /** Bumped whenever the prompt or the tool's wording changes; stored beside a model's answer. */
    static final String PROMPT_VERSION = "2026-12-15.2";

    /** What a reply says the photo shows when it flags an address without naming it. */
    static final String ADDRESS_NOT_NAMED = "something that may show an address (the reply did not say what)";

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Observer observer = Observer.forClass(IdentificationPrompt.class);

    private static final String SCHEMA = """
            {
              "type": "object",
              "required": ["outcome", "revealsAddress", "kingdom", "identifiedRank", "commonName",
                           "descriptionPreschool", "descriptionElementary",
                           "descriptionSecondary", "descriptionUniversity",
                           "features", "confidence", "evidence"],
              "properties": {
                "outcome":                 { "type": "string", "enum": ["IDENTIFIED", "NOT_FOUND", "TOO_MANY"], "description": "IDENTIFIED when you found the target and identified it; NOT_FOUND when the target is not in the photo; TOO_MANY when no single organism matches the target" },
                "revealsAddress":          { "type": "boolean", "description": "True when any street name, house or address number (mailbox numbers included) or licence plate number on a car is readable in the photo" },
                "addressSeen":             { "type": ["string", "null"], "description": "What address you could read and where, e.g. house number on the porch post. Required when revealsAddress is true." },
                "replyNote":               { "type": ["string", "null"], "description": "When outcome is NOT_FOUND or TOO_MANY: one or two plain sentences to the naturalist on what you do see, so they can try again with different words. Null when IDENTIFIED." },
                "kingdom":                 { "type": "string", "description": "Kingdom, e.g. Animalia or Plantae" },
                "class":                   { "type": ["string", "null"], "description": "Class, e.g. Insecta, Arachnida or Magnoliopsida" },
                "order":                   { "type": ["string", "null"], "description": "Order, e.g. Lepidoptera. Required for ORDER, FAMILY, GENUS and SPECIES ranks." },
                "family":                  { "type": ["string", "null"], "description": "Family, e.g. Papilionidae. Required for FAMILY, GENUS and SPECIES ranks." },
                "genus":                   { "type": ["string", "null"], "description": "Genus, e.g. Battus. Required for GENUS and SPECIES ranks, null otherwise." },
                "species":                 { "type": ["string", "null"], "description": "The full binomial, e.g. Battus philenor. Required for SPECIES rank, null otherwise." },
                "identifiedRank":          { "type": "string", "enum": ["ORDER", "FAMILY", "GENUS", "SPECIES"], "description": "The most specific Linnaean rank you can confidently identify" },
                "commonName":              { "type": "string", "description": "Most widely used common name for the identified rank" },
                "descriptionPreschool":    { "type": "string", "description": "Durrell preschool-level description (simple, sensory, wonder-focused)" },
                "descriptionElementary":   { "type": "string", "description": "Durrell elementary-level description (observable features, life cycle basics)" },
                "descriptionSecondary":    { "type": "string", "description": "Durrell secondary-level description (ecology, adaptations, relationships)" },
                "descriptionUniversity":   { "type": "string", "description": "Durrell university-level description (taxonomy, research context, conservation)" },
                "features":                { "type": "array", "items": { "type": "string" }, "description": "Morphological field marks observed, ordered conspicuous to diagnostic" },
                "confidence":              { "type": "number", "minimum": 0, "maximum": 1, "description": "Confidence in identification (0.0-1.0)" },
                "evidence":                { "type": "string", "description": "Which visible features support this identification" },
                "alternatives":            { "type": ["string", "null"], "description": "JSON array of alternative candidates with name, commonName and confidence, or null if highly confident" },
                "sightingNotes":           { "type": ["string", "null"], "description": "Notable observations about this sighting" },
                "referenceUrl":            { "type": ["string", "null"], "description": "URL to the most relevant authoritative reference page for this taxon (e.g. https://eol.org/pages/7467 for Carabidae). Suggest the single best page from EOL, iNaturalist, or Wikipedia. Only include URLs with predictable structure — avoid sites with opaque numeric IDs." },
                "routingNote":             { "type": ["string", "null"], "description": "One sentence a child can read on what kind of organism this is and why, e.g. Spiders are arachnids, not insects: eight legs, two body parts" }
              }
            }
            """;

    /** The common fields' names: a reply's object under one of these is never a receiver's extras block. */
    private static final Set<String> BASE_FIELDS = baseFields();

    private IdentificationPrompt() {
    }

    private static Set<String> baseFields() {
        try {
            Set<String> names = new LinkedHashSet<String>();
            MAPPER.readTree(SCHEMA).get("properties").fieldNames().forEachRemaining(names::add);
            return Set.copyOf(names);
        } catch (JsonProcessingException e) {
            observer.noticeError("baseFields", "jsonParse", e, Handling.WRAPPED);
            throw new IllegalStateException("The identification tool's schema is not JSON", e);
        }
    }

    /** The {@code propose_identification} tool, with each receiver's extras as an optional object named by its key. */
    static ToolSchema toolSchema(List<ReceiverExtras> extras) {
        MethodObserver methodObserver = observer.forMethod("toolSchema");
        methodObserver.arguments(a -> a
                .notNull(extras, "extras")
                .whenNotNull(extras, c -> c.valueObjectCollection(extras, "extras")))
                .throwWhenInvalid();
        try {
            ObjectNode schema = (ObjectNode) MAPPER.readTree(SCHEMA);
            ObjectNode properties = (ObjectNode) schema.get("properties");
            for (ReceiverExtras receiverExtras : extras) {
                JsonNode fields = MAPPER.readTree(receiverExtras.schemaJson());
                // a receiver's block named like a common field, or one that is not an object: a wiring defect
                methodObserver.state(s -> s
                        .isFalse(properties.has(receiverExtras.key()), "extrasKeyUnique")
                        .isTrue(fields.isObject(), "extrasSchemaIsObject"))
                        .throwWhenInvalid();
                ObjectNode block = properties.putObject(receiverExtras.key());
                block.put("type", "object");
                block.put("description", receiverExtras.instruction());
                block.set("properties", fields);
            }
            return new ToolSchema(TOOL_NAME,
                    "Propose an identification of the organism the naturalist asked about in the photograph.",
                    MAPPER.writeValueAsString(schema));
        } catch (JsonProcessingException e) {
            methodObserver.noticeError("jsonParse", e, Handling.WRAPPED);
            throw new IllegalStateException("A receiver's extras schema is not JSON", e);
        }
    }

    /**
     * A naturalist's prompt: the target words quoted, the location context when there is one, and the
     * receivers' expert words ("entomologist").
     */
    static String systemPrompt(String target, @Nullable String location, List<String> expertWords) {
        observer.arguments("systemPrompt", a -> a
                .notBlank(target, "target")
                .notNull(expertWords, "expertWords")
                .isTrue(expertWords, w -> w.stream().allMatch(StringUtils::isNotBlank), "expertWordsNotBlank"))
                .throwWhenInvalid();
        String experts = expertWords.isEmpty() ? ""
                : "You bring the eye of " + withArticles(expertWords) + ".\n";
        String prompt = """
                You are an expert naturalist assisting a naturalist in identifying organisms
                from photographs.
                """ + experts + """

                The naturalist asked you to identify: "%s"

                1. Find the organism those words describe. Set outcome:
                   - IDENTIFIED: you found it and identified it;
                   - NOT_FOUND: the target is not in the photo;
                   - TOO_MANY: no single organism in the photo matches the target.
                   When NOT_FOUND or TOO_MANY, say in replyNote what you do see, in one or two
                   plain sentences, so the naturalist can try again with different words.
                2. Check the whole photo for an address. Set revealsAddress to true when any
                   street name, house or address number (mailbox numbers included) or
                   licence plate number on a car is readable, and say what you saw and where in
                   addressSeen (e.g. "house number on the porch post"). Otherwise false.
                3. Examine the organism carefully, noting morphological features (body shape,
                   coloration, legs, wings, antennae, leaves, flowers, bark).
                4. Consider the geographic location if provided -- use it to narrow range maps
                   and eliminate look-alike species from other regions.
                5. Give its lineage from kingdom down (kingdom, class, order, family, genus,
                   species as the full binomial) and identify to the MOST SPECIFIC Linnaean
                   rank your confidence supports:
                   - SPECIES: you can confidently name the species (e.g. Battus philenor)
                   - GENUS: you can identify the genus but not the species
                   - FAMILY: you can identify the family but not the genus
                   - ORDER: you can only identify the order
                   Set identifiedRank accordingly. Only provide genus/species fields when
                   your identifiedRank includes them. Do NOT guess a species if you are
                   not confident -- identify at family or order level instead.
                6. Provide four Durrell-level descriptions for the identified rank:
                   - Preschool: simple, sensory, wonder-focused (what a 4-year-old would notice)
                   - Elementary: observable features, life cycle basics (what a 10-year-old learns)
                   - Secondary: ecology, adaptations, relationships (high school biology level)
                   - University: taxonomy, research context, conservation status (expert level)
                7. List the morphological features you observed in the photo, ordered from
                   most conspicuous to most diagnostic. These should be specific, normalised
                   field marks (e.g. "halteres", "clubbed antennae", "elytra").
                8. Assess your confidence honestly. Below 0.7, name the specific features you
                   cannot confirm from the photo.
                9. List alternative candidates if confidence is below 0.9.
                10. Fill the extras block of the group the subject belongs to, and leave the
                    other groups' blocks out.
                11. Write routingNote as one sentence a child can read on what kind of organism
                    this is and why, e.g. "Spiders are arachnids, not insects: eight legs, two
                    body parts".
                12. If you know the URL to an authoritative reference page for this taxon
                    (e.g. Encyclopedia of Life, iNaturalist, Wikipedia), include it as
                    referenceUrl. Only include URLs you are confident are correct — do
                    not guess numeric page IDs.

                Use the %s tool to return your identification.
                """.formatted(target.strip(), TOOL_NAME);
        if (StringUtils.isNotBlank(location)) {
            prompt += "\nLocation context: " + location;
        }
        return prompt;
    }

    /** What is said beside the photo: which organism, in no group's words, and where it was when that is known. */
    static String userPrompt(@Nullable String location) {
        String prompt = "Identify the organism the naturalist asked for.";
        return StringUtils.isBlank(location) ? prompt : prompt + " Location: " + location;
    }

    /**
     * The model's reply. A reply that is not JSON throws: the identification failed after the call was spent. A
     * reply that names no known outcome is handed on with a null outcome, for the pipeline to refuse when it
     * observes the reply. A missing or non-boolean {@code revealsAddress} counts as revealing one.
     */
    static IdentificationReply parse(ToolResult result) {
        MethodObserver methodObserver = observer.forMethod("parse");
        methodObserver.arguments(a -> a.valueObject(result, "result")).throwWhenInvalid();
        JsonNode node;
        try {
            node = MAPPER.readTree(result.argumentsJson());
        } catch (JsonProcessingException e) {
            methodObserver.noticeError("jsonParse", e, Handling.WRAPPED);
            throw new IllegalStateException("The identification reply is not JSON", e);
        }
        IdentificationReply.Outcome outcome = outcomeOf(node);

        JsonNode reveals = node.get("revealsAddress");
        boolean answered = reveals != null && reveals.isBoolean();
        boolean revealsAddress = !answered || reveals.booleanValue();
        String named = text(node, "addressSeen");
        // a reply that leaves the address question open is treated as showing one: the photo is never kept
        methodObserver.state(s -> s
                .isTrue(answered, "revealsAddressAnswered")
                .isTrue(!revealsAddress || StringUtils.isNotBlank(named), "addressSeenNamed"))
                .observe(Level.WARN);
        String addressSeen = revealsAddress && StringUtils.isBlank(named) ? ADDRESS_NOT_NAMED : named;

        ProposedAnswer answer = outcome == IdentificationReply.Outcome.IDENTIFIED ? answerOf(node) : null;
        // the model's words when it did not identify the target: shown to the naturalist, cut to the length kept
        String note = outcome == IdentificationReply.Outcome.IDENTIFIED ? null
                : StringUtils.defaultIfBlank(text(node, "replyNote"), null);
        methodObserver.state(s -> s
                .maxLength(note, IdentificationOutcome.NotKept.MAX_MODEL_NOTE_LENGTH, "replyNoteLength"))
                .observe(Level.WARN);
        String modelNote = note == null ? null
                : StringUtils.abbreviate(note.strip(), IdentificationOutcome.NotKept.MAX_MODEL_NOTE_LENGTH);
        return new IdentificationReply(outcome, Boolean.valueOf(revealsAddress), addressSeen, answer, modelNote);
    }

    private static IdentificationReply.@Nullable Outcome outcomeOf(JsonNode node) {
        String outcome = text(node, "outcome");
        for (IdentificationReply.Outcome known : IdentificationReply.Outcome.values()) {
            if (known.name().equals(outcome)) {
                return known;
            }
        }
        return null;
    }

    /** The proposal as the model wrote it, handed on unchecked: the pipeline observes it before use. */
    private static ProposedAnswer answerOf(JsonNode node) {
        EolProposedLineage lineage = new EolProposedLineage(text(node, "kingdom"), text(node, "class"),
                text(node, "order"), text(node, "family"), text(node, "genus"), text(node, "species"));
        Description description = new Description(
                text(node, "descriptionPreschool"),
                text(node, "descriptionElementary"),
                text(node, "descriptionSecondary"),
                text(node, "descriptionUniversity"));
        List<String> features = new ArrayList<String>();
        if (node.hasNonNull("features") && node.get("features").isArray()) {
            for (JsonNode feature : node.get("features")) {
                if (feature.isTextual() && !feature.asText().isBlank()) {
                    features.add(feature.asText());
                }
            }
        }
        // A missing or non-numeric confidence is handed on as null; ProposedAnswer's invariants refuse it.
        Double confidence = node.hasNonNull("confidence") && node.get("confidence").isNumber()
                ? node.get("confidence").asDouble() : null;
        // handed on as written: a malformed address is the consumer's to count and leave out
        String referenceUrl = text(node, "referenceUrl");
        return new ProposedAnswer(lineage,
                upper(text(node, "identifiedRank")),
                text(node, "commonName"),
                description,
                List.copyOf(features),
                confidence,
                text(node, "evidence"),
                parseAlternatives(node),
                text(node, "sightingNotes"),
                StringUtils.isBlank(referenceUrl) ? null : WebAddress.of(referenceUrl),
                text(node, "routingNote"),
                extrasOf(node));
    }

    /** Each receiver's block the model filled, by its key, as compact JSON object text; common fields are left out. */
    private static Map<String, String> extrasOf(JsonNode node) {
        Map<String, String> extras = new LinkedHashMap<String, String>();
        for (Map.Entry<String, JsonNode> property : node.properties()) {
            if (property.getValue().isObject() && !BASE_FIELDS.contains(property.getKey())) {
                extras.put(property.getKey(), property.getValue().toString());
            }
        }
        return Map.copyOf(extras);
    }

    private static List<Identification.Candidate> parseAlternatives(JsonNode node) {
        MethodObserver methodObserver = observer.forMethod("parseAlternatives");
        if (!node.hasNonNull("alternatives")) {
            return List.of();
        }
        JsonNode alt = node.get("alternatives");
        JsonNode array;
        try {
            array = alt.isTextual() ? MAPPER.readTree(alt.asText()) : alt;
        } catch (JsonProcessingException e) {
            methodObserver.noticeError("jsonParse", e, Handling.SWALLOWED);
            return List.of();
        }
        if (methodObserver.state(s -> s.isTrue(array != null && array.isArray(), "alternativesArray"))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        List<Identification.Candidate> candidates = new ArrayList<Identification.Candidate>();
        for (JsonNode candidate : array) {
            String scientificName = candidate.hasNonNull("name") ? candidate.get("name").asText() : null;
            if (methodObserver.state(s -> s.notBlank(scientificName, "candidateNamed"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                continue;
            }
            String candidateCommonName = candidate.hasNonNull("commonName") ? candidate.get("commonName").asText() : null;
            // A runner-up's confidence is optional: a missing one is handed on as null. A non-numeric one is a
            // malformed reply, counted, and handed on as null too.
            methodObserver.state(s -> s.isTrue(!candidate.hasNonNull("confidence") || candidate.get("confidence").isNumber(),
                    "confidenceNumeric")).observe(Level.WARN);
            Double candidateConfidence = candidate.hasNonNull("confidence") && candidate.get("confidence").isNumber()
                    ? candidate.get("confidence").asDouble() : null;
            candidates.add(new Identification.Candidate(scientificName, candidateCommonName, candidateConfidence));
        }
        return List.copyOf(candidates);
    }

    private static @Nullable String text(JsonNode node, String field) {
        return node.hasNonNull(field) ? node.get(field).asText() : null;
    }

    private static @Nullable String upper(@Nullable String value) {
        return value == null ? null : value.strip().toUpperCase(Locale.ROOT);
    }

    /** "an entomologist, an arachnologist and a botanist" */
    private static String withArticles(List<String> words) {
        List<String> articled = new ArrayList<String>();
        for (String word : words) {
            articled.add(("aeiou".indexOf(Character.toLowerCase(word.charAt(0))) >= 0 ? "an " : "a ") + word);
        }
        if (articled.size() == 1) {
            return articled.getFirst();
        }
        return String.join(", ", articled.subList(0, articled.size() - 1)) + " and " + articled.getLast();
    }
}
