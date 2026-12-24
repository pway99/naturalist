@import com.naturalist.chemistry.compound.Compound
@import com.naturalist.data.Page
@import java.util.Set

@param Page<Compound> compoundsPage
@param Set<String> depictableSlugs = java.util.Set.of()

@template.layout.page(title = "Chemistry Catalog", content = @`
    <h1>Chemistry Catalog</h1>
    <p>Compounds catalogued. <a href="/chemistry/products">View products &rarr;</a>
        &middot; <a href="/chemistry/elements">View elements &rarr;</a></p>

    <div class="entity-grid">
        @for(var c : compoundsPage.content())
            <article>
                <header>
                    <a href="/chemistry/${c.name().value()}">
                        <strong>${c.commonName()}</strong>
                    </a>
                    <span class="badge category-badge">${c.category().name()}</span>
                    @if(!c.isSafe())
                        <span class="badge guild-apex_predator">hazardous</span>
                    @endif
                    @if(c.isFumigant())
                        <span class="badge guild-pollinator">fumigant</span>
                    @endif
                </header>
                @if(depictableSlugs.contains(c.name().value()))
                    <a href="/chemistry/${c.name().value()}" class="compound-depiction-link"
                       data-structure-url="/chemistry/${c.name().value()}/structure.sdf">
                        <img src="/chemistry/${c.name().value()}/depiction.svg"
                             alt="2D structural depiction of ${c.commonName()}"
                             class="compound-depiction-thumb"/>
                    </a>
                @endif
                <p class="taxonomy">
                    <code>${c.name().value()}</code>
                </p>
                <p class="description-preview">
                    <strong>Formula:</strong> <code>${c.formula()}</code><br>
                    <strong>Structural type:</strong> ${c.structuralType().getClass().getSimpleName()}<br>
                    <strong>Nature:</strong> ${c.classification().chemicalNature().name()}
                    &middot; <strong>Form:</strong> ${c.classification().physicalForm().name()}<br>
                    <strong>pH:</strong> ${c.phCharacter().name()}
                </p>
                <footer>
                    <a href="/chemistry/${c.name().value()}">
                        Compound details &rarr;
                    </a>
                </footer>
            </article>
        @endfor
    </div>

    @template.components.pager(page = compoundsPage, baseUrl = "/chemistry")
    <%-- Hovering a card's drawing (tapping it on a phone) turns it into its 3D model: one viewer, moved
         from card to card, with 3Dmol.js loaded on the first hover. Without JavaScript or WebGL the
         drawings stay as they are. --%>
    <script src="/js/molecule-viewer.js?v=4" data-viewer-src="/js/vendor/3dmol/3Dmol-min.js" defer></script>
`)
