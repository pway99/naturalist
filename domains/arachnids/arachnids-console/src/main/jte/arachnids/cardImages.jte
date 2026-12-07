@import com.naturalist.observation.OrganismImage
@import com.naturalist.arachnids.ArachnidImageId
@import com.naturalist.arachnids.ArachnidObservationId
@import com.naturalist.arachnids.ArachnidRankName
@import java.util.List

@param List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> images
@param String linkUrl
@param String alt

<a href="${linkUrl}" class="card-image-link">
    <figure class="card-image" data-rotate="${images.size() > 1}">
        @for(int i = 0; i < images.size(); i++)
            <%-- The 640 px tile, never the photo. A missing tile shows the placeholder. --%>
            <img src="/arachnids/images/tile/${images.get(i).resourceName().value()}"
                 alt="${alt}"
                 onerror="this.onerror=null;this.src='/images/photo-not-found.svg'"
                 loading="lazy"
                 class="${i == 0 ? "card-image-active" : ""}">
        @endfor
    </figure>
</a>
