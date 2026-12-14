@import com.naturalist.ecology.console.LogViews
@import com.naturalist.ecology.log.Pattern

@param LogViews.PatternPage pattern

@template.layout.page(title = "Patterns: " + pattern.subject(), content = @`
    <h1>${pattern.subject()}</h1>
    <p>Counted over your own log only. Counts of sightings show where you saw it.</p>
    @if(!pattern.enough())
        <p class="log-thin" role="status"><strong>Too little to go on yet.</strong>
            You have ${pattern.entries()} ${pattern.entries() == 1 ? "entry" : "entries"} for this; patterns start to mean something from ${Pattern.MINIMUM_ENTRIES}. The counts below are only what you have logged so far.</p>
    @endif
    @if(!pattern.firstSeen().isEmpty())
        <p>First seen ${pattern.firstSeen()}, most recently ${pattern.lastSeen()}.</p>
    @endif

    <h2>Where you saw it</h2>
    <h3>By soil</h3>
    @if(pattern.bySoil().isEmpty())
        <p>No sightings with a soil profile.</p>
    @else
        <ul class="log-list">
            @for(LogViews.GroupLine group : pattern.bySoil())
                <li>${group.label()}: ${group.count()} ${group.count() == 1 ? "sighting" : "sightings"}
                    @for(LogViews.Link link : group.entries())
                        <a class="log-small" href="${link.href()}">${link.label()}</a>
                    @endfor
                </li>
            @endfor
        </ul>
    @endif
    <h3>By soil temperature</h3>
    @if(pattern.bySoilTemperature().isEmpty())
        <p>No sightings with a soil temperature reading nearby.</p>
    @else
        <ul class="log-list">
            @for(LogViews.GroupLine group : pattern.bySoilTemperature())
                <li>${group.label()}: ${group.count()} ${group.count() == 1 ? "sighting" : "sightings"}
                    @for(LogViews.Link link : group.entries())
                        <a class="log-small" href="${link.href()}">${link.label()}</a>
                    @endfor
                </li>
            @endfor
        </ul>
    @endif

    <h2>While watching</h2>
    @if(pattern.stakeoutRates().isEmpty())
        <p>No stakeouts with a soil profile.</p>
    @else
        <ul class="log-list">
            @for(LogViews.RateLine rate : pattern.stakeoutRates())
                <li>${rate.label()}: ${rate.rate()} ${pattern.visitors() ? "visitors per 10 minutes" : "per 10 minutes while watching"} (${rate.watched()} watched)
                    @for(LogViews.Link link : rate.entries())
                        <a class="log-small" href="${link.href()}">${link.label()}</a>
                    @endfor
                </li>
            @endfor
        </ul>
    @endif
    <h2>Entries behind this</h2>
    @if(pattern.behind().isEmpty())
        <p>No entries yet.</p>
    @else
        <ul class="log-list">
            @for(LogViews.Link link : pattern.behind())
                <li><a href="${link.href()}">${link.label()}</a></li>
            @endfor
        </ul>
    @endif
    <p><a href="/log">Back to my log</a></p>
`)
