@import com.naturalist.authority.eol.hierarchy.EolHierarchyRelease
@import com.naturalist.authority.eol.traits.EolTraitRelease
@import org.jspecify.annotations.Nullable

@param @Nullable EolHierarchyRelease hierarchyRelease
@param @Nullable EolTraitRelease traitRelease

@template.layout.page(title = "Encyclopedia of Life", content = @`
    <h1>Encyclopedia of Life</h1>
    <p>EOL's tree of life (its Dynamic Hierarchy) and the facts EOL TraitBank gathers about each taxon, every one
        with the source it came from. Look a taxon up by its scientific name.</p>
    @template.eol.lookupForm()

    <h2>Releases</h2>
    <dl class="taxonomy">
        <dt>Dynamic Hierarchy</dt>
        @if(hierarchyRelease == null)
            <dd class="not-reported">none imported</dd>
        @else
            <dd>version ${hierarchyRelease.version()}: ${hierarchyRelease.taxonCount()} taxa,
                ${hierarchyRelease.synonymCount()} synonyms (Zenodo record ${hierarchyRelease.zenodoRecord()})</dd>
        @endif
        <dt>TraitBank</dt>
        @if(traitRelease == null)
            <dd class="not-reported">none imported</dd>
        @else
            <dd>snapshot ${traitRelease.snapshot().toString()}: ${traitRelease.traitCount()} facts from
                ${traitRelease.resourceCount()} sources (Zenodo record ${traitRelease.zenodoRecord()})</dd>
        @endif
    </dl>
    <p><a href="/eol/resources">The sources TraitBank's facts come from</a></p>
`)
