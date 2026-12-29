@import com.naturalist.vertebrates.FactsPanel

@param FactsPanel.Safety safety = null

<%-- First on a reptile's page. A danger is told by its words, its sign and its outline as well as its colour.
     A div, not a section: the site draws every section on a page as a plain card. --%>
@if(safety != null)
    <div class="${safety.dangerous() ? "safety-notice safety-danger" : "safety-notice"}" aria-label="Safety"
         role="${safety.dangerous() ? "alert" : "note"}">
        <p class="safety-headline"><strong>@if(safety.dangerous())<span aria-hidden="true">⚠</span> @endif${safety.headline()}</strong>
            @if(safety.trueOf() != null)
                <span class="fact-true-of">(true of ${safety.trueOf()})</span>
            @endif
        </p>
        <p>${safety.advice()}</p>
    </div>
@endif
