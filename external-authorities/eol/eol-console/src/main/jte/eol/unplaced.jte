@import com.naturalist.authority.eol.Eol
@import com.naturalist.authority.eol.console.EolUnplacedPage

@param EolUnplacedPage view

@template.layout.page(title = view.title(), content = @`
    <header class="eol-taxon-header">
        <h1>${view.title()}</h1>
        @if(!view.recordedAs().isEmpty())
            <p>Its sources record it as <em>${String.join(", ", view.recordedAs())}</em>.</p>
        @endif
        <p>The imported EOL hierarchy does not hold this page, so its place in the tree of life is not shown.</p>
        <p><a href="${Eol.deepLink(view.page()).value()}" target="_blank" rel="external noopener">This page on eol.org ↗</a></p>
    </header>

    <section class="eol-facts">
        <h2>Facts from EOL TraitBank</h2>
        @template.eol.factGroups(page = view.page(), groups = view.traits().groups(), names = view.names())
    </section>
`)
