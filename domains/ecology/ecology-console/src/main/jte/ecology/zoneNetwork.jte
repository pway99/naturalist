@import com.naturalist.ecology.console.ZoneNetwork
@import com.naturalist.ecology.console.ZoneNetworkViews

@param ZoneNetworkViews.NetworkPage network

@template.layout.page(title = "Who visits what: " + network.zoneName(), content = @`
    <h1>Who visits what in ${network.zoneName()}</h1>
    <p>From your own sightings in <a href="${network.zoneHref()}">${network.zoneName()}</a> only: a line for each
        plant and visitor you have seen together here, wider for more sightings. Grey lines are what the catalogue
        says; they are not sightings.</p>

    @if(network.empty())
        <p role="status">You have not recorded a sighting in ${network.zoneName()} yet.
            <a href="${network.newSightingHref()}">Record a sighting here</a> to start its network.</p>
    @else
        @if(!network.showAllHref().isEmpty())
            <p class="graph-note" role="status">The drawing shows the 20 plants and 20 visitors seen most often here.
                <a href="${network.showAllHref()}">Show all ${network.total()}</a></p>
        @endif
        @if(network.drawn())
            <%-- Shown by zone-network.js: with no script the button would do nothing. --%>
            <div class="zone-network-controls" hidden>
                <button type="button" id="zone-network-catalogue" class="secondary outline" aria-pressed="true">The
                    catalogue's lines</button>
            </div>
        @endif
        <div class="graph-stage">
            <div class="graph-main">
                @if(network.drawn())
                    <div id="zone-network" class="graph-canvas zone-network-canvas" role="img"
                         aria-label="Plants on the left, visitors on the right, a line for each pair seen together. The same pairs are listed below.">
                        <noscript><p class="graph-noscript">The drawing needs JavaScript. The same pairs are listed
                            below.</p></noscript>
                    </div>
                    <div class="graph-legend zone-network-legend" aria-hidden="true">
                        <span class="zone-network-legend-seen">Seen here</span>
                        <span class="zone-network-legend-catalogue">The catalogue</span>
                        <span class="zone-network-legend-inherited">The catalogue, from a genus or family</span>
                        <span class="zone-network-legend-not-yet">Not seen here yet</span>
                    </div>
                @endif
                <h2 class="graph-links-head">The same pairs, as a list</h2>
                @if(network.pairs().isEmpty())
                    <p>No plant and visitor seen together here yet.</p>
                @else
                    <ul id="zone-network-links" class="graph-links">
                        @for(ZoneNetworkViews.PairLine pair : network.pairs())
                            <li>
                                @if(pair.seen())
                                    <a href="${pair.href()}">${pair.first()} and ${pair.second()}</a>:
                                    <span>${pair.phrase()}</span>@if(!pair.kinds().isEmpty()) (${pair.kinds()})@endif
                                @else
                                    <a href="${pair.href()}">${pair.first()} <span class="graph-rel">${pair.phrase()}</span>
                                        ${pair.second()}</a> (the catalogue@if(!pair.note().isEmpty()), ${pair.note()}@endif)
                                @endif
                            </li>
                        @endfor
                    </ul>
                @endif
            </div>
            <aside id="zone-network-panel" class="graph-panel" aria-live="polite">
                <p class="graph-hint">Click a line to see the sightings behind it, or a circle to see everything the
                    catalogue links it to.</p>
            </aside>
        </div>

        <h2>Plants seen here</h2>
        @if(network.plants().isEmpty())
            <p>None yet.</p>
        @else
            <ul class="graph-links">
                @for(ZoneNetwork.Node node : network.plants())
                    <li>@template.ecology.zoneNetworkNode(node = node, zone = network.zone())</li>
                @endfor
            </ul>
        @endif
        <h2>Visitors seen here</h2>
        @if(network.visitors().isEmpty())
            <p>None yet.</p>
        @else
            <ul class="graph-links">
                @for(ZoneNetwork.Node node : network.visitors())
                    <li>@template.ecology.zoneNetworkNode(node = node, zone = network.zone())</li>
                @endfor
            </ul>
        @endif
        @if(!network.notSeenHereYet().isEmpty())
            <h2>Not seen here yet</h2>
            <p>The catalogue links these to what you have seen here: watch for them.</p>
            <ul class="graph-links">
                @for(ZoneNetwork.Node node : network.notSeenHereYet())
                    <li>@template.ecology.zoneNetworkNode(node = node, zone = network.zone())</li>
                @endfor
            </ul>
        @endif
        @if(!network.alsoSuggested().isEmpty())
            <h2>The catalogue also suggests</h2>
            <ul class="graph-links">
                @for(ZoneNetwork.Node node : network.alsoSuggested())
                    <li>@template.ecology.zoneNetworkNode(node = node, zone = network.zone())</li>
                @endfor
            </ul>
        @endif
        @if(!network.alsoRecorded().isEmpty())
            <h2>Also recorded</h2>
            <ul class="graph-links">
                @for(ZoneNetwork.Node node : network.alsoRecorded())
                    <li>@template.ecology.zoneNetworkNode(node = node, zone = network.zone())</li>
                @endfor
            </ul>
        @endif

        @if(network.drawn())
            <script type="application/json" id="zone-network-data">$unsafe{network.json()}</script>
            <script src="/js/vendor/cytoscape/cytoscape.min.js" defer></script>
            <script src="/js/zone-network.js" defer></script>
        @endif
    @endif
`)
