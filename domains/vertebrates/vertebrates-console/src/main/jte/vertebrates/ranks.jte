@import com.naturalist.data.Page
@import com.naturalist.vertebrates.RankView

@param String plural
@param Page<RankView> ranks
@param String redescribeNotice = ""

@template.layout.page(title = "Bird and reptile " + plural, content = @`
    <h1>Bird and reptile ${plural}</h1>
    @if(!redescribeNotice.isEmpty())
        <p class="redescribe-notice" role="status">${redescribeNotice}</p>
    @endif
    <p><a href="/birds">Birds</a> &middot; <a href="/reptiles">Reptiles</a></p>
    @template.vertebrates.cards(ranks = ranks.content())
    @template.components.pager(page = ranks, baseUrl = "/vertebrates/" + plural)
`)
