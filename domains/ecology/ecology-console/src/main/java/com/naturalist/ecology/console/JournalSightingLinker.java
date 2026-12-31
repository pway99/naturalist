package com.naturalist.ecology.console;

import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.SightingLinker;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.journal.ParticipantQuery;
import com.naturalist.ecology.journal.ParticipantRefCodec;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * The journal's new-sighting form for an entry of the relationship graph (the {@link SightingLinker} port). A catalogued
 * organism is sent as the form's first participant; one not catalogued yet can be no participant, so the form is told
 * its name as what to look for. {@link ParticipantQuery#canBeSighted} says which entries have an address at all.
 */
@DomainService
public class JournalSightingLinker implements SightingLinker {

    private static final Observer observer = Observer.forClass(JournalSightingLinker.class);

    private static final String FORM = "/journal/sightings/new";

    private final ParticipantQuery participants;
    private final ParticipantRefCodec codec;

    public JournalSightingLinker(ParticipantQuery participants, ParticipantRefCodec codec) {
        this.participants = participants;
        this.codec = codec;
    }

    @Override
    public @Nullable String linkFor(EntityRef ref, DisplayName label, boolean known) {
        MethodObserver methodObserver = observer.forMethod("linkFor");
        // an entry the form cannot take is counted and left without an address, so the graph draws the rest
        if (methodObserver.arguments(i -> i
                .valueObject(ref, "ref")
                .namedValue(label, "label"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        if (!participants.canBeSighted(ref)) {
            return null;
        }
        if (!known) {
            // the label is ours, and the form drops one it cannot take: counted, and no address rather than one that says nothing
            if (methodObserver.arguments(i -> i
                    .maxLength(NamedValues.value(label), JournalController.LOOKING_FOR_MAX, "label"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return null;
            }
            return FORM + "?lookingFor=" + encoded(NamedValues.value(label));
        }
        try {
            return FORM + "?organism=" + encoded(JournalForms.posted(ref, codec.rankOf(ref)));
        } catch (InvariantViolationException unowned) {
            // no registered domain owns the reference (counted there): it is drawn without an address
            methodObserver.noticeError("rankOf", unowned, Handling.SWALLOWED);
            return null;
        }
    }

    private static String encoded(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
