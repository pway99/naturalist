@import com.naturalist.ecology.console.ZoneNetwork

@param ZoneNetwork.Node node
@param String zone

@if(node.focusable())<a href="/?focus=${node.id()}&zone=${zone}">${node.label().value()}</a>@else${node.label().value()}@endif@if(node.scientificName() != null) <span class="graph-latin">${node.scientificName().value()}</span>@endif@if(node.sightings() > 0): seen in ${node.sightings()} ${node.sightings() == 1 ? "sighting" : "sightings"}@endif@if(!node.known()) <span class="graph-end-unknown">(not catalogued yet)</span>@endif@if(node.sightings() > 0 && !node.onBoard()) <span class="graph-gap">(not drawn: show all to draw it)</span>@endif
