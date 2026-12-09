package com.naturalist.authority.eol;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.authority.eol.hierarchy.PublishedRelease;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * Reads one Zenodo record ({@code GET /api/records/<id>}, or {@code versions/latest} after its redirect) as a
 * {@link PublishedRelease}: {@code id}, {@code metadata.title}, {@code metadata.publication_date}, and the first
 * {@code files[]} entry's {@code key}, {@code size} and {@code checksum} without its {@code md5:} prefix. A field
 * that is missing reads as null; the consumer judges the release (its {@code invariants()}). A body that is not
 * JSON, or a date that does not parse, is a misbehaving reply and throws.
 */
final class ZenodoRecordReader {

    private static final Observer observer = Observer.forClass(ZenodoRecordReader.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String MD5_PREFIX = "md5:";

    private ZenodoRecordReader() {
    }

    static PublishedRelease read(String json) {
        MethodObserver methodObserver = observer.forMethod("read");
        methodObserver.arguments(i -> i.notNull(json, "json")).throwWhenInvalid();
        JsonNode root;
        try {
            root = JSON.readTree(json);
        } catch (JsonProcessingException e) {
            methodObserver.noticeError("jsonParse", e, Handling.WRAPPED);
            throw new IllegalStateException("Zenodo answered a body that is not JSON", e);
        }
        JsonNode metadata = root.path("metadata");
        JsonNode file = root.path("files").path(0);
        String date = text(metadata.path("publication_date"));
        LocalDate published;
        try {
            published = date == null ? null : LocalDate.parse(date);
        } catch (DateTimeParseException e) {
            methodObserver.noticeError("dateParse", e, Handling.WRAPPED);
            throw new IllegalStateException("Zenodo answered a publication date that does not parse", e);
        }
        JsonNode size = file.path("size");
        return PublishedRelease.of(text(root.path("id")), text(metadata.path("title")), published,
                text(file.path("key")), md5(text(file.path("checksum"))),
                size.isIntegralNumber() ? Long.valueOf(size.longValue()) : null);
    }

    private static @Nullable String text(JsonNode node) {
        return node.isValueNode() && !node.isNull() ? node.asText() : null;
    }

    private static @Nullable String md5(@Nullable String checksum) {
        return checksum != null && checksum.startsWith(MD5_PREFIX) ? checksum.substring(MD5_PREFIX.length()) : checksum;
    }
}
