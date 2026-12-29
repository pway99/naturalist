@import com.naturalist.vertebrates.BreadcrumbSegment
@import com.naturalist.vertebrates.VertebrateCladeTrail
@import java.util.List

@param List<BreadcrumbSegment> breadcrumb = java.util.List.of()
@param VertebrateCladeTrail cladeTrail = VertebrateCladeTrail.none()

<%-- The context bar every organism console has: the tree-of-life rows on top, the rank ladder below. --%>
<div class="context-bar">
    @if(!cladeTrail.isEmpty())
        @template.vertebrates.cladeTrail(cladeTrail = cladeTrail)
    @endif
    @if(!breadcrumb.isEmpty())
        @template.vertebrates.breadcrumb(segments = breadcrumb)
    @endif
</div>
