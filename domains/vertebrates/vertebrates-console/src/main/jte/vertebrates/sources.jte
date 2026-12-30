@import com.naturalist.authority.OnlineSource
@import com.naturalist.vertebrates.SourceView
@import java.util.List

@param List<SourceView> sources = java.util.List.of()

@if(!sources.isEmpty())
    <section class="citations">
        <h2>Sources</h2>
        <ul class="citation-list">
            @for(var source : sources)
                <li>
                    <a href="${source.citation().authorityReference().url().value()}"
                       target="naturalist-citation">${source.citation().title()}</a>
                    @if(source.citation() instanceof OnlineSource os && (os.author() != null || os.year() != null))
                        <span class="citation-meta">
                            — @if(os.author() != null)${os.author()}@endif@if(os.author() != null && os.year() != null), @endif@if(os.year() != null)${os.year()}@endif
                        </span>
                    @endif
                    @if(source.trueOf() != null)
                        <small class="citation-source">(for ${source.trueOf()})</small>
                    @endif
                    @if(source.note() != null)
                        <span class="citation-note">— ${source.note()}</span>
                    @endif
                </li>
            @endfor
        </ul>
    </section>
@endif
