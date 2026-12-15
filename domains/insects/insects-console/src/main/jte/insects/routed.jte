@param String note = null
<%-- The identify page's one-time routing line: the model's own words on why the photo landed in this domain,
     labelled as the model's. It arrives as ?routed= on the redirect and is not stored. --%>
@if(note != null)
    <p class="routed-note" role="status"><strong>From the identifier (model-written):</strong> ${note}</p>
@endif
