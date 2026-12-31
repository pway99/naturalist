@import com.naturalist.fieldnotes.CommonName
@import com.naturalist.data.Page
@import com.naturalist.plants.PlantFamily
@import com.naturalist.plants.BreadcrumbSegment
@import com.naturalist.plants.PlantCladeTrail
@import java.util.List

@param Page<PlantFamily> familiesPage
@param List<BreadcrumbSegment> breadcrumb = java.util.List.of()
@param PlantCladeTrail cladeTrail = PlantCladeTrail.none()
@param String redescribeNotice = ""

@template.layout.page(title = "Plant Families", content = @`
    @template.plants.nav(breadcrumb = breadcrumb, cladeTrail = cladeTrail)
    <h1>Plant Families</h1>
    @if(!redescribeNotice.isEmpty())
        <p class="redescribe-notice" role="status">${redescribeNotice}</p>
    @endif
    <p>
        Family-rank records are first-class catalog citizens, not placeholders — a
        herb recognised as Lamiaceae without a resolved genus has a permanent home here.
    </p>

    <div class="entity-grid">
        @for(var f : familiesPage.content())
            !{var commonName = CommonName.first(f.commonNames()).map(CommonName::value).orElse(f.family().value());}
            <article>
                <header>
                    <a href="/plants/families/${f.name().value()}">
                        <strong>${commonName}</strong>
                    </a>
                </header>
                <p class="taxonomy">${f.orderName().value()} &middot; <em>${f.family().value()}</em></p>
                <p class="description-preview">${f.description().preschool()}</p>
                <footer>
                    <a href="/plants/families/${f.name().value()}">
                        Family details &rarr;
                    </a>
                </footer>
            </article>
        @endfor
    </div>

    @template.components.pager(page = familiesPage, baseUrl = "/plants/families")
`)
