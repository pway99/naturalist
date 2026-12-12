@import com.naturalist.plants.BreadcrumbSegment
@import com.naturalist.plants.PlantCladeTrail
@import java.util.List

@param List<BreadcrumbSegment> breadcrumb = java.util.List.of()
@param PlantCladeTrail cladeTrail = PlantCladeTrail.none()

<%-- Three-row context bar, as insects/nav.jte: the evolutionary lineage and the field-guide
     clades (cladeTrail) on top, the Linnaean rank ladder (breadcrumb) below; context-rows.js lets
     the naturalist show or hide each. Plant clades attach at the order, so the clade rows are
     populated once an order carries a placedIn clade. --%>
<div class="context-bar">
    @if(!cladeTrail.isEmpty())
        @template.plants.cladeTrail(cladeTrail = cladeTrail)
    @endif
    @if(!breadcrumb.isEmpty())
        @template.plants.breadcrumb(segments = breadcrumb)
    @endif
</div>
