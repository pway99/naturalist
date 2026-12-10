@import com.naturalist.authority.eol.Eol
@import com.naturalist.authority.eol.console.EolTaxonPage

@param EolTaxonPage view

!{var taxon = view.taxon();}
@template.layout.page(title = taxon.canonicalName(), content = @`
    <header class="eol-taxon-header">
        <h1>${taxon.scientificName()}
            @if(taxon.rank() != null)<small> · ${taxon.rank().value()}</small>@endif
        </h1>
        <p><a href="${Eol.deepLink(taxon.pageId()).value()}" rel="external">This page on eol.org ↗</a></p>
    </header>

    @if(view.lineage() != null)
        <p class="eol-lineage" aria-label="Lineage">
            @for(var step : view.lineage().steps())
                @if(step.pageId() == null)
                    ${step.canonicalName()} ›
                @elseif(!step.pageId().equals(taxon.pageId()))
                    <a href="/eol/pages/${step.pageId().value()}">${step.canonicalName()}</a> ›
                @endif
            @endfor
            <strong>${taxon.canonicalName()}</strong>
        </p>
    @endif

    @if(!view.children().content().isEmpty())
        <section class="eol-children">
            <h2>Children</h2>
            <p>
                @for(var child : view.children().content())
                    @if(child.pageId() != null)
                        <a href="/eol/pages/${child.pageId().value()}">${child.canonicalName()}</a>
                    @else
                        ${child.canonicalName()}
                    @endif
                    @if(child.rank() != null)<small>(${child.rank().value()})</small>@endif
                    ·
                @endfor
            </p>
            @template.components.pager(page = view.children(), baseUrl = "/eol/pages/" + taxon.pageId().value())
        </section>
    @endif

    <section class="eol-facts">
        <h2>Facts from EOL TraitBank</h2>
        @if(!view.hasFacts())
            <p class="not-reported">EOL TraitBank holds no facts for this taxon.</p>
        @else
            @for(var group : view.traits().groups())
                !{int total = group.ownCount() + group.inheritedCount();}
                <article class="eol-fact-group">
                    <h3>${group.predicate().label() != null ? group.predicate().label() : group.predicate().uri().value()}
                        <small>(${total})</small></h3>
                    <ul class="eol-fact-list">
                        @for(var entry : group.first())
                            @template.eol.fact(entry = entry, names = view.names())
                        @endfor
                    </ul>
                    @if(total > group.first().size())
                        <p><a href="/eol/pages/${taxon.pageId().value()}/traits/${group.predicate().name().value()}">show all ${total}</a></p>
                    @endif
                </article>
            @endfor
        @endif
    </section>
`)
