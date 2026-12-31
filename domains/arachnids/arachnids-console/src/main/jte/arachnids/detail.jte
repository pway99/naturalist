@import com.naturalist.fieldnotes.CommonName
@import com.naturalist.arachnids.ArachnidGenus
@import com.naturalist.arachnids.ArachnidSpecies
@import com.naturalist.arachnids.HuntingStrategy
@import com.naturalist.observation.OrganismImage
@import com.naturalist.arachnids.ArachnidImageId
@import com.naturalist.arachnids.ArachnidObservationId
@import com.naturalist.arachnids.ArachnidRankName
@import com.naturalist.arachnids.AncestorIntro
@import com.naturalist.arachnids.BreadcrumbSegment
@import com.naturalist.arachnids.ArachnidCladeTrail
@import java.util.List

@param ArachnidSpecies species
@param ArachnidGenus genus = null
@param HuntingStrategy huntingStrategy = null
@param List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> images = java.util.List.of()
@param List<BreadcrumbSegment> breadcrumb = java.util.List.of()
@param ArachnidCladeTrail cladeTrail = ArachnidCladeTrail.none()
@param List<AncestorIntro> ancestorIntros = java.util.List.of()
@param com.naturalist.arachnids.ArachnidJournalSection yourJournal = null
@param String descriptionPreschool = ""
@param String descriptionElementary = ""
@param String descriptionSecondary = ""
@param String descriptionUniversity = ""
@param boolean canRedescribe = false
@param String redescribeAction = ""
@param String redescribeNotice = ""
@param java.util.Set<com.naturalist.photos.PhotoId> movable = java.util.Set.of()
@param String photoNotice = ""

!{var binomial = genus != null ? genus.genus().value() + " " + species.epithet().value() : species.name().value();}
!{var commonName = CommonName.first(species.commonNames()).map(CommonName::value).orElse(null);}

@template.layout.page(title = binomial, content = @`
    @template.arachnids.nav(breadcrumb = breadcrumb, cladeTrail = cladeTrail)
    @if(commonName != null)
        <h1>${commonName} — <em>${binomial}</em></h1>
    @else
        <h1><em>${binomial}</em></h1>
    @endif
    @template.components.eolFacts(name = binomial, rank = "species", page = species.eolPage() == null ? null : species.eolPage().value())
    @template.arachnids.huntingStrategy(strategy = huntingStrategy)

    @template.arachnids.ancestorIntros(intros = ancestorIntros)

    @template.arachnids.gallery(images = images, alt = commonName != null ? commonName : binomial, movable = movable, photoNotice = photoNotice)

    @template.components.journalShortcuts(domain = "arachnids", rank = "SPECIES", slug = species.name().value())

    @template.arachnids.yourJournal(journal = yourJournal)

    @template.components.description(
    preschool = descriptionPreschool,
    elementary = descriptionElementary,
    secondary = descriptionSecondary,
    university = descriptionUniversity)
    @template.components.redescribe(canRedescribe = canRedescribe, redescribeAction = redescribeAction, redescribeNotice = redescribeNotice)

    @if(species.sightingNotes() != null)
        <section>
            <h2>Sighting notes</h2>
            <p>${species.sightingNotes()}</p>
        </section>
    @endif
`)
