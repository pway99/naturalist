@import com.naturalist.vertebrates.RankView
@import com.naturalist.photos.PhotoId
@import com.naturalist.vertebrates.VertebrateRankName
@import java.util.List
@import java.util.Map

@param List<RankView> ranks
@param Map<VertebrateRankName, List<PhotoId>> photos = java.util.Map.of()

<div class="entity-grid">
    @for(var rank : ranks)
        <article>
            <header>
                <a href="${rank.url()}"><strong>${rank.title()}</strong></a>
            </header>
            <p class="taxonomy"><em>${rank.scientific()}</em></p>
            <p class="description-preview">${rank.description().preschool()}</p>
            @if(!photos.getOrDefault(rank.name(), List.of()).isEmpty())
                @template.vertebrates.cardImages(photos = photos.get(rank.name()), linkUrl = rank.url(), alt = rank.title())
            @endif
        </article>
    @endfor
</div>
