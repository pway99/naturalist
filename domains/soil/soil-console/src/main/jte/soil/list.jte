@import com.naturalist.soil.SoilProfile
@import com.naturalist.zone.ZoneId
@import java.util.List
@import java.util.Map

@param List<SoilProfile> profiles
@param Map<ZoneId, String> zoneTitles = Map.of()

@template.layout.page(title = "Soil Profiles", content = @`
    <h1>Soil Profiles</h1>
    <p>Managed soil units in the garden, with their most recent lab analysis.</p>

    <div class="entity-grid">
        @for(var profile : profiles)
            !{var info = profile.info();}
            <article>
                <header>
                    <a href="/soil/profiles/${info.name().value()}">
                        <strong>${info.name().value()}</strong>
                    </a>
                </header>
                <dl class="taxonomy">
                    <dt>zone</dt>
                    <dd>${zoneTitles.getOrDefault(info.zone(), info.zone().value())}@if(info.isSubZoneScoped()) · ${info.subZoneName().value()}@endif</dd>
                    @if(profile.latestLabAnalysis().isPresent())
                        !{var latest = profile.latestLabAnalysis().get();}
                        <dt>crop</dt>
                        <dd>${latest.info().cropType().value()}</dd>
                        <dt>latest test</dt>
                        <dd>${latest.info().sampleDate().toString()}</dd>
                    @endif
                </dl>
            </article>
        @endfor
    </div>
`)
