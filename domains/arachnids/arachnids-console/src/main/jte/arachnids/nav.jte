@import com.naturalist.arachnids.BreadcrumbSegment
@import com.naturalist.arachnids.ArachnidCladeTrail
@import java.util.List

@param List<BreadcrumbSegment> breadcrumb = java.util.List.of()
@param ArachnidCladeTrail cladeTrail = ArachnidCladeTrail.none()

<%-- Three-row context bar, as insects and plants: the evolutionary lineage and the field-guide clades on top,
     the rank ladder below; context-rows.js lets the naturalist show or hide each. --%>
<div class="context-bar">
    @if(!cladeTrail.isEmpty())
        @template.arachnids.cladeTrail(cladeTrail = cladeTrail)
    @endif
    @if(!breadcrumb.isEmpty())
        @template.arachnids.breadcrumb(segments = breadcrumb)
    @endif
</div>
