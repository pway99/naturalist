<%-- A link from a catalogue entry's page to the home page's relationship graph, centred on that entry. Use it
     only on pages for entries the graph can focus on: an insect species, a plant species, a plant program and a
     compound, which the domains' EntityRelations providers resolve by the same slug. Genus and family pages stay
     off it, since the graph draws those as rectangles it cannot centre on. Strings only, so every console module can compile it. --%>
@param String domain
@param String slug
!{var focus = java.net.URLEncoder.encode(domain, java.nio.charset.StandardCharsets.UTF_8)
        + "/" + java.net.URLEncoder.encode(slug, java.nio.charset.StandardCharsets.UTF_8);}
<p class="graph-focus-link"><a href="/?focus=${focus}">See how it connects &rarr;</a></p>
