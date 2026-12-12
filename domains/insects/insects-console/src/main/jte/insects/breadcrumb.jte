@import com.naturalist.insects.BreadcrumbSegment
@import java.util.List

@param List<BreadcrumbSegment> segments

<nav class="breadcrumb-trail" aria-label="Taxonomic placement" data-context-row="ranks">
    <span class="clade-trail-label">Linnaean ranks</span>
    @for(int i = 0; i < segments.size(); i++)
        @if(i > 0)
            <span class="breadcrumb-sep" aria-hidden="true">›</span>
        @endif
        !{var s = segments.get(i);}
        <span class="breadcrumb-segment">
            @if(s.rank() != null)
                <span class="breadcrumb-rank">${s.rank()}</span>
            @endif
            <span class="clade-node">
                @if(s.currentPage())
                    <span class="breadcrumb-current"><strong>${s.label()}</strong></span>
                @elseif(s.url() != null)
                    <a href="${s.url()}">${s.label()}</a>
                @else
                    <span class="breadcrumb-name">${s.label()}</span>
                @endif
                @if(!s.peers().isEmpty())
                    <%-- other catalogues at this rank: Kingdom Animalia offers Plantae, Class Insecta Arachnida --%>
                    <span class="clade-node-caret" aria-hidden="true">▾</span>
                    <span class="clade-menu" role="menu" aria-label="Other ${s.rank() == null ? "groups" : s.rank().toLowerCase()} catalogues">
                        <span class="clade-menu-title">Other ${s.rank() == null ? "groups" : s.rank().toLowerCase() + " catalogues"}</span>
                        @for(var peer : s.peers())
                            <a role="menuitem" href="${peer.url()}">${peer.label()}</a>
                        @endfor
                    </span>
                @endif
            </span>
        </span>
    @endfor
    @template.components.infoPopover(
        id = "rank-ladder-help",
        label = "What is this row of ranks?",
        text = "This is the <strong>Linnaean rank ladder</strong> — the nested ranks every organism is"
            + " filed under, from Kingdom down through Phylum, Class, Order, Family and Genus to Species."
            + " The small label above each name is its rank. The rows above it trace the same descent as"
            + " evolution drew it: every branch, and the clades this guide teaches.",
        moreHref = "/concepts/taxonomic-rank",
        moreLabel = "More on the rank ladder →")
</nav>
