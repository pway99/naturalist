@import com.naturalist.fieldnotes.CommonName
@import com.naturalist.arachnids.ArachnidSpecies
@import com.naturalist.data.Page
@import com.naturalist.arachnids.AncestorIntro
@import com.naturalist.arachnids.BreadcrumbSegment
@import com.naturalist.arachnids.ArachnidCladeTrail
@import java.util.List

@param Page<ArachnidSpecies> speciesPage
@param List<BreadcrumbSegment> breadcrumb = java.util.List.of()
@param ArachnidCladeTrail cladeTrail = ArachnidCladeTrail.none()
@param List<AncestorIntro> ancestorIntros = java.util.List.of()
@param String redescribeNotice = ""

@template.layout.page(title = "Arachnids", content = @`
    @template.arachnids.nav(breadcrumb = breadcrumb, cladeTrail = cladeTrail)
    <h1>Arachnids</h1>
    @if(!redescribeNotice.isEmpty())
        <p class="redescribe-notice" role="status">${redescribeNotice}</p>
    @endif
    <p>
        Spiders and their kin: eight legs, two body sections, no antennae and no wings. They are
        arthropods like the insects, but not insects.
        <a href="/arachnids/orders">Browse orders &rarr;</a>
        &middot;
        <a href="/arachnids/families">Browse families &rarr;</a>
    </p>

    @template.arachnids.ancestorIntros(intros = ancestorIntros)

    <div class="entity-grid">
        @for(var s : speciesPage.content())
            !{var label = CommonName.first(s.commonNames()).map(CommonName::value).orElse(s.name().value());}
            <article>
                <header>
                    <a href="/arachnids/${s.name().value()}">
                        <strong>${label}</strong>
                    </a>
                </header>
                <p class="taxonomy">${s.genusName().value()} &middot; <em>${s.epithet().value()}</em></p>
                <p class="description-preview">${s.description().preschool()}</p>
            </article>
        @endfor
    </div>

    @template.components.pager(page = speciesPage, baseUrl = "/arachnids")
`)
