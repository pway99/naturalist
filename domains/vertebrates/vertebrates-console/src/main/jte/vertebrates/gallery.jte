@import com.naturalist.ddd.NamedValues
@import com.naturalist.photos.PhotoId
@import com.naturalist.vertebrates.VertebrateRankName
@import java.util.List
@import java.util.Set

@param List<PhotoId> photos
@param String alt
@param VertebrateRankName rank
@param Set<PhotoId> movable = java.util.Set.of()
@param String photoNotice = ""

@if(!photoNotice.isEmpty())
    <p class="photo-notice" role="status">${photoNotice}</p>
@endif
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
                    @template.components.wrongOrganism(
                        movable = movable.contains(photo),
                        photo = NamedValues.value(photo).toString(),
                        domain = "vertebrates",
                        rank = rank.rank().name(),
                        name = rank.value())
                </div>
            @endfor
        </div>
    </section>
@endif
