@import com.naturalist.library.CladeStep
@import com.naturalist.plants.PlantCladeTrail
@import com.naturalist.plants.PlantCladeTree

@param PlantCladeTrail cladeTrail = PlantCladeTrail.none()

<%-- The phylogenetic tree-of-life row: a lineage of clade links, distinct from the
     taxonomic rank breadcrumb. Every node links to its in-console clade page (routed by
     PlantCladeTree.pageUrl on the step's region — plant clades and the shared Eukaryota
     root to /plants/clades, arachnid clades to /arachnids/clades, other animal clades to
     /insects/clades), so the row never strands the naturalist in the shared tree-of-life
     browser; a plain EOL node links out to its EOL page. On hover or keyboard focus each
     node opens a dropdown of its narrower (child) clades for quick drilling; the child
     pages also list those clades. The row runs up to Eukaryota, the shared root where the
     kingdoms meet — hovering it surfaces Animalia, the crossover to the insects. --%>
@if(!cladeTrail.lineage().isEmpty())
<nav class="clade-trail lineage-trail" aria-label="Evolutionary lineage" data-context-row="lineage">
    <span class="clade-trail-label">Evolutionary lineage</span>
    @if(cladeTrail.foldedCount() > 0)
        <input type="checkbox" id="lineage-unfold" class="lineage-toggle">
    @endif
    @for(int i = 0; i < cladeTrail.lineage().size(); i++)
        !{var step = cladeTrail.lineage().get(i);}
        !{var url = PlantCladeTree.pageUrl(step);}
        !{var rank = cladeTrail.rankOf(step);}
        @if(cladeTrail.folded(i) && !cladeTrail.folded(i - 1))
            <label for="lineage-unfold" class="lineage-more"
                   title="Show every branching point between them">› ${cladeTrail.foldedCount()} more</label>
        @endif
        <span class="lineage-step${cladeTrail.folded(i) ? " lineage-folded" : ""}">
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
                @if(cladeTrail.isCurrent(step))
                    <span class="clade-trail-node clade-trail-current"><strong>${step.displayName()}</strong></span>
                @elseif(url != null)
                    <a class="clade-trail-node" href="${url}">${step.displayName()}</a>
                @else
                    <span class="clade-trail-node">${step.displayName()}</span>
                @endif
            </span>
        </span>
    @endfor
    @if(cladeTrail.foldedCount() > 0)
        <label for="lineage-unfold" class="lineage-less" title="Fold the middle of the lineage again">fewer</label>
    @endif
    @template.components.infoPopover(
        id = "lineage-trail-help",
        label = "What is this Evolutionary lineage row?",
        text = "This row is the <strong>evolutionary lineage</strong>: every branching point of the tree"
            + " of life on the way down to this group. Each branch is a <em>clade</em>, one ancestor and"
            + " all its descendants. Some clades were also given a rank, and the label above them names it"
            + " (Kingdom <em>Plantae</em>, Kingdom <em>Animalia</em>); those are where this row meets the"
            + " rank ladder. The rest are <em>unranked clades</em>, marked \"clade\": real branching points"
            + " the seven ranks have no rung for. Open \"more\" to see every branch.",
        moreHref = "/concepts/clade-taxonomy-relation",
        moreLabel = "More on clades vs. taxonomy →")
</nav>
@endif
@if(!cladeTrail.isEmpty())
    <nav class="clade-trail" aria-label="Field-guide clades" data-context-row="clades">
        <span class="clade-trail-label">Field-guide clades</span>
        @for(int i = 0; i < cladeTrail.steps().size(); i++)
            @if(i > 0)
                <span class="clade-trail-sep" aria-hidden="true">›</span>
            @endif
            !{var node = cladeTrail.steps().get(i);}
            !{var narrower = cladeTrail.narrowerOf(node);}
            <span class="clade-node">
                @if(cladeTrail.isCurrent(node))
                    <span class="clade-trail-node clade-trail-current"><strong>${node.displayName()}</strong></span>
                @else
                    !{var url = PlantCladeTree.pageUrl(node);}
                    @if(url != null)
                        <a class="clade-trail-node" href="${url}">${node.displayName()}</a>
                    @else
                        <span class="clade-trail-node">${node.displayName()}</span>
                    @endif
                @endif
                @if(node.kind() == CladeStep.Kind.BETWEEN_RUNGS)
                    <span class="clade-trail-flag" title="Not in EOL's tree">ⓘ</span>
                @endif
                @if(!narrower.isEmpty())
                    <span class="clade-node-caret" aria-hidden="true">▾</span>
                    <span class="clade-menu" role="menu">
                        @for(var child : narrower)
                            !{var childUrl = PlantCladeTree.pageUrl(child);}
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
        @template.components.infoPopover(
            id = "clade-trail-help",
            label = "What is this Field-guide clades row?",
            text = "These are the <strong>clades this field guide teaches</strong>: the groups we have written"
                + " up, each with its own page (its organisms and narrower clades). Most stand on a branch of the"
                + " evolutionary lineage above; one from the literature that is not in that tree is marked ⓘ."
                + " It runs up to <em>Eukaryota</em>, the shared root where plants and animals meet. In plants, every branch between <em>Kingdom</em> and <em>Order</em> is a rank-free clade sitting where Phylum and Class would be — which is why a plant order has no Class rank above it."
                + " Hover a name to drill into a narrower clade.",
            moreHref = "/concepts/class",
            moreLabel = "What is a class? →")
    </nav>
@endif
