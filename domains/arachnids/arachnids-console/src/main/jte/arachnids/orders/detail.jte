@import com.naturalist.fieldnotes.CommonName
@import com.naturalist.arachnids.ArachnidFamily
@import com.naturalist.arachnids.ArachnidOrder
@import com.naturalist.observation.OrganismImage
@import com.naturalist.arachnids.ArachnidImageId
@import com.naturalist.arachnids.ArachnidObservationId
@import com.naturalist.arachnids.ArachnidRankName
@import com.naturalist.arachnids.AncestorIntro
@import com.naturalist.arachnids.BreadcrumbSegment
@import com.naturalist.arachnids.ArachnidCladeTrail
@import java.util.List

@param ArachnidOrder order
@param List<ArachnidFamily> families = java.util.List.of()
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

!{var commonName = CommonName.first(order.commonNames()).map(CommonName::value).orElse(order.order().value());}

@template.layout.page(title = order.order().value(), content = @`
    @template.arachnids.nav(breadcrumb = breadcrumb, cladeTrail = cladeTrail)
    <h1>${commonName}</h1>
    <p><em>${order.order().value()}</em></p>

    @template.arachnids.ancestorIntros(intros = ancestorIntros)

    @template.components.description(
    preschool = descriptionPreschool,
    elementary = descriptionElementary,
    secondary = descriptionSecondary,
    university = descriptionUniversity)
    @template.components.redescribe(canRedescribe = canRedescribe, redescribeAction = redescribeAction, redescribeNotice = redescribeNotice)

    @template.arachnids.gallery(images = images, alt = commonName, movable = movable, photoNotice = photoNotice)

    @template.arachnids.yourJournal(journal = yourJournal)

    @if(!families.isEmpty())
        <section>
            <h2>Families in this order</h2>
            <div class="entity-grid">
                @for(var f : families)
                    !{var familyCommonName = CommonName.first(f.commonNames()).map(CommonName::value).orElse(f.family().value());}
                    <article>
                        <header>
                            <a href="/arachnids/families/${f.name().value()}">
                                <strong>${familyCommonName}</strong>
                            </a>
                        </header>
                        <p class="taxonomy"><em>${f.family().value()}</em></p>
                        <p class="description-preview">${f.description().preschool()}</p>
                        !{var cardImages = childImages.getOrDefault(f.name(), java.util.List.of());}
                        @if(!cardImages.isEmpty())
                            @template.arachnids.cardImages(images = cardImages, linkUrl = "/arachnids/families/" + f.name().value(), alt = familyCommonName)
                        @endif
                    </article>
                @endfor
            </div>
        </section>
    @endif
`)
