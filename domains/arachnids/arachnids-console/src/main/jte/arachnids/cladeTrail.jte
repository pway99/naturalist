@import com.naturalist.library.CladeStep
@import com.naturalist.arachnids.ArachnidCladeTrail
@import com.naturalist.arachnids.ArachnidCladeTree

@param ArachnidCladeTrail cladeTrail = ArachnidCladeTrail.none()

<%-- The phylogenetic tree-of-life row, distinct from the rank ladder. Each node links to the console that
     owns its page (ArachnidCladeTree.pageUrl on the step's region: Arachnida and below here, plant clades to
     /plants/clades, the other animal clades and the shared Eukaryota root to /insects/clades); a plain EOL
     node links out to its EOL page. Hover or focus opens a dropdown of the node's narrower clades. --%>
@if(!cladeTrail.isEmpty())
    <nav class="clade-trail" aria-label="Phylogenetic lineage">
        <span class="clade-trail-label">Tree of life</span>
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
                    !{var url = ArachnidCladeTree.pageUrl(node);}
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
                            !{var childUrl = ArachnidCladeTree.pageUrl(child);}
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
            label = "What is this Tree of Life row?",
            text = "This row is the <strong>phylogenetic tree of life</strong> — the real evolutionary"
                + " branches — shown parallel to the Linnaean rank ladder. Spiders branch off at"
                + " <em>Arachnida</em>, beside the insects rather than among them: both are arthropods,"
                + " and nothing closer. Hover a name to drill into a narrower clade.",
            moreHref = "/concepts/class",
            moreLabel = "What is a class? →")
    </nav>
@endif
