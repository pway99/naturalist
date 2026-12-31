@import com.naturalist.vertebrates.AncestorIntro
@import com.naturalist.vertebrates.BreadcrumbSegment
@import com.naturalist.vertebrates.FactsPanel
@import com.naturalist.vertebrates.RankView
@import com.naturalist.vertebrates.SourceView
@import com.naturalist.vertebrates.VertebrateCladeTrail
@import com.naturalist.photos.PhotoId
@import com.naturalist.vertebrates.VertebrateJournalSection
@import com.naturalist.vertebrates.VertebrateRankName
@import java.util.List
@import java.util.Map
@import java.util.Set

@param RankView subject
@param FactsPanel facts
@param List<BreadcrumbSegment> breadcrumb = java.util.List.of()
@param VertebrateCladeTrail cladeTrail = VertebrateCladeTrail.none()
@param List<AncestorIntro> ancestorIntros = java.util.List.of()
@param List<SourceView> sources = java.util.List.of()
@param String childrenTitle = ""
@param List<RankView> children = java.util.List.of()
@param List<PhotoId> photos = java.util.List.of()
@param Set<PhotoId> movable = java.util.Set.of()
@param String photoNotice = ""
@param boolean canRedescribe = false
@param String redescribeAction = ""
@param String redescribeNotice = ""
@param Map<VertebrateRankName, List<PhotoId>> childPhotos = java.util.Map.of()
@param boolean observable = false
@param VertebrateJournalSection yourJournal = null
@param String descriptionPreschool = ""
@param String descriptionElementary = ""
@param String descriptionSecondary = ""
@param String descriptionUniversity = ""

<%-- One page for an order, a family, a genus or a species. It shows what is recorded and never asks which group it is on. --%>
@template.layout.page(title = subject.title(), content = @`
    @template.vertebrates.nav(breadcrumb = breadcrumb, cladeTrail = cladeTrail)
    @if(subject.commonNames().isEmpty())
        <h1><em>${subject.scientific()}</em></h1>
    @else
        <h1>${subject.title()} — <em>${subject.scientific()}</em></h1>
    @endif
    @if(!subject.otherNames().isEmpty())
        <p class="other-names">Also called: ${String.join(", ", subject.otherNames())}</p>
    @endif

    @template.vertebrates.safety(safety = facts.safety())

    @if(!facts.rows().isEmpty())
        <dl class="vertebrate-facts">
            @for(var fact : facts.rows())
                <div>
                    <dt>${fact.label()}</dt>
                    <dd>${fact.value()}
                        @if(fact.trueOf() != null)
                            <span class="fact-true-of">(true of ${fact.trueOf()})</span>
                        @endif
                    </dd>
                </div>
            @endfor
        </dl>
    @endif

    @if(subject.eolPage() != null)
        @template.components.eolFacts(name = subject.scientific(), rank = subject.rankLabel().toLowerCase(), page = subject.eolPage().value())
    @endif

    @template.vertebrates.gallery(photos = photos, alt = subject.title(), rank = subject.name(), movable = movable, photoNotice = photoNotice)

    @if(observable)
        @template.components.journalShortcuts(domain = "vertebrates", rank = subject.name().rank().name(), slug = subject.name().value())
    @endif

    @template.vertebrates.yourJournal(journal = yourJournal)

    @template.components.redescribe(canRedescribe = canRedescribe, redescribeAction = redescribeAction, redescribeNotice = redescribeNotice)

    @template.components.description(
    preschool = descriptionPreschool,
    elementary = descriptionElementary,
    secondary = descriptionSecondary,
    university = descriptionUniversity)

    @template.vertebrates.ancestorIntros(intros = ancestorIntros)

    @if(!children.isEmpty())
        <section>
            <h2>${childrenTitle}</h2>
            @template.vertebrates.cards(ranks = children, photos = childPhotos)
        </section>
    @endif

    @template.vertebrates.sources(sources = sources)
`)
