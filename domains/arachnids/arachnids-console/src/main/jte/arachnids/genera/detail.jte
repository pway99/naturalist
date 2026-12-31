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

@param ArachnidGenus genus
@param List<ArachnidSpecies> species = java.util.List.of()
@param HuntingStrategy huntingStrategy = null
@param List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> images = java.util.List.of()
@param java.util.Map<ArachnidRankName, List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>>> childImages = java.util.Map.of()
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

!{var commonName = CommonName.first(genus.commonNames()).map(CommonName::value).orElse(genus.genus().value());}

@template.layout.page(title = genus.genus().value(), content = @`
    @template.arachnids.nav(breadcrumb = breadcrumb, cladeTrail = cladeTrail)
    <h1>${commonName}</h1>
    @template.components.eolFacts(name = genus.genus().value(), rank = "genus", page = genus.eolPage() == null ? null : genus.eolPage().value())
    <p>
        <a href="/arachnids/families/${genus.familyName().value()}">${genus.family().value()}</a>
        &middot; <em>${genus.genus().value()}</em>
    </p>
    @template.arachnids.huntingStrategy(strategy = huntingStrategy)

    @template.arachnids.ancestorIntros(intros = ancestorIntros)

    @template.components.description(
    preschool = descriptionPreschool,
    elementary = descriptionElementary,
    secondary = descriptionSecondary,
    university = descriptionUniversity)
    @template.components.redescribe(canRedescribe = canRedescribe, redescribeAction = redescribeAction, redescribeNotice = redescribeNotice)

    @template.arachnids.gallery(images = images, alt = commonName, movable = movable, photoNotice = photoNotice)

    @template.arachnids.yourJournal(journal = yourJournal)

    @if(!species.isEmpty())
        <section>
            <h2>Species in this genus</h2>
            <div class="entity-grid">
                @for(var s : species)
                    !{var speciesLabel = CommonName.first(s.commonNames()).map(CommonName::value).orElse(genus.genus().value() + " " + s.epithet().value());}
                    <article>
                        <header>
                            <a href="/arachnids/${s.name().value()}">
                                <strong>${speciesLabel}</strong>
                            </a>
                        </header>
                        <p class="taxonomy"><em>${genus.genus().value()} ${s.epithet().value()}</em></p>
                        <p class="description-preview">${s.description().preschool()}</p>
                        !{var cardImages = childImages.getOrDefault(s.name(), java.util.List.of());}
                        @if(!cardImages.isEmpty())
                            @template.arachnids.cardImages(images = cardImages, linkUrl = "/arachnids/" + s.name().value(), alt = speciesLabel)
                        @endif
                    </article>
                @endfor
            </div>
        </section>
    @endif
`)
