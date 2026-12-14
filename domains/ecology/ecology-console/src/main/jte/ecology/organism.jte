@param String name
@param String value = ""
@param String label = ""
@param String placeholder = "Search for an organism"

<div class="log-organism">
    <input type="hidden" name="${name}" value="${value}" class="log-organism-value">
    <input type="search" class="log-organism-search" value="${label}" placeholder="${placeholder}"
           autocomplete="off" aria-label="${placeholder}">
    <ul class="log-choices" hidden></ul>
</div>
