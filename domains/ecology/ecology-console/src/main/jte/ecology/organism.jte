@param String name
@param String value = ""
@param String label = ""
@param String placeholder = "Search for an organism"

<div class="journal-organism">
    <input type="hidden" name="${name}" value="${value}" class="journal-organism-value">
    <input type="search" class="journal-organism-search" value="${label}" placeholder="${placeholder}"
           autocomplete="off" aria-label="${placeholder}">
    <ul class="journal-choices" hidden></ul>
</div>
