package com.naturalist.eol.importer;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolLandmark;
import com.naturalist.authority.eol.hierarchy.EolSynonymName;
import com.naturalist.authority.eol.hierarchy.EolTaxonName;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Decides what one Dynamic Hierarchy row is: an accepted taxon, a synonym, or a row the importer leaves out, and why.
 * It checks the row against the data facts the importer relies on; whether a parent or accepted taxon exists is a
 * question about the whole file, which {@link StructureChecks} answers.
 *
 * <p>The checks run in this order, and the first that fails names the rejection: the status, the identifier (shaped
 * as the status says), the names, then the accepted row's parent, page id and landmark, or the synonym's accepted taxon
 * and parent. An {@code eolID} that is blank or the literal {@code new} means the taxon has no page yet: it is
 * accepted without a page id, not rejected.
 */
public final class DhRowCheck {

    /** The DH's root, Life: the one accepted taxon with no parent. */
    static final String ROOT = "EOL-000000000001";

    static final String ACCEPTED = "accepted";
    static final String NOT_ACCEPTED = "not accepted";
    static final String NO_PAGE_YET = "new";

    private static final Pattern TAXON_ID = Pattern.compile("EOL-[0-9]{12}");
    private static final Pattern SYNONYM_ID = Pattern.compile("SYN-[0-9]{12}");

    private DhRowCheck() {
    }

    /** Why a row is left out. {@link #constraint()} is the rule it broke, as the importer's count names it. */
    public enum Rejection {
        BAD_TAXON_ID("wellFormedTaxonId"),
        UNKNOWN_STATUS("knownStatus"),
        ACCEPTED_WITHOUT_PARENT("acceptedHasParent"),
        SYNONYM_WITHOUT_ACCEPTED("synonymHasAcceptedTaxon"),
        SYNONYM_WITH_PARENT("synonymHasNoParent"),
        BAD_PAGE_ID("validPageId"),
        BAD_LANDMARK("validLandmark"),
        BLANK_NAME("namePresent");

        private final String constraint;

        Rejection(String constraint) {
            this.constraint = constraint;
        }

        public String constraint() {
            return constraint;
        }
    }

    /** What a row is. */
    public sealed interface Checked permits Accepted, Synonym, Rejected {
        DhRow row();
    }

    /**
     * An accepted taxon. {@code parent} is the parent's slug as written (lowercased), null only for the root; it may
     * name a taxon the file lacks, which {@link StructureChecks} finds.
     */
    public record Accepted(DhRow row, EolTaxonName name, @Nullable String parent, @Nullable EolPageId pageId,
                           @Nullable EolLandmark landmark) implements Checked {
    }

    /** A synonym of {@code acceptedTaxon}, the accepted taxon's slug as written (lowercased). */
    public record Synonym(DhRow row, EolSynonymName name, String acceptedTaxon) implements Checked {
    }

    /** A row left out, and why. */
    public record Rejected(DhRow row, Rejection rejection) implements Checked {
    }

    public static Checked check(DhRow row) {
        String status = row.taxonomicStatus();
        if (ACCEPTED.equals(status)) {
            return checkAccepted(row);
        }
        if (NOT_ACCEPTED.equals(status)) {
            return checkSynonym(row);
        }
        return new Rejected(row, Rejection.UNKNOWN_STATUS);
    }

    private static Checked checkAccepted(DhRow row) {
        if (!TAXON_ID.matcher(row.taxonId()).matches()) {
            return new Rejected(row, Rejection.BAD_TAXON_ID);
        }
        if (namesBlank(row)) {
            return new Rejected(row, Rejection.BLANK_NAME);
        }
        boolean root = ROOT.equals(row.taxonId());
        if (!root && StringUtils.isBlank(row.parentNameUsageId())) {
            return new Rejected(row, Rejection.ACCEPTED_WITHOUT_PARENT);
        }
        EolPageId pageId = null;
        if (!row.eolId().isBlank() && !NO_PAGE_YET.equals(row.eolId())) {
            pageId = EolPageId.of(row.eolId());
            if (!pageId.isValid()) {
                return new Rejected(row, Rejection.BAD_PAGE_ID);
            }
        }
        EolLandmark landmark = null;
        if (!row.landmark().isBlank()) {
            landmark = EolLandmark.of(row.landmark());
            if (!landmark.isValid()) {
                return new Rejected(row, Rejection.BAD_LANDMARK);
            }
        }
        String parent = StringUtils.isBlank(row.parentNameUsageId())
                ? null : row.parentNameUsageId().strip().toLowerCase(Locale.ROOT);
        return new Accepted(row, EolTaxonName.fromTaxonId(row.taxonId()), parent, pageId, landmark);
    }

    private static Checked checkSynonym(DhRow row) {
        if (!SYNONYM_ID.matcher(row.taxonId()).matches()) {
            return new Rejected(row, Rejection.BAD_TAXON_ID);
        }
        if (namesBlank(row)) {
            return new Rejected(row, Rejection.BLANK_NAME);
        }
        if (StringUtils.isBlank(row.acceptedNameUsageId())) {
            return new Rejected(row, Rejection.SYNONYM_WITHOUT_ACCEPTED);
        }
        if (!StringUtils.isBlank(row.parentNameUsageId())) {
            return new Rejected(row, Rejection.SYNONYM_WITH_PARENT);
        }
        return new Synonym(row, EolSynonymName.fromTaxonId(row.taxonId()),
                row.acceptedNameUsageId().strip().toLowerCase(Locale.ROOT));
    }

    private static boolean namesBlank(DhRow row) {
        return StringUtils.isBlank(row.scientificName()) || StringUtils.isBlank(row.canonicalName());
    }
}
