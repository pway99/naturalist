@import com.naturalist.ddd.NamedValues
@import com.naturalist.library.CladeStep
@import com.naturalist.library.CladeView
@import com.naturalist.library.clade.CladeUrls
@import java.util.Map

@param CladeView view
@param Map<String, String> rankLinks = java.util.Map.of()
@param String descriptionPreschool = ""
@param String descriptionElementary = ""
@param String descriptionSecondary = ""
@param String descriptionUniversity = ""

@template.layout.page(title = view.subject().displayName(), content = @`
    <div class="context-bar">
        <nav class="breadcrumb-trail" aria-label="Phylogenetic lineage">
            @for(var step : view.ancestry())
                <span class="breadcrumb-segment">
                    @if(step.kind() == CladeStep.Kind.EOL_NODE)
                        <%-- a node of EOL's tree no clade bookmarks: no page of ours, so it links out to EOL --%>
                        @if(step.eolPage() != null)
                            <a href="${step.eolPage().value()}" rel="external">${step.displayName()}</a>
                        @else
                            ${step.displayName()}
                        @endif
                    @else
                        @if(step.rank().isPresent())
                            !{var r = step.rank().get().name();}
                            <span class="breadcrumb-rank"><a href="${rankLinks.get(NamedValues.value(step.name()))}">${r.charAt(0) + r.substring(1).toLowerCase()}</a></span>
                        @endif
                        <a href="${CladeUrls.of(NamedValues.value(step.name()))}">${step.displayName()}</a>
                        @if(step.kind() == CladeStep.Kind.BETWEEN_RUNGS)
                            <span class="clade-trail-flag" title="Not in EOL's tree">ⓘ</span>
                        @endif
                    @endif
                </span>
                <span class="breadcrumb-sep" aria-hidden="true">›</span>
            @endfor
            <span class="breadcrumb-segment">
                @if(view.subject().rank().isPresent())
                    !{var sr = view.subject().rank().get().name();}
                    <span class="breadcrumb-rank"><a href="${rankLinks.get(NamedValues.value(view.subject().name()))}">${sr.charAt(0) + sr.substring(1).toLowerCase()}</a></span>
                @endif
                <span class="breadcrumb-current"><strong>${view.subject().displayName()}</strong></span>
            </span>
            @template.components.infoPopover(
                id = "clade-rank-help",
                label = "Why do some of these clades show a Linnaean rank?",
                text = "These names are <strong>clades</strong> — real branches of the tree of life. A few"
                    + " also carry a famous Linnaean rank (Kingdom, Phylum, Class…), shown above the name;"
                    + " branches like <em>Eukaryota</em> and <em>Holometabola</em> have no such rank.",
                moreHref = "/concepts/clade-taxonomy-relation",
                moreLabel = "More on clades vs. taxonomy →")
        </nav>
    </div>

    <h1>${view.subject().displayName()}</h1>
    @if(view.subject().eolNameDiffers())
        <p class="clade-eol-name">EOL: ${view.subject().eolName()}</p>
    @endif
    @if(view.subject().kind() == CladeStep.Kind.BETWEEN_RUNGS)
        <p class="clade-between-rungs"><strong>Not in EOL's tree.</strong> Scientists recognise this group between
            two of EOL's rungs; it rests on
            @for(var citation : view.subject().references())<span class="clade-reference"><a href="${citation.authorityReference().url().value()}" target="naturalist-citation">${citation.title()}</a></span> @endfor
        </p>
    @elseif(view.subject().eolPage() != null)
        !{var eolPageId = com.naturalist.authority.eol.Eol.pageIdOf(view.subject().eolPage());}
        <p class="clade-eol-link"><a href="${view.subject().eolPage().value()}" rel="external">This clade on EOL</a>@if(eolPageId.isPresent())
            · <a href="/eol/pages/${eolPageId.get().value()}">its facts from EOL TraitBank</a>@endif</p>
    @endif

    <p class="clade-concept-links">
        <a href="/concepts/clade">What is a clade?</a> ·
        <a href="/concepts/clade-taxonomy-relation">Clades vs. taxonomy</a> ·
        <a href="/concepts/taxonomic-rank">Rank ladder</a>
    </p>

    @template.components.description(
        preschool = descriptionPreschool,
        elementary = descriptionElementary,
        secondary = descriptionSecondary,
        university = descriptionUniversity)

    @if(!view.children().isEmpty())
        <section>
            <h2>Direct descendants</h2>
            <ul class="clade-children">
                @for(var child : view.children())
                    <li><a href="${CladeUrls.of(NamedValues.value(child.name()))}">${child.displayName()}</a></li>
                @endfor
            </ul>
        </section>
    @endif
`)
