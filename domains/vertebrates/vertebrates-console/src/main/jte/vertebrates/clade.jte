@import com.naturalist.vertebrates.VertebrateCladeTree
@import com.naturalist.vertebrates.RankView
@import com.naturalist.vertebrates.VertebrateCladeTrail
@import com.naturalist.library.CladeStep
@import java.util.List

@param CladeStep clade
@param List<RankView> orders = java.util.List.of()
@param List<RankView> families = java.util.List.of()
@param List<CladeStep> childClades = java.util.List.of()
@param VertebrateCladeTrail cladeTrail = VertebrateCladeTrail.none()
@param String descriptionPreschool = ""
@param String descriptionElementary = ""
@param String descriptionSecondary = ""
@param String descriptionUniversity = ""

@template.layout.page(title = clade.displayName(), content = @`
    @template.vertebrates.nav(cladeTrail = cladeTrail)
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

    @if(clade.name() != null && clade.name().value().equals("aves"))
        <section>
            <h2>Is a bird a reptile?</h2>
            <p>
                On the tree of life, yes. Birds came from dinosaurs, and dinosaurs are reptiles, so birds sit inside
                <a href="/vertebrates/clades/reptilia">Reptilia</a>. Day to day, most people give birds a group of their own,
                because they have feathers and warm blood. This field guide does both: birds have their own list, and the
                tree shows where they belong.
            </p>
        </section>
    @endif
    @if(clade.name() != null && clade.name().value().equals("reptilia"))
        <p><a href="/reptiles">See the reptiles</a> &middot; <a href="/birds">See the birds</a></p>
    @endif

    @if(!orders.isEmpty())
        <section>
            <h2>Orders placed in this clade</h2>
            @template.vertebrates.cards(ranks = orders)
        </section>
    @endif

    @if(!families.isEmpty())
        <section>
            <h2>Families placed in this clade</h2>
            @template.vertebrates.cards(ranks = families)
        </section>
    @endif

    @if(!childClades.isEmpty())
        <section>
            <h2>Clades within ${clade.displayName()}</h2>
            <div class="entity-grid">
                @for(var child : childClades)
                    <article>
                        !{var childUrl = VertebrateCladeTree.pageUrl(child);}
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

    @if(orders.isEmpty() && families.isEmpty() && childClades.isEmpty())
        <p><em>No animals or narrower clades sit under this clade yet.</em></p>
    @endif
`)
