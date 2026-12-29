@import com.naturalist.data.Page
@import com.naturalist.vertebrates.RankView

@param String plural
@param Page<RankView> ranks

@template.layout.page(title = "Bird and reptile " + plural, content = @`
    <h1>Bird and reptile ${plural}</h1>
    <p><a href="/birds">Birds</a> &middot; <a href="/reptiles">Reptiles</a></p>
    @template.vertebrates.cards(ranks = ranks.content())
    @template.components.pager(page = ranks, baseUrl = "/vertebrates/" + plural)
`)
