@import com.naturalist.observation.OrganismImage
@import com.naturalist.arachnids.ArachnidImageId
@import com.naturalist.arachnids.ArachnidObservationId
@import com.naturalist.arachnids.ArachnidRankName
@import com.naturalist.photos.PhotoId
@import java.util.List
@import java.util.Set

@param List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> images = java.util.List.of()
@param String alt = ""
@param Set<PhotoId> movable = Set.of()
@param String photoNotice = ""

@if(!photoNotice.isEmpty())
    <p class="photo-notice" role="status">${photoNotice}</p>
@endif
@if(!images.isEmpty())
    <section class="photos">
        <h2>Photos</h2>
        <div class="photo-grid">
            @for(var image : images)
                <div class="photo-item">
                    <%-- The tile links to the photo; photo-view.js opens it over the page. --%>
                    <a href="/photos/${image.photo().value().toString()}" data-photo-view>
                        <img src="/photos/${image.photo().value().toString()}/tile"
                             alt="${alt}"
                             loading="lazy"
                             onerror="this.onerror=null;this.src='/images/photo-not-found.svg'">
                    </a>
                    @template.components.wrongOrganism(
                        movable = movable.contains(image.photo()),
                        photo = image.photo().value().toString(),
                        domain = "arachnids",
                        rank = image.parentName().rank().name(),
                        name = image.parentName().value())
                </div>
            @endfor
        </div>
    </section>
@endif
