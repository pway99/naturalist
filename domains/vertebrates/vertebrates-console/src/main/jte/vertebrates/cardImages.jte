@import com.naturalist.ddd.NamedValues
@import com.naturalist.photos.PhotoId
@import java.util.List

@param List<PhotoId> photos
@param String linkUrl
@param String alt

<a href="${linkUrl}" class="card-image-link">
    <figure class="card-image" data-rotate="${photos.size() > 1}">
        @for(int i = 0; i < photos.size(); i++)
            <%-- The 640 px tile, never the photo. A missing tile shows the placeholder. --%>
            <img src="/photos/${NamedValues.value(photos.get(i)).toString()}/tile"
                 alt="${alt}"
                 onerror="this.onerror=null;this.src='/images/photo-not-found.svg'"
                 loading="lazy"
                 class="${i == 0 ? "card-image-active" : ""}">
        @endfor
    </figure>
</a>
