@import com.naturalist.ddd.NamedValues
@import com.naturalist.photos.PhotoId
@import java.util.List

@param List<PhotoId> photos
@param String alt

@if(!photos.isEmpty())
    <section class="photos">
        <h2>Photos</h2>
        <div class="photo-grid">
            @for(PhotoId photo : photos)
                <div class="photo-item">
                    <%-- The tile links to the photo; photo-view.js opens it over the page. --%>
                    <a href="/photos/${NamedValues.value(photo).toString()}" data-photo-view>
                        <img src="/photos/${NamedValues.value(photo).toString()}/tile"
                             alt="${alt}"
                             loading="lazy"
                             onerror="this.onerror=null;this.src='/images/photo-not-found.svg'">
                    </a>
                </div>
            @endfor
        </div>
    </section>
@endif
