@import com.naturalist.fieldnotes.CommonName
@import com.naturalist.plants.PlantTaxonView
@import com.naturalist.plants.PlantOrder
@import java.util.List
@import com.naturalist.plants.BreadcrumbSegment
@import com.naturalist.plants.PlantCladeTrail
@import com.naturalist.taxonomy.OrganismFeatureView
@import com.naturalist.plants.PlantFeature
@import com.naturalist.observation.OrganismImage
@import com.naturalist.plants.PlantImageId
@import com.naturalist.plants.PlantObservationId
@import com.naturalist.plants.PlantRankName

@param PlantOrder order
@param List<PlantTaxonView> children = java.util.List.of()
@param String descriptionPreschool = ""
@param String descriptionElementary = ""
@param String descriptionSecondary = ""
@param String descriptionUniversity = ""
@param List<BreadcrumbSegment> breadcrumb = java.util.List.of()
@param PlantCladeTrail cladeTrail = PlantCladeTrail.none()
@param OrganismFeatureView<PlantRankName, PlantFeature> features = null
@param List<OrganismImage<PlantImageId, PlantObservationId, PlantRankName>> images = java.util.List.of()
@param com.naturalist.plants.PlantJournalSection yourJournal = null
@param boolean canRedescribe = false
@param String redescribeAction = ""
@param String redescribeNotice = ""
@param java.util.Set<com.naturalist.photos.PhotoId> movable = java.util.Set.of()
@param String photoNotice = ""

!{var commonName = CommonName.first(order.commonNames()).map(CommonName::value).orElse(order.order().value());}

@template.layout.page(title = order.order().value(), content = @`
    @template.plants.nav(breadcrumb = breadcrumb, cladeTrail = cladeTrail)
    <h1>${commonName}</h1>
    <p><em>${order.order().value()}</em></p>

    @template.components.description(
    preschool = descriptionPreschool,
    elementary = descriptionElementary,
    secondary = descriptionSecondary,
    university = descriptionUniversity)
    @template.components.redescribe(canRedescribe = canRedescribe, redescribeAction = redescribeAction, redescribeNotice = redescribeNotice)

    @template.plants.gallery(images = images, alt = commonName, movable = movable, photoNotice = photoNotice)

    @template.plants.yourJournal(journal = yourJournal)

    @template.plants.features(features = features)

    <section>
        <h2>Identity</h2>
        <ul>
            <li><strong>Slug:</strong> <code>${order.name().value()}</code></li>
            <li><strong>Order:</strong> <em>${order.order().value()}</em></li>
            @if(!order.commonNames().isEmpty())
                <li>
                    <strong>Also known as:</strong>
                    @for(var cn : order.commonNames())
                        <span class="badge">${cn.value()}</span>
                    @endfor
                </li>
            @endif
        </ul>
    </section>

    <section>
        <h2>Families in this order</h2>
        @if(children.isEmpty())
            <p><em>No families catalogued under this order yet.</em></p>
        @else
            <div class="entity-grid">
                @for(var child : children)
                    @if(child instanceof PlantTaxonView.FamilyView fv)
                        !{var f = fv.family();}
                        !{var familyCommonName = CommonName.first(f.commonNames()).map(CommonName::value).orElse(f.family().value());}
                        <article>
                            <header>
                                <a href="/plants/families/${f.name().value()}">
                                    <strong>${familyCommonName}</strong>
                                </a>
                            </header>
                            <p class="taxonomy"><em>${f.family().value()}</em></p>
                            <p class="description-preview">${f.description().preschool()}</p>
                        </article>
                    @endif
                @endfor
            </div>
        @endif
    </section>
`)
