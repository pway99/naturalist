@import com.naturalist.vertebrates.BreadcrumbSegment
@import java.util.List

@param List<BreadcrumbSegment> segments

<nav class="breadcrumb-trail" aria-label="Taxonomic placement" data-context-row="ranks">
    <span class="clade-trail-label">Linnaean ranks</span>
    @for(int i = 0; i < segments.size(); i++)
        !{var s = segments.get(i);}
        @if(i > 0)
            <span class="breadcrumb-sep" aria-hidden="true">›</span>
        @endif
        <span class="breadcrumb-segment">
            @if(s.rank() != null)
                <span class="breadcrumb-rank">${s.rank()}</span>
            @endif
            <span class="clade-node">
                @if(s.url() != null)
                    <a href="${s.url()}">${s.label()}</a>
                @else
                    <span class="breadcrumb-current"><strong>${s.label()}</strong></span>
                @endif
            </span>
        </span>
    @endfor
    @template.components.infoPopover(
        id = "rank-ladder-help",
        label = "What is this row of ranks?",
        text = "This is the <strong>Linnaean rank ladder</strong> — the nested ranks every organism is"
            + " filed under, from Order down through Family and Genus to Species."
            + " The small label above each name is its rank.",
        moreHref = "/concepts/taxonomic-rank",
        moreLabel = "More on the rank ladder →")
</nav>
