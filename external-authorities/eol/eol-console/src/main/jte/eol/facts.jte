@import com.naturalist.authority.eol.console.EolFactsPage

@param EolFactsPage view

!{String kind = view.predicate().label() != null ? view.predicate().label() : view.predicate().uri().value();}
@template.layout.page(title = kind + " — " + view.title(), content = @`
    <h1>${kind} <small>· <a href="/eol/pages/${view.page().value()}">${view.title()}</a></small></h1>
    @if(view.facts().content().isEmpty())
        <p class="not-reported">No facts of this kind on this page.</p>
    @else
        <ul class="eol-fact-list">
            @for(var entry : view.facts().content())
                @template.eol.fact(entry = entry, names = view.names())
            @endfor
        </ul>
    @endif
    @template.components.pager(page = view.facts(), baseUrl = "/eol/pages/" + view.page().value() + "/traits/" + view.predicate().name().value())
`)
