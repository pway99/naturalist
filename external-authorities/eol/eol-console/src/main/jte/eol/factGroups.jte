@import com.naturalist.authority.eol.EolPageId
@import com.naturalist.authority.eol.console.EolNames
@import com.naturalist.authority.eol.traits.EolPageTraits
@import java.util.List

<%-- A page's facts, one article for each kind: the first few, and a link to the rest. --%>
@param EolPageId page
@param List<EolPageTraits.Group> groups
@param EolNames names

@for(var group : groups)
    !{int total = group.ownCount() + group.inheritedCount();}
    <article class="eol-fact-group">
        <h3>${group.predicate().label() != null ? group.predicate().label() : group.predicate().uri().value()}
            <small>(${total})</small></h3>
        <ul class="eol-fact-list">
            @for(var entry : group.first())
                @template.eol.fact(entry = entry, names = names)
            @endfor
        </ul>
        @if(total > group.first().size())
            <p><a href="/eol/pages/${page.value()}/traits/${group.predicate().name().value()}">show all ${total}</a></p>
        @endif
    </article>
@endfor
