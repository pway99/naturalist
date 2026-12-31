<%-- A link from a catalogue rank page to EOL's facts about the same taxon: the EOL page the rank holds, or, while it
     holds none, the /eol name lookup. Strings only, so every console module can compile it. --%>
@param String name
@param String rank = ""
@param String page = null
!{var query = "name=" + java.net.URLEncoder.encode(name, java.nio.charset.StandardCharsets.UTF_8)
        + (rank.isBlank() ? "" : "&rank=" + java.net.URLEncoder.encode(rank, java.nio.charset.StandardCharsets.UTF_8));}
!{var href = page == null ? "/eol/lookup?" + query : "/eol/pages/" + page;}
<p class="eol-facts-link"><a href="${href}">Facts about <em>${name}</em> from the Encyclopedia of Life</a></p>
