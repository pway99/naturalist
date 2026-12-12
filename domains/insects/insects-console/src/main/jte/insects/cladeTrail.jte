@import com.naturalist.library.CladeStep
@import com.naturalist.insects.CladeTrail
@import com.naturalist.insects.CladeNav

@param CladeTrail trail

<%-- Two of the context bar's three rows, each teaching its own idea (the third, the Linnaean
     rank ladder, is breadcrumb.jte):

     1. The evolutionary lineage: EOL's tree from Eukaryota down, every branching point,
        ranked and unranked alike. Above each name sits its Linnaean rank where it holds one
        (Kingdom, Phylum, Class …), or "clade" where it holds none (Bilateria, Ecdysozoa …),
        so the reader sees where it meets the rank row. A long lineage folds its middle behind
        a "N more" toggle (a CSS-only checkbox: no script).
     2. The field-guide clades: the groups this guide has written up, each with its own page,
        and the clades from the literature we placed between EOL's rungs, flagged. On hover
        each opens a dropdown of its narrower clades.

     Our clades link to their in-console clade page (routed by CladeNav.pageUrl on the step's
     region — insect/animal clades to /insects/clades, plant clades to /plants/clades,
     arachnid clades to /arachnids/clades); a plain node of EOL's tree links to its page in our
     EOL browser. --%>
@if(!trail.lineage().isEmpty())
<nav class="clade-trail lineage-trail" aria-label="Evolutionary lineage" data-context-row="lineage">
    <span class="clade-trail-label">Evolutionary lineage</span>
    @if(trail.foldedCount() > 0)
        <input type="checkbox" id="lineage-unfold" class="lineage-toggle">
    @endif
    @for(int i = 0; i < trail.lineage().size(); i++)
        !{var step = trail.lineage().get(i);}
        !{var url = CladeNav.pageUrl(step);}
        !{var rank = trail.rankOf(step);}
        @if(trail.folded(i) && !trail.folded(i - 1))
            <label for="lineage-unfold" class="lineage-more"
                   title="Show every branching point between them">› ${trail.foldedCount()} more</label>
        @endif
        <span class="lineage-step${trail.folded(i) ? " lineage-folded" : ""}">
            @if(i > 0)
                <span class="clade-trail-sep" aria-hidden="true">›</span>
            @endif
            <span class="clade-node">
                @if(rank != null)
                    <span class="clade-rank">${rank}</span>
                @else
                    <span class="clade-rank clade-rank-none"
                          title="An unranked clade: an evolutionary branch with no Linnaean rank of its own">clade</span>
                @endif
                @if(url != null)
                    <a class="clade-trail-node" href="${url}">${step.displayName()}</a>
                @else
                    <span class="clade-trail-node">${step.displayName()}</span>
                @endif
            </span>
        </span>
    @endfor
    @if(trail.foldedCount() > 0)
        <label for="lineage-unfold" class="lineage-less" title="Fold the middle of the lineage again">fewer</label>
    @endif
    @template.components.infoPopover(
        id = "lineage-trail-help",
        label = "What is this Evolutionary lineage row?",
        text = "This row is the <strong>evolutionary lineage</strong>: every branching point of the tree"
            + " of life on the way down to this group. Each branch is a <em>clade</em>, one ancestor and"
            + " all its descendants. Some clades were also given a rank, and the label above them names it"
            + " (Kingdom <em>Animalia</em>, Phylum <em>Arthropoda</em>); those are where this row meets the"
            + " rank ladder. The rest are <em>unranked clades</em>, marked \"clade\" (<em>Bilateria</em>,"
            + " <em>Ecdysozoa</em>): real branching points the seven ranks have no rung for. Open"
            + " \"more\" to see every branch.",
        moreHref = "/concepts/clade-taxonomy-relation",
        moreLabel = "More on clades vs. taxonomy →")
</nav>
@endif
<nav class="clade-trail" aria-label="Field-guide clades" data-context-row="clades">
    <span class="clade-trail-label">Field-guide clades</span>
    @for(int i = 0; i < trail.steps().size(); i++)
        @if(i > 0)
            <span class="clade-trail-sep" aria-hidden="true">›</span>
        @endif
        !{var step = trail.steps().get(i);}
        !{var narrower = trail.narrowerOf(step);}
        !{var url = CladeNav.pageUrl(step);}
        <span class="clade-node">
            @if(url != null)
                <a class="clade-trail-node" href="${url}">${step.displayName()}</a>
            @else
                <span class="clade-trail-node">${step.displayName()}</span>
            @endif
            @if(step.kind() == CladeStep.Kind.BETWEEN_RUNGS)
                <span class="clade-trail-flag" title="Not in EOL's tree">ⓘ</span>
            @endif
            @if(!narrower.isEmpty())
                <span class="clade-node-caret" aria-hidden="true">▾</span>
                <span class="clade-menu" role="menu">
                    @for(var child : narrower)
                        !{var childUrl = CladeNav.pageUrl(child);}
                        @if(childUrl != null)
                            <a role="menuitem" href="${childUrl}">${child.displayName()}</a>
                        @else
                            <span role="menuitem">${child.displayName()}</span>
                        @endif
                    @endfor
                </span>
            @endif
        </span>
    @endfor
    @if(trail.hasGap())
        <span class="clade-trail-sep" aria-hidden="true">·</span>
        <a class="clade-trail-gap" href="/concepts/placing-clades"
           title="This lineage isn't placed in the tree of life yet — research and help map it">
            ${trail.gapLabel()} — not yet placed
        </a>
    @endif
    @template.components.infoPopover(
        id = "clade-trail-help",
        label = "What is this Field-guide clades row?",
        text = "These are the <strong>clades this field guide teaches</strong>: the groups we have written"
            + " up, each with its own page (its description, its sources, the insects in it, grouped by"
            + " rank, and its narrower clades). Most stand on a branch of the evolutionary lineage above."
            + " Some come from the literature and are not in that tree at all; they are marked ⓘ, placed"
            + " between two of its branches (like the tribe <em>Troidini</em>). Hover a name to drill into"
            + " a narrower clade.",
        moreHref = "/concepts/clade-taxonomy-relation",
        moreLabel = "More on clades vs. taxonomy →")
</nav>
