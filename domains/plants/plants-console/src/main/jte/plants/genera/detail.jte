@import com.naturalist.fieldnotes.CommonName
@import com.naturalist.plants.PlantFamily
@import com.naturalist.plants.PlantGenus
@import com.naturalist.plants.PlantTaxonView
@import com.naturalist.plants.BreadcrumbSegment
@import com.naturalist.plants.PlantCladeTrail
@import com.naturalist.taxonomy.OrganismFeatureView
@import com.naturalist.plants.PlantFeature
@import com.naturalist.observation.OrganismImage
@import com.naturalist.plants.PlantImageId
@import com.naturalist.plants.PlantObservationId
@import com.naturalist.plants.PlantRankName
@import com.naturalist.plants.PlantSpeciesName
@import java.util.List

@param PlantGenus genus
@param PlantSpeciesName missing = null
@param PlantFamily family = null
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
@param List<String> unshownParts = List.of()

!{var commonName = CommonName.first(genus.commonNames()).map(CommonName::value).orElse(genus.genus().value());}

@template.layout.page(title = genus.genus().value(), content = @`
    @template.plants.nav(breadcrumb = breadcrumb, cladeTrail = cladeTrail)
    <h1>${commonName}</h1>
    @template.components.eolFacts(name = genus.genus().value(), rank = "genus", page = genus.eolPage() == null ? null : genus.eolPage().value())
    @if(missing != null)
        <p class="not-yet-added">No record for <code>${missing.value()}</code> yet; here is its genus.</p>
    @endif
    <p>
        <a href="/plants/families/${genus.familyName().value()}">${genus.family().value()}</a>
        &middot; <em>${genus.genus().value()}</em>
    </p>

    @if(!unshownParts.isEmpty())
        <p class="parts-unshown">Some parts of this page could not be shown just now: ${String.join(", ", unshownParts)}.</p>
    @endif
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
            <li><strong>Slug:</strong> <code>${genus.name().value()}</code></li>
            <li>
                <strong>Family:</strong>
                <a href="/plants/families/${genus.familyName().value()}">
                    <em>${genus.family().value()}</em>
                </a>
                @if(family != null && !family.commonNames().isEmpty())
                    &middot; ${CommonName.first(family.commonNames()).map(CommonName::value).orElse("")}
                @endif
            </li>
            <li><strong>Genus:</strong> <em>${genus.genus().value()}</em></li>
            @if(!genus.commonNames().isEmpty())
                <li>
                    <strong>Also known as:</strong>
                    @for(var cn : genus.commonNames())
                        <span class="badge">${cn.value()}</span>
                    @endfor
                </li>
            @endif
        </ul>
    </section>

    <section>
        <h2>Species in this genus</h2>
        @if(children.isEmpty())
            <p><em>No species catalogued under this genus yet.</em></p>
        @else
            <div class="entity-grid">
                @for(var child : children)
                    @if(child instanceof PlantTaxonView.SpeciesView sv)
                        !{var s = sv.species();}
                        !{var speciesLabel = CommonName.first(s.commonNames()).map(CommonName::value).orElse(genus.genus().value() + " " + s.epithet().value());}
                        <article>
                            <header>
                                <a href="/plants/${s.name().value()}">
                                    <strong>${speciesLabel}</strong>
                                </a>
                            </header>
                            <p class="taxonomy"><em>${genus.genus().value()} ${s.epithet().value()}</em></p>
                            <p class="description-preview">${s.description().preschool()}</p>
                        </article>
                    @endif
                @endfor
            </div>
        @endif
    </section>
`)
