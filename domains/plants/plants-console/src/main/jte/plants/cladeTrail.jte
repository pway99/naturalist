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
            label = "What is this Tree of Life row?",
            text = "This row is the <strong>phylogenetic tree of life</strong> — the real evolutionary"
                + " branches — shown parallel to the Linnaean rank ladder. Each name opens that clade's"
                + " page (its organisms and narrower clades); hover to drill straight into a narrower"
                + " clade. It runs up to <em>Eukaryota</em>, the shared root where plants and animals"
                + " meet, so you can cross to the insect side. In plants, every branch between"
                + " <em>Kingdom</em> and <em>Order</em> is a rank-free clade sitting where Phylum and"
                + " Class would be — which is why a plant order has no Class rank above it.",
            moreHref = "/concepts/class",
            moreLabel = "What is a class? →")
    </nav>
@endif
