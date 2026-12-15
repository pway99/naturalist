@import com.naturalist.zone.console.ZoneViews

@param ZoneViews.ListPage page
@param String csrfParam = ""
@param String csrfToken = ""

@template.layout.page(title = "Zones", content = @`
    <h1>Your zones</h1>
    <p><a role="button" href="/zones/new">Add a zone</a></p>
    @if(page.yours().isEmpty())
        <p>You have no zones yet.</p>
    @else
        @template.zone.rows(rows = page.yours())
    @endif
    @if(!page.shared().isEmpty())
        <h2>Shared with everyone by other naturalists</h2>
        @template.zone.rows(rows = page.shared(), showOwner = true)
    @endif
`)
