@import com.naturalist.authority.eol.traits.EolAttribution

@param EolAttribution attribution

<p class="eol-attribution">
    <span aria-hidden="true">↳</span>
    <a href="/eol/resources/${attribution.resource().value()}">${attribution.resourceTitle()}</a>
    @if(attribution.partner() != null && !attribution.partner().equals(attribution.resourceTitle()))
        · ${attribution.partner()}
    @endif
    ·
    @if(attribution.licence().deed() != null)
        <a href="${attribution.licence().deed().value()}" rel="license external">${attribution.licence().label()}</a>
    @else
        <span class="not-reported">${attribution.licence().label()}</span>
    @endif
    @if(attribution.source() != null)
        · <a href="${attribution.source().value()}" target="_blank" rel="external noopener">source ↗</a>
    @endif
    · <a href="${attribution.record().value()}" target="_blank" rel="external noopener">record ↗</a>
</p>
