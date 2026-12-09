@import com.naturalist.ddd.NamedValues
@import com.naturalist.clades.Clade
@import com.naturalist.library.CladeStep
@import com.naturalist.arachnids.ArachnidCladeTree
@import java.util.List

@param List<CladeStep> cladeTrail = java.util.List.of()
@param Clade current = null

<%-- The phylogenetic tree-of-life row, distinct from the rank ladder. Each node links to the console that
     owns its page (ArachnidCladeTree.pageUrl: Arachnida and below here, plant clades to /plants/clades, the
     other animal clades to /insects/clades). Hover or focus opens a dropdown of the node's narrower clades. --%>
@if(!cladeTrail.isEmpty())
    <nav class="clade-trail" aria-label="Phylogenetic lineage">
        <span class="clade-trail-label">Tree of life</span>
        @for(int i = 0; i < cladeTrail.size(); i++)
            @if(i > 0)
                <span class="clade-trail-sep" aria-hidden="true">›</span>
            @endif
            !{var node = cladeTrail.get(i);}
            !{var narrower = ArachnidCladeTree.narrower(Clade.of(NamedValues.value(node.name())));}
            <span class="clade-node">
                @if(current != null && NamedValues.value(node.name()).equals(current.slug()))
                    <span class="clade-trail-node clade-trail-current"><strong>${node.displayName()}</strong></span>
                @else
                    <a class="clade-trail-node" href="${ArachnidCladeTree.pageUrl(Clade.of(NamedValues.value(node.name())))}">${node.displayName()}</a>
                @endif
                @if(!narrower.isEmpty())
                    <span class="clade-node-caret" aria-hidden="true">▾</span>
                    <span class="clade-menu" role="menu">
                        @for(var child : narrower)
                            <a role="menuitem" href="${ArachnidCladeTree.pageUrl(child)}">${child.displayName()}</a>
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
