@import com.naturalist.authority.eol.console.EolNames
@import com.naturalist.authority.eol.traits.EolPageTraits
@import com.naturalist.authority.eol.traits.EolTraitValue

@param EolPageTraits.Entry entry
@param EolNames names

!{var trait = entry.trait();}
<li class="eol-fact">
    <span class="eol-value">
        @if(trait.value() instanceof EolTraitValue.TermValue term)
            ${names.label(term.term())}
        @elseif(trait.value() instanceof EolTraitValue.Measurement measurement)
            ${measurement.measurement()}@if(measurement.units() != null) ${names.label(measurement.units())}@endif
        @elseif(trait.value() instanceof EolTraitValue.Literal literal)
            ${literal.text()}
        @elseif(trait.value() instanceof EolTraitValue.PageValue linked)
            <a href="/eol/pages/${linked.page().value()}">${names.pageName(linked.page())}</a>
        @endif
    </span>
    @if(trait.sex() != null)
        <span class="eol-qualifier">${names.label(trait.sex())}</span>
    @endif
    @if(trait.lifeStage() != null)
        <span class="eol-qualifier">${names.label(trait.lifeStage())}</span>
    @endif
    @if(trait.statisticalMethod() != null)
        <span class="eol-qualifier">${names.label(trait.statisticalMethod())}</span>
    @endif
    @if(trait.sampleSize() != null)
        <span class="eol-qualifier">(sample size ${trait.sampleSize()})</span>
    @endif
    @if(entry.inheritedFrom() != null)
        <span class="eol-inherited">inherited from
            <a href="/eol/pages/${entry.inheritedFrom().value()}">${names.pageName(entry.inheritedFrom())}</a></span>
    @endif
    @template.eol.attribution(attribution = entry.attribution())
</li>
