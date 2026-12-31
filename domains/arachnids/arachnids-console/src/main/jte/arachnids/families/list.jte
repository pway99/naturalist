@import com.naturalist.fieldnotes.CommonName
@import com.naturalist.arachnids.ArachnidFamily
@import com.naturalist.data.Page
@import com.naturalist.arachnids.AncestorIntro
@import com.naturalist.arachnids.BreadcrumbSegment
@import com.naturalist.arachnids.ArachnidCladeTrail
@import java.util.List

@param Page<ArachnidFamily> familiesPage
@param List<BreadcrumbSegment> breadcrumb = java.util.List.of()
@param ArachnidCladeTrail cladeTrail = ArachnidCladeTrail.none()
@param List<AncestorIntro> ancestorIntros = java.util.List.of()
@param String redescribeNotice = ""

@template.layout.page(title = "Arachnid Families", content = @`
    @template.arachnids.nav(breadcrumb = breadcrumb, cladeTrail = cladeTrail)
    <h1>Arachnid Families</h1>
    @if(!redescribeNotice.isEmpty())
        <p class="redescribe-notice" role="status">${redescribeNotice}</p>
    @endif
    <p>
        Family-rank records. In spiders the family is where the way of hunting lives: crab spiders
        ambush, wolf spiders run their prey down, orb weavers build webs.
    </p>

    @template.arachnids.ancestorIntros(intros = ancestorIntros)

    <div class="entity-grid">
        @for(var f : familiesPage.content())
            !{var commonName = CommonName.first(f.commonNames()).map(CommonName::value).orElse(f.family().value());}
            <article>
                <header>
                    <a href="/arachnids/families/${f.name().value()}">
                        <strong>${commonName}</strong>
                    </a>
                </header>
                <p class="taxonomy">${f.orderName().value()} &middot; <em>${f.family().value()}</em></p>
                @template.arachnids.huntingStrategy(strategy = f.huntingStrategy())
                <p class="description-preview">${f.description().preschool()}</p>
            </article>
        @endfor
    </div>

    @template.components.pager(page = familiesPage, baseUrl = "/arachnids/families")
`)
