@import com.naturalist.authority.eol.traits.EolResource
@import com.naturalist.data.Page

@param Page<EolResource> resources

@template.layout.page(title = "EOL TraitBank sources", content = @`
    <h1>EOL TraitBank sources</h1>
    <p>The datasets TraitBank's facts come from, each under its own licence.</p>
    <ul class="eol-resources">
        @for(var resource : resources.content())
            <li>
                <a href="/eol/resources/${resource.name().value()}">${resource.title()}</a>
                @if(resource.partner() != null && !resource.partner().equals(resource.title())) · ${resource.partner()}@endif
                · ${resource.licence().label()}
            </li>
        @endfor
    </ul>
    @template.components.pager(page = resources, baseUrl = "/eol/resources")
`)
