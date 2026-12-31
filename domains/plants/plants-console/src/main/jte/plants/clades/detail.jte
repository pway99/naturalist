@import com.naturalist.fieldnotes.CommonName
@import com.naturalist.library.CladeStep
@import com.naturalist.plants.PlantOrder
@import com.naturalist.plants.BreadcrumbSegment
@import com.naturalist.plants.PlantCladeTrail
@import com.naturalist.plants.PlantCladeTree
@import java.util.List

@param CladeStep clade
@param List<PlantOrder> orders = java.util.List.of()
@param List<CladeStep> childClades = java.util.List.of()
@param List<BreadcrumbSegment> breadcrumb = java.util.List.of()
@param PlantCladeTrail cladeTrail = PlantCladeTrail.none()
@param String descriptionPreschool = ""
@param String descriptionElementary = ""
@param String descriptionSecondary = ""
@param String descriptionUniversity = ""

@template.layout.page(title = clade.displayName(), content = @`
    @template.plants.nav(breadcrumb = breadcrumb, cladeTrail = cladeTrail)
    <h1>${clade.displayName()}</h1>
    <p><em>A clade — a branch of the tree of life, not a Linnaean rank.</em></p>
    @if(clade.eolNameDiffers())
        <p class="clade-eol-name">EOL: ${clade.eolName()}</p>
    @endif
    @if(clade.kind() == CladeStep.Kind.BETWEEN_RUNGS)
        <p class="clade-between-rungs"><strong>Not in EOL's tree.</strong> Scientists recognise this group between
            two of EOL's rungs; it rests on
            @for(var citation : clade.references())<span class="clade-reference"><a href="${citation.authorityReference().url().value()}" target="naturalist-citation">${citation.title()}</a></span> @endfor
        </p>
    @elseif(clade.eolPage() != null)
        !{var eolPageId = com.naturalist.authority.eol.Eol.pageIdOf(clade.eolPage());}
        <p class="clade-eol-link"><a href="${clade.eolPage().value()}" target="_blank" rel="external noopener">This clade on EOL</a>@if(eolPageId.isPresent())
            · <a href="/eol/pages/${eolPageId.get().value()}">its facts from EOL TraitBank</a>@endif</p>
    @endif

    @template.components.description(
    preschool = descriptionPreschool,
    elementary = descriptionElementary,
    secondary = descriptionSecondary,
    university = descriptionUniversity)

    @if(!orders.isEmpty())
        <section>
            <h2>Orders placed in this clade</h2>
            <div class="entity-grid">
                @for(var o : orders)
                    !{var commonName = CommonName.first(o.commonNames()).map(CommonName::value).orElse(o.order().value());}
                    <article>
                        <header>
                            <a href="/plants/orders/${o.name().value()}">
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
        </section>
    @endif

    @if(!childClades.isEmpty())
        <section>
            <h2>Clades within ${clade.displayName()}</h2>
            <div class="entity-grid">
                @for(var child : childClades)
                    <article>
                        !{var childUrl = PlantCladeTree.pageUrl(child);}
                        <header>
                            @if(childUrl != null)
                                <a href="${childUrl}"><strong>${child.displayName()}</strong></a>
                            @else
                                <strong>${child.displayName()}</strong>
                            @endif
                        </header>
                        @if(child.description() != null)
                            <p class="description-preview">${child.description().preschool()}</p>
                        @endif
                    </article>
                @endfor
            </div>
        </section>
    @endif

    @if(orders.isEmpty() && childClades.isEmpty())
        <p><em>No orders or narrower clades sit under this clade yet.</em></p>
    @endif
`)
