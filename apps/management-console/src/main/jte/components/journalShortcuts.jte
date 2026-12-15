<%-- Observe and Add photo on a species page: shortcuts into the naturalist's private journal. Each opens a new sighting
     with the organism filled in (domain|RANK|slug, the reference the sighting form posts for a participant); the photo
     input is on that form. Nothing is written on the species page itself, and signed out the journal sends the visitor
     to log in. Strings only, so every console module can compile it. --%>
@param String domain
@param String rank
@param String slug
!{String organism = java.net.URLEncoder.encode(domain + "|" + rank + "|" + slug, java.nio.charset.StandardCharsets.UTF_8);}
<p class="journal-shortcuts"><a href="/journal/sightings/new?organism=${organism}">Observe</a>
    &middot; <a href="/journal/sightings/new?organism=${organism}">Add photo</a></p>
