@import com.naturalist.ecology.console.JournalViews
@import com.naturalist.ecology.console.ZoneNetworkViews
@import gg.jte.Content

@param ZoneNetworkViews.PairPage pair
@param boolean fragment = false

!{Content panel = @`
    <div class="graph-kind">Seen in ${pair.zoneName()}</div>
    <h2>${pair.first()} and ${pair.second()}</h2>
    @if(pair.kinds().isEmpty())
        <p class="graph-gap">You have not recorded these two together here.</p>
    @else
        <ul class="graph-links">
            @for(ZoneNetworkViews.KindCount kind : pair.kinds())
                <li>${kind.kind()}: ${kind.sightings()} ${kind.sightings() == 1 ? "sighting" : "sightings"}</li>
            @endfor
        </ul>
    @endif
    @if(!pair.sightings().isEmpty())
        <h3>Your sightings</h3>
        <ul class="graph-links">
            @for(JournalViews.Link link : pair.sightings())
                <li><a href="${link.href()}">${link.label()}</a></li>
            @endfor
        </ul>
        @if(!pair.newerHref().isEmpty())
            <a href="${pair.newerHref()}" hx-get="${pair.newerHref()}" hx-target="#zone-network-panel">Newer sightings</a>
        @endif
        @if(!pair.olderHref().isEmpty())
            <a href="${pair.olderHref()}" hx-get="${pair.olderHref()}" hx-target="#zone-network-panel">Older sightings</a>
        @endif
    @endif
    <h3>Catalogue</h3>
    @if(pair.catalogue().isEmpty())
        <p class="graph-gap">The catalogue does not link these two.</p>
    @else
        @for(ZoneNetworkViews.CatalogueLine line : pair.catalogue())
            <p><strong>${line.from()} <span class="graph-rel">${line.label()}</span> ${line.to()}</strong>
                @if(!line.inherited().isEmpty())<br><span class="graph-gap">Inherited from ${line.inherited()}.</span>@endif</p>
            @if(line.why().isEmpty())
                <p class="graph-gap">Not written yet at this depth.</p>
            @else
                <p>${line.why()}</p>
            @endif
        @endfor
    @endif
`;}

@if(fragment)
    ${panel}
@else
    @template.layout.page(title = pair.first() + " and " + pair.second(), content = @`
        <p><a href="${pair.networkHref()}">Back to who visits what in ${pair.zoneName()}</a></p>
        <div id="zone-network-panel" class="graph-panel">${panel}</div>
    `)
@endif
