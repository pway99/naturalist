<%-- A link from a catalogue rank page to EOL's facts about the same taxon, through the /eol name lookup. Strings
     only, so every console module can compile it. --%>
@param String name
@param String rank = ""
!{var query = "name=" + java.net.URLEncoder.encode(name, java.nio.charset.StandardCharsets.UTF_8)
        + (rank.isBlank() ? "" : "&rank=" + java.net.URLEncoder.encode(rank, java.nio.charset.StandardCharsets.UTF_8));}
<p class="eol-facts-link"><a href="/eol/lookup?${query}">Facts about <em>${name}</em> from the Encyclopedia of Life</a></p>
