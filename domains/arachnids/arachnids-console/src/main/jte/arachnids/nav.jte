@import com.naturalist.arachnids.BreadcrumbSegment
@import com.naturalist.clades.Clade
@import com.naturalist.library.CladeStep
@import java.util.List

@param List<BreadcrumbSegment> breadcrumb = java.util.List.of()
@param List<CladeStep> cladeTrail = java.util.List.of()
@param Clade current = null

<%-- Two-row context bar, as insects and plants: the Tree of Life row on top, the rank ladder below. --%>
<div class="context-bar">
    @if(!cladeTrail.isEmpty())
        @template.arachnids.cladeTrail(cladeTrail = cladeTrail, current = current)
    @endif
    @if(!breadcrumb.isEmpty())
        @template.arachnids.breadcrumb(segments = breadcrumb)
    @endif
</div>
