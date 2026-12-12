@import com.naturalist.library.CladeStep
@import com.naturalist.insects.CladeTaxonCard
@import com.naturalist.insects.CladeNav
@import com.naturalist.insects.BreadcrumbSegment
@import com.naturalist.insects.CladeTrail
@import java.util.List

@param CladeStep clade
@param List<CladeTaxonCard> orders = java.util.List.of()
@param List<CladeTaxonCard> families = java.util.List.of()
@param List<CladeTaxonCard> genera = java.util.List.of()
@param List<CladeTaxonCard> species = java.util.List.of()
@param List<CladeStep> childClades = java.util.List.of()
@param List<BreadcrumbSegment> breadcrumb = java.util.List.of()
@param CladeTrail cladeTrail = null
@param String descriptionPreschool = ""
@param String descriptionElementary = ""
@param String descriptionSecondary = ""
@param String descriptionUniversity = ""

@template.layout.page(title = clade.displayName(), content = @`
    @template.insects.nav(breadcrumb = breadcrumb, cladeTrail = cladeTrail)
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

    <%-- Insects place clades at every rank, so the taxa here span Order → Species. --%>
    @template.insects.cladeTaxonGroup(heading = "Orders in this clade", taxa = orders)
    @template.insects.cladeTaxonGroup(heading = "Families in this clade", taxa = families)
    @template.insects.cladeTaxonGroup(heading = "Genera in this clade", taxa = genera)
    @template.insects.cladeTaxonGroup(heading = "Species in this clade", taxa = species)

    @if(!childClades.isEmpty())
        <section>
            <h2>Clades within ${clade.displayName()}</h2>
            <div class="entity-grid">
                @for(var child : childClades)
                    <article>
                        !{var childUrl = CladeNav.pageUrl(child);}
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

    @if(orders.isEmpty() && families.isEmpty() && genera.isEmpty() && species.isEmpty() && childClades.isEmpty())
        <p><em>No insects or narrower clades sit under this clade yet.</em></p>
    @endif
`)
