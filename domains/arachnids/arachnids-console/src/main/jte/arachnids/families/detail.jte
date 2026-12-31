@import com.naturalist.fieldnotes.CommonName
@import com.naturalist.arachnids.ArachnidFamily
@import com.naturalist.arachnids.ArachnidGenus
@import com.naturalist.arachnids.HuntingStrategy
@import com.naturalist.observation.OrganismImage
@import com.naturalist.arachnids.ArachnidImageId
@import com.naturalist.arachnids.ArachnidObservationId
@import com.naturalist.arachnids.ArachnidRankName
@import com.naturalist.arachnids.AncestorIntro
@import com.naturalist.arachnids.BreadcrumbSegment
@import com.naturalist.arachnids.ArachnidCladeTrail
@import java.util.List

@param ArachnidFamily family
@param List<ArachnidGenus> genera = java.util.List.of()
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

!{var commonName = CommonName.first(family.commonNames()).map(CommonName::value).orElse(family.family().value());}

@template.layout.page(title = family.family().value(), content = @`
    @template.arachnids.nav(breadcrumb = breadcrumb, cladeTrail = cladeTrail)
    <h1>${commonName}</h1>
    <p><a href="/arachnids/orders/${family.orderName().value()}">${family.orderName().value()}</a>
        &middot; <em>${family.family().value()}</em></p>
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

    @if(family.sightingNotes() != null)
        <section>
            <h2>Sighting notes</h2>
            <p>${family.sightingNotes()}</p>
        </section>
    @endif

    @if(!genera.isEmpty())
        <section>
            <h2>Genera in this family</h2>
            <div class="entity-grid">
                @for(var g : genera)
                    !{var genusCommonName = CommonName.first(g.commonNames()).map(CommonName::value).orElse(g.genus().value());}
                    <article>
                        <header>
                            <a href="/arachnids/genera/${g.name().value()}">
                                <strong>${genusCommonName}</strong>
                            </a>
                        </header>
                        <p class="taxonomy"><em>${g.genus().value()}</em></p>
                        <p class="description-preview">${g.description().preschool()}</p>
                        !{var cardImages = childImages.getOrDefault(g.name(), java.util.List.of());}
                        @if(!cardImages.isEmpty())
                            @template.arachnids.cardImages(images = cardImages, linkUrl = "/arachnids/genera/" + g.name().value(), alt = genusCommonName)
                        @endif
                    </article>
                @endfor
            </div>
        </section>
    @endif
`)
