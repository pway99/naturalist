@param String note = null
@param Boolean notCheckedAgainstEol = null
<%-- The identify page's one-time routing line, shown on the rank page an identification landed on. Both values
     arrive as flash attributes from /identify, never from the URL, so no link can put text of its own here. The
     note is the model's own words, labelled as the model's. --%>
@if(note != null)
    <p class="routed-note" role="status"><strong>From the identifier (model-written):</strong> ${note}</p>
@endif
@if(Boolean.TRUE.equals(notCheckedAgainstEol))
    <p class="routed-note" role="status">EOL could not check this answer, so it was placed by the model's own names.</p>
@endif
