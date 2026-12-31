@import com.naturalist.fieldnotes.CommonName
@import com.naturalist.arachnids.ArachnidOrder
@import com.naturalist.data.Page
@import com.naturalist.arachnids.AncestorIntro
@import com.naturalist.arachnids.BreadcrumbSegment
@import com.naturalist.arachnids.ArachnidCladeTrail
@import java.util.List

@param Page<ArachnidOrder> ordersPage
@param List<BreadcrumbSegment> breadcrumb = java.util.List.of()
@param ArachnidCladeTrail cladeTrail = ArachnidCladeTrail.none()
@param List<AncestorIntro> ancestorIntros = java.util.List.of()
@param String redescribeNotice = ""

@template.layout.page(title = "Arachnid Orders", content = @`
    @template.arachnids.nav(breadcrumb = breadcrumb, cladeTrail = cladeTrail)
    <h1>Arachnid Orders</h1>
    @if(!redescribeNotice.isEmpty())
        <p class="redescribe-notice" role="status">${redescribeNotice}</p>
    @endif
    <p>
        Order-rank records — the top of the arachnid chain. A spider recognised as one of the
        Araneae, without a resolved family, has a permanent home here.
        <a href="/arachnids">Browse all species &rarr;</a>
    </p>

    @template.arachnids.ancestorIntros(intros = ancestorIntros)

    <div class="entity-grid">
        @for(var o : ordersPage.content())
            !{var commonName = CommonName.first(o.commonNames()).map(CommonName::value).orElse(o.order().value());}
            <article>
                <header>
                    <a href="/arachnids/orders/${o.name().value()}">
                        <strong>${commonName}</strong>
                    </a>
                </header>
                <dl class="taxonomy">
                    <dt>order</dt>
                    <dd>${o.order().value()}</dd>
                </dl>
                <p class="description-preview">${o.description().preschool()}</p>
            </article>
        @endfor
    </div>

    @template.components.pager(page = ordersPage, baseUrl = "/arachnids/orders")
`)
