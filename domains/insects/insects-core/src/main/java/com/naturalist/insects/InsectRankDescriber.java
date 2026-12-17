package com.naturalist.insects;

import com.naturalist.authority.AuthorityContent;
import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.ExternalAuthority;
import com.naturalist.authority.OnlineSource;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.SuppressRepeatedSelect;
import com.naturalist.ddd.EntityName;
import com.naturalist.identification.RankDescription;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.library.CitationAttribution;
import com.naturalist.library.LibraryCommand;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Observer;
import com.naturalist.textgeneration.TextGenerationService;

import java.util.List;
import java.util.Set;

/**
 * Describes an insect rank from what the authority says of it, and cites the facts that description uses.
 * The receiver describes the parent ranks it creates through here; a redescribe command reuses the same two steps.
 */
@DomainService
class InsectRankDescriber {

    /** The note on a citation attributed for a fact a rank's description uses. */
    static final String FACT_NOTE = "A TraitBank fact its description uses";

    private static final String EXPERT_WORD = "entomologist";

    private static final InsectsDomain INSECTS_DOMAIN = new InsectsDomain();

    private static final Observer observer = Observer.forClass(InsectRankDescriber.class);

    /** A rank's written description, with the citations of the facts it states. */
    record DescribedRank(RankDescription written, List<OnlineSource> citations) {
    }

    private final ExternalAuthority externalAuthority;
    private final RankDescriptionWriter rankDescriptionWriter;
    private final LibraryCommand libraryCommand;

    InsectRankDescriber(ExternalAuthority externalAuthority,
                        TextGenerationService textGeneration,
                        LibraryCommand libraryCommand) {
        observer.arguments("constructor", i -> i
                .notNull(externalAuthority, "externalAuthority")
                .notNull(textGeneration, "textGeneration")
                .notNull(libraryCommand, "libraryCommand"))
                .throwWhenInvalid();
        this.externalAuthority = externalAuthority;
        this.rankDescriptionWriter = new RankDescriptionWriter(textGeneration);
        this.libraryCommand = libraryCommand;
    }

    /**
     * Writes {@code rank}'s description from the authority's content for it. A rank the authority does not know,
     * or any failure on the way, answers the placeholder and no citations: identification never waits on this.
     */
    DescribedRank describe(InsectRankName rank, String displayName) {
        observer.arguments("describe", i -> i
                .notNull(rank, "rank")
                .notBlank(displayName, "displayName"))
                .throwWhenInvalid();
        try {
            Set<AuthorityReference> refs = externalAuthority.lookup((EntityName) rank);
            if (refs.isEmpty()) {
                return placeholder();
            }
            AuthorityContent content = externalAuthority.fetchContent(refs.iterator().next());
            RankDescription written = rankDescriptionWriter.describe(displayName, EXPERT_WORD, content.content(), null);
            // a placeholder states none of the facts, so it cites none
            return new DescribedRank(written, Boolean.TRUE.equals(written.fallback()) ? List.of() : content.citations());
        } catch (Exception e) {
            observer.noticeError("describe", "authorityEnrich", e, Handling.SWALLOWED);
            return placeholder();
        }
    }

    /** Attributes each citation to {@code rank}; one that fails is counted and the others still go on. */
    @SuppressRepeatedSelect(reason = "Each citation attributes in its own library transaction, so one failure leaves "
            + "the others standing.")
    void cite(InsectRankName rank, List<OnlineSource> citations) {
        observer.arguments("cite", i -> i
                .notNull(rank, "rank")
                .notNull(citations, "citations"))
                .throwWhenInvalid();
        for (OnlineSource citation : citations) {
            try {
                libraryCommand.attributeCitation(
                        new CitationAttribution(citation, new EntityRef(INSECTS_DOMAIN, (EntityName) rank), FACT_NOTE));
            } catch (Exception e) {
                // Degraded -- deliberately swallowed: attributeCitation is its own library transaction, so a
                // failure leaves the other citations, and the description, standing.
                observer.noticeError("cite", "citationAttribute", e, Handling.SWALLOWED);
            }
        }
    }

    private static DescribedRank placeholder() {
        return new DescribedRank(
                new RankDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION, List.of(), null, Boolean.TRUE),
                List.of());
    }
}
