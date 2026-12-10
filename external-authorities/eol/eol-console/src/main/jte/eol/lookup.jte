@import com.naturalist.authority.eol.hierarchy.EolNameMatch
@import java.util.List

@param String name
@param String rank
@param List<EolNameMatch> matches

@template.layout.page(title = "EOL lookup", content = @`
    <h1>EOL lookup</h1>
    @template.eol.lookupForm(name = name, rank = rank)
    @if(matches.isEmpty())
        @if(name.isBlank())
            <p>Enter a scientific name.</p>
        @else
            <p class="not-reported">EOL has no taxon named <em>${name}</em>@if(!rank.isBlank()) at rank ${rank}@endif.</p>
        @endif
    @else
        <ul class="eol-matches">
            @for(var match : matches)
                !{var accepted = match.accepted();}
                <li>
                    @if(accepted.pageId() != null)
                        <a href="/eol/pages/${accepted.pageId().value()}">${accepted.scientificName()}</a>
                    @else
                        ${accepted.scientificName()} <span class="not-reported">(no EOL page)</span>
                    @endif
                    @if(accepted.rank() != null)<small>${accepted.rank().value()}</small>@endif
                    @if(match.synonym() != null)
                        <small>— through the synonym ${match.synonym().scientificName()}</small>
                    @endif
                </li>
            @endfor
        </ul>
    @endif
`)
