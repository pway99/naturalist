package com.naturalist.identification;

import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolHierarchyRelease;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.authority.eol.hierarchy.EolRank;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.SuppressRepeatedSelect;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ValueObject;
import com.naturalist.ddd.WebAddress;
import com.naturalist.library.CitationAttribution;
import com.naturalist.library.LibraryCommand;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The one way an EOL page becomes a catalogue rank: {@link #find} the page's rank without writing anything, then
 * {@link #land} on it, creating it when no receiver holds it and citing the links. A caller decides between the two
 * whether it goes on, so a refusal of its own writes nothing. Each command builds its own from its beans.
 */
final class PageCataloguer {

    /** The note every citation of a correction's links carries, a naturalist's or an admin's. */
    static final String CORRECTION_NOTE = "Cited by a correction";

    /** {@link CitationName}'s longest slug. */
    private static final int CITATION_NAME_LENGTH = 200;

    private static final Observer observer = Observer.forClass(PageCataloguer.class);

    private final EolHierarchyQuery eol;
    private final List<IdentificationReceiver<?>> receivers;
    private final LibraryCommand libraryCommand;

    PageCataloguer(EolHierarchyQuery eol, List<IdentificationReceiver<?>> receivers, LibraryCommand libraryCommand) {
        this.eol = eol;
        this.receivers = List.copyOf(receivers);
        this.libraryCommand = libraryCommand;
    }

    /**
     * A page ready to land on.
     *
     * @param placement the page's placement in the current release
     * @param receiver  the receiver its lineage routes to
     * @param held      the rank that receiver already holds for the page, or null when it holds none
     */
    record Landing(EolPlacement placement, IdentificationReceiver<?> receiver, @Nullable EntityRef held)
            implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .readModel(placement, "placement")
                    .whenNotNull(placement, c -> c.notNull(placement.placed(), "placed"))
                    .notNull(receiver, "receiver");
        }
    }

    /**
     * Reads the page of {@code links}, checks its rank, routes it and asks the receiver for the rank it holds. Writes
     * nothing.
     *
     * @throws IdentificationRefused {@code UNKNOWN_PAGE}, {@code RANK_NOT_IDENTIFIABLE} or {@code NO_RECEIVER}
     */
    Landing find(CorrectionLinks links) {
        MethodObserver methodObserver = observer.forMethod("find");
        methodObserver.arguments(i -> i
                .valueObject(links, "links"))
                .throwWhenInvalid();

        // READ -- the page, its lineage and the release they come from; no release or no such page is refused
        EolPlacement placement = pagePlacement(links.page())
                .orElseThrow(() -> refused(methodObserver, "pageKnown",
                        new IdentificationRefused(IdentificationRefused.Reason.UNKNOWN_PAGE,
                                NamedValues.value(links.page()), null)));
        EolTaxon taxon = placement.placed();
        methodObserver.state(s -> s
                .readModel(placement, "placement")
                .notNull(taxon, "placed"))
                .throwWhenInvalid();

        // RANK -- one the receivers identify to; checked before any receiver is asked, which refuses any other rank
        if (!isIdentifiableRank(taxon.rank())) {
            throw refused(methodObserver, "identifiableRank",
                    new IdentificationRefused(IdentificationRefused.Reason.RANK_NOT_IDENTIFIABLE,
                            taxon.rank() == null ? null : NamedValues.value(taxon.rank()), null));
        }

        // ROUTE -- by the page's own lineage: it is EOL's page, so there is no homonym to guess between
        IdentificationReceiver<?> receiver = ReceiverRouting.route(placement, receivers)
                .orElseThrow(() -> refused(methodObserver, "pageRoutable",
                        new IdentificationRefused(IdentificationRefused.Reason.NO_RECEIVER, null, null)));

        // ALREADY CATALOGUED -- nothing is written, charged or called for a rank the receiver holds
        Optional<EntityRef> catalogued = receiver.catalogued(placement);
        methodObserver.state(s -> s.isTrue(catalogued.isEmpty(), "notYetCatalogued")).observe(Level.INFO);
        return new Landing(placement, receiver, catalogued.orElse(null));
    }

    /**
     * The landing's rank: the one held, else one created by the receiver. Either way every link is then cited for it,
     * after whatever the receiver returned.
     *
     * @param naturalist      who named the page, or null when an admin did
     * @param beforeModelCall run by the receiver immediately before its first model call, and not at all when none is
     *                        made
     * @return the landed rank
     */
    EntityRef land(Landing landing, CorrectionLinks links, @Nullable NaturalistName naturalist,
                   Runnable beforeModelCall) {
        observer.arguments("land", i -> i
                .valueObject(landing, "landing")
                .valueObject(links, "links")
                .entityNameOrNull(naturalist, "naturalist")
                .notNull(beforeModelCall, "beforeModelCall"))
                .throwWhenInvalid();

        EntityRef landed = landing.held();
        List<RankCitation> citations = new ArrayList<RankCitation>();
        if (landed == null) {
            Catalogued created = create(landing.receiver(), new PagePlacement(landing.placement(), naturalist),
                    beforeModelCall);
            landed = created.landed();
            citations.addAll(created.citations());
        }

        // CITE -- what the receiver returned, then every link, the EOL page included, for the landed rank
        citations.addAll(linkCitations(landing.receiver(), landed, landing.placement(), links));
        attribute(citations);
        return landed;
    }

    /** The page's placement in the current release: empty when no release is imported or it holds no such page. */
    private Optional<EolPlacement> pagePlacement(EolPageId page) {
        Optional<EolHierarchyRelease> release = eol.releases().current();
        if (release.isEmpty()) {
            return Optional.empty();
        }
        Optional<EolTaxon> taxon = eol.taxa().byPageId(page);
        Optional<EolLineage> lineage = eol.taxa().lineage(page);
        if (taxon.isEmpty() || lineage.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new EolPlacement(taxon.get(), lineage.get(), List.of(), release.get().name()));
    }

    /** True when EOL's rank is one of the ranks the receivers identify to. */
    private static boolean isIdentifiableRank(@Nullable EolRank rank) {
        return rank != null && rank.isValid()
                && ProposedAnswer.IDENTIFIABLE_RANKS.contains(NamedValues.value(rank).toUpperCase(Locale.ROOT));
    }

    /**
     * Counts a page's refusal as a decision of {@link #find} (ERROR, J2) and returns it to throw. A refusal of
     * the page itself spends nothing, so no usage event is written: only the budget gate writes one.
     */
    private static IdentificationRefused refused(MethodObserver methodObserver, String check,
                                                 IdentificationRefused refused) {
        methodObserver.refused(check).throwWhenInvalid(() -> refused);
        return refused;
    }

    /**
     * The receiver's page write: prepare outside any transaction (its one description call, before which it runs
     * {@code beforeModelCall}), then commit. Returns what it saved, with the citations left to write.
     */
    private static <P> Catalogued create(IdentificationReceiver<P> receiver, PagePlacement page,
                                         Runnable beforeModelCall) {
        observer.arguments("create", i -> i
                .notNull(receiver, "receiver")
                .valueObject(page, "page")
                .notNull(beforeModelCall, "beforeModelCall"))
                .throwWhenInvalid();
        P prepared = receiver.prepare(page, beforeModelCall);
        return observed(receiver.commit(prepared));
    }

    /**
     * What a receiver's commit returned, for this cataloguer or the identification pipeline, safe to read. Its ranks
     * are saved, so a broken rule is counted at WARN and never thrown: a missing list of citations is read as empty,
     * and anything else is handed on as it is.
     */
    static Catalogued observed(@Nullable Catalogued catalogued) {
        return observer.arguments("observed", i -> i
                .valueObject(catalogued, "catalogued"))
                .observe(Level.WARN)
                .whenValid(() -> catalogued)
                .otherwise(() -> catalogued == null ? new Catalogued(null, List.of())
                        : catalogued.citations() == null ? new Catalogued(catalogued.landed(), List.of()) : catalogued);
    }

    /**
     * Writes each citation for its rank, in its own library transaction. One that is missing or breaks its own rules is
     * counted at WARN and never sent; one that fails to write is counted too. The rest proceed: the ranks are saved
     * either way.
     */
    @SuppressRepeatedSelect(reason = "Each citation attributes in its own transaction, so one failure leaves the "
            + "others standing; a correction carries at most CorrectionLinks.MAX_LINKS links, and a receiver returns "
            + "only those of one identification's few ranks and their facts.")
    void attribute(List<RankCitation> citations) {
        MethodObserver methodObserver = observer.forMethod("attribute");
        if (methodObserver.arguments(i -> i
                .notNull(citations, "citations"))
                .observe(Level.WARN)
                .isNotValid()) {
            return;
        }
        List<RankCitation> valid = citations.stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, citation) -> i.valueObject(citation, "citation")))
                .toList();
        for (RankCitation citation : valid) {
            try {
                libraryCommand.attributeCitation(
                        new CitationAttribution(citation.source(), citation.rank(), citation.note()));
            } catch (RuntimeException e) {
                methodObserver.noticeError("citationAttribute", e, Handling.SWALLOWED);
            }
        }
    }

    /**
     * Every link of the correction as a citation for {@code landed}, the EOL page first: the page as the receiver's own
     * identifications cite it ({@link IdentificationReceiver#pageCitation}), so it is never cited twice; every other
     * link under a source named for its host. A citation that fails to build is counted and left out. A broken argument
     * is counted at WARN and none is built: the rank is saved, so nothing here throws.
     */
    private static List<RankCitation> linkCitations(IdentificationReceiver<?> receiver, EntityRef landed,
                                                    EolPlacement placement, CorrectionLinks links) {
        MethodObserver methodObserver = observer.forMethod("linkCitations");
        if (methodObserver.arguments(i -> i
                .notNull(receiver, "receiver")
                .valueObject(landed, "landed")
                .readModel(placement, "placement")
                .valueObject(links, "links"))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        String rankSlug = NamedValues.value(landed.name());
        String canonicalName = placement.placed() == null ? rankSlug : placement.placed().canonicalName();
        List<Supplier<OnlineSource>> sources = new ArrayList<Supplier<OnlineSource>>();
        sources.add(() -> receiver.pageCitation(landed, placement));
        for (WebAddress link : links.citations()) {
            sources.add(() -> linkCitation(link, rankSlug, canonicalName));
        }
        List<RankCitation> citations = new ArrayList<RankCitation>();
        for (Supplier<OnlineSource> source : sources) {
            try {
                citations.add(new RankCitation(landed, source.get(), CORRECTION_NOTE));
            } catch (RuntimeException e) {
                methodObserver.noticeError("citationBuild", e, Handling.SWALLOWED);
            }
        }
        return citations;
    }

    /**
     * A link other than the EOL page, as a citation: its source is its host (lowercased, without {@code www.}), and
     * its slug {@code <host slug>-<rank slug>-<first 8 hex of the link's SHA-256>}, so each link is cited once per
     * rank.
     */
    private static OnlineSource linkCitation(WebAddress link, String rankSlug, String title) {
        MethodObserver methodObserver = observer.forMethod("linkCitation");
        methodObserver.arguments(a -> a
                .namedValue(link, "link")
                .notBlank(rankSlug, "rankSlug")
                .notBlank(title, "title"))
                .throwWhenInvalid();
        String address = NamedValues.value(link);
        String host = StringUtils.removeStartIgnoreCase(URI.create(address).getHost(), "www.");
        methodObserver.state(s -> s
                .notBlank(host, "host"))
                .throwWhenInvalid();
        String hostSlug = slug(host.toLowerCase(Locale.ROOT), AuthoritySource.MAX_ID_LENGTH);
        String hash = HexFormat.of().formatHex(sha256(address)).substring(0, 8);
        String name = slug(hostSlug + "-" + rankSlug, CITATION_NAME_LENGTH - hash.length() - 1) + "-" + hash;
        AuthoritySource source = new AuthoritySource(hostSlug,
                StringUtils.truncate(host, AuthoritySource.MAX_DISPLAY_NAME_LENGTH));
        return new OnlineSource(CitationName.of(name), new AuthorityReference(source, link),
                title + " -- " + host, null, null, null);
    }

    /** {@code text} as a kebab-case slug of at most {@code maxLength} characters. */
    private static String slug(String text, int maxLength) {
        String kebab = StringUtils.strip(text.replaceAll("[^a-z0-9]+", "-"), "-");
        return StringUtils.stripEnd(StringUtils.truncate(kebab, maxLength), "-");
    }

    private static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            // every Java platform must provide SHA-256
            observer.noticeError("sha256", "messageDigest", e, Handling.WRAPPED);
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
