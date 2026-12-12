@import com.naturalist.authority.eol.traits.EolLicence
@import com.naturalist.authority.eol.traits.EolResource

@param EolResource resource

@template.layout.page(title = resource.title(), content = @`
    <h1>${resource.title()}</h1>
    <dl class="taxonomy">
        @if(resource.partner() != null)
            <dt>published by</dt>
            <dd>
                @if(resource.partnerHome() != null)
                    <a href="${resource.partnerHome().value()}" target="_blank" rel="external noopener">${resource.partner()}</a>
                @else
                    ${resource.partner()}
                @endif
            </dd>
        @endif
        <dt>licence</dt>
        <dd>
            @if(resource.licence().deed() != null)
                <a href="${resource.licence().deed().value()}" rel="license external">${resource.licence().label()}</a>
            @else
                <span class="not-reported">${resource.licence().label()}</span>
            @endif
            @if(resource.licenceOrigin() == EolLicence.Origin.ZENODO)
                <small>(from the source's own Zenodo record)</small>
            @elseif(resource.licenceOrigin() == EolLicence.Origin.CURATED)
                <small>(from our own reading of the source)</small>
            @endif
        </dd>
        @if(resource.zenodoRecord() != null)
            <dt>Zenodo record</dt>
            <dd><a href="https://zenodo.org/records/${resource.zenodoRecord()}" target="_blank" rel="external noopener">${resource.zenodoRecord()}</a></dd>
        @endif
    </dl>
    @if(resource.description() != null)
        <p>${resource.description()}</p>
    @endif
    <p><a href="https://eol.org/resources/${resource.resourceId()}" target="_blank" rel="external noopener">This source on eol.org ↗</a></p>
    <p><a href="/eol/resources">All sources</a></p>
`)
