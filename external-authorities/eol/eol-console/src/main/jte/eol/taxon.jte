@import com.naturalist.authority.eol.Eol
@import com.naturalist.authority.eol.console.EolContextBar
@import com.naturalist.authority.eol.console.EolTaxonPage

@param EolTaxonPage view

!{var taxon = view.taxon();}
@template.layout.page(title = taxon.canonicalName(), content = @`
    @if(view.contextBar() != null)
        !{var bar = view.contextBar();}
        <%-- The catalogue's two-row context bar, so a naturalist who follows a clade or taxon here keeps their
             place: the tree-of-life row (our clades over EOL's tree, each linking back to its clade page; hover
             for the narrower clades) and the rank row. A plain EOL node links to its page here. --%>
        <div class="context-bar">
            @if(bar.hasClades())
                <nav class="clade-trail" aria-label="Phylogenetic lineage">
                    <span class="clade-trail-label">Tree of life</span>
                    @for(int i = 0; i < bar.cladeSteps().size(); i++)
                        @if(i > 0)
                            <span class="clade-trail-sep" aria-hidden="true">›</span>
                        @endif
                        !{var node = bar.cladeSteps().get(i);}
                        !{var narrower = bar.narrowerOf(node);}
                        <span class="clade-node">
                            @if(bar.isSubject(node))
                                <span class="clade-trail-node clade-trail-current"><strong>${node.displayName()}</strong></span>
                            @else
                                !{var url = EolContextBar.pageUrl(node);}
                                @if(url != null)
                                    <a class="clade-trail-node" href="${url}">${node.displayName()}</a>
                                @else
                                    <span class="clade-trail-node">${node.displayName()}</span>
                                @endif
                            @endif
                            @if(!narrower.isEmpty())
                                <span class="clade-node-caret" aria-hidden="true">▾</span>
                                <span class="clade-menu" role="menu">
                                    @for(var child : narrower)
                                        !{var childUrl = EolContextBar.pageUrl(child);}
                                        @if(childUrl != null)
                                            <a role="menuitem" href="${childUrl}">${child.displayName()}</a>
                                        @else
                                            <span role="menuitem">${child.displayName()}</span>
                                        @endif
                                    @endfor
                                </span>
                            @endif
                        </span>
                    @endfor
                </nav>
            @endif
            <nav class="breadcrumb-trail" aria-label="Taxonomic placement">
                @for(var step : bar.rankedAncestry())
                    !{var stepUrl = EolContextBar.pageUrl(step);}
                    <span class="breadcrumb-segment">
                        <span class="breadcrumb-rank">${EolContextBar.rankLabel(step)}</span>
                        @if(stepUrl != null)
                            <a href="${stepUrl}">${step.displayName()}</a>
                        @else
                            <span class="breadcrumb-name">${step.displayName()}</span>
                        @endif
                    </span>
                    <span class="breadcrumb-sep" aria-hidden="true">›</span>
                @endfor
                !{var subjectRank = EolContextBar.rankLabel(bar.tree().subject());}
                <span class="breadcrumb-segment">
                    @if(subjectRank != null)
                        <span class="breadcrumb-rank">${subjectRank}</span>
                    @elseif(taxon.rank() != null)
                        <span class="breadcrumb-rank">${taxon.rank().value()}</span>
                    @endif
                    <span class="breadcrumb-current"><strong>${bar.tree().subject().displayName()}</strong></span>
                </span>
            </nav>
        </div>
    @endif
    <header class="eol-taxon-header">
        <h1>${taxon.scientificName()}
            @if(taxon.rank() != null)<small> · ${taxon.rank().value()}</small>@endif
        </h1>
        <p><a href="${Eol.deepLink(taxon.pageId()).value()}" target="_blank" rel="external noopener">This page on eol.org ↗</a></p>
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
