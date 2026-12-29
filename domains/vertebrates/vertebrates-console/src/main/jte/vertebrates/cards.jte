@import com.naturalist.vertebrates.RankView
@import java.util.List

@param List<RankView> ranks

<div class="entity-grid">
    @for(var rank : ranks)
        <article>
            <header>
                <a href="${rank.url()}"><strong>${rank.title()}</strong></a>
            </header>
            <p class="taxonomy"><em>${rank.scientific()}</em></p>
            <p class="description-preview">${rank.description().preschool()}</p>
        </article>
    @endfor
</div>
