@import com.naturalist.console.metrics.MetricsController.MetricsPage

@param MetricsPage page

@template.layout.page(title = "Metrics", content = @`
    <section class="metrics">
        <h1>Metrics</h1>
        <p>Where errors are occurring, from the running Prometheus. Pick what to count and a tag
            to group by; click a bar to filter on its value.</p>

        <nav class="metrics-choices" aria-label="Source">
            @for(var link : page.sources())
                <a href="${link.href()}" aria-current="${link.current() ? "page" : null}">${link.label()}</a>
            @endfor
            <span class="metrics-gap"></span>
            @for(var link : page.windows())
                <a href="${link.href()}" aria-current="${link.current() ? "page" : null}">${link.label()}</a>
            @endfor
        </nav>

        <nav class="metrics-choices" aria-label="Group by">
            <span>Group by</span>
            @for(var link : page.groupBys())
                <a href="${link.href()}" aria-current="${link.current() ? "page" : null}">${link.label()}</a>
            @endfor
        </nav>

        @if(!page.chips().isEmpty())
            <ul class="metrics-chips" aria-label="Filters">
                @for(var chip : page.chips())
                    <li><span>${chip.tag()}: ${chip.value()}</span>
                        <a href="${chip.removeHref()}" aria-label="Remove ${chip.tag()} filter">&times;</a></li>
                @endfor
            </ul>
        @endif
        @if(page.carry().isPresent())
            <p class="metrics-carry"><a href="${page.carry().get().href()}">${page.carry().get().label()}</a></p>
        @endif

        @for(var message : page.messages())
            <p class="metrics-message">${message}</p>
        @endfor

        <section class="metrics-section">
            <h2>${page.query().source().key()} by ${page.query().by()}, last ${page.query().window().key()}</h2>
            @template.metrics.ranked(page = page)
        </section>

        <section class="metrics-section">
            <h2>Over time</h2>
            @template.metrics.timeline(page = page)
        </section>

        <section class="metrics-section">
            <h2>Series</h2>
            @if(!page.seriesAnswered())
                <p class="metrics-unanswered">Prometheus did not answer.</p>
            @elseif(page.rows().isEmpty())
                <p><em>Nothing in the last ${page.query().window().key()}.</em></p>
            @else
                <div class="metrics-table">
                    <table class="metrics-grid metrics-series">
                        <thead>
                        <tr>
                            <th>count</th>
                            @for(var tag : page.columns())
                                <th class="tag-${tag}">${tag}</th>
                            @endfor
                        </tr>
                        </thead>
                        <tbody>
                        @for(var row : page.rows())
                            <tr>
                                <td>${row.get(0)}</td>
                                @for(int i = 1; i < row.size(); i++)
                                    <td class="tag-${page.columns().get(i - 1)}">@if(!row.get(i).isEmpty())@for(String part : row.get(i).split("(?<=\\.)"))${part}<wbr>@endfor@endif</td>
                                @endfor
                            </tr>
                        @endfor
                        </tbody>
                    </table>
                </div>
            @endif
        </section>

        <section class="metrics-section">
            <h2>Health now</h2>
            @if(!page.healthAnswered())
                <p class="metrics-unanswered">Prometheus did not answer.</p>
            @else
                <ul class="metrics-gauges">
                    @for(var gauge : page.gauges())
                        <li>
                            <span class="metrics-gauge-label">${gauge.label()}</span>
                            <svg viewBox="0 0 100 10" preserveAspectRatio="none" role="img"
                                 aria-label="${gauge.label()}: ${gauge.display()}">
                                <rect class="metrics-gauge-track" x="0" y="0" width="100" height="10"></rect>
                                <rect class="metrics-gauge-fill" x="0" y="0" width="${gauge.percent()}" height="10"></rect>
                            </svg>
                            <span>${gauge.display()}</span>
                        </li>
                    @endfor
                </ul>
            @endif
        </section>

        <section class="metrics-section">
            <h2>Caches</h2>
            @if(!page.cachesAnswered())
                <p class="metrics-unanswered">Prometheus did not answer.</p>
            @elseif(page.caches().isEmpty())
                <p><em>No caches reported.</em></p>
            @else
                <div class="metrics-table">
                    <table class="metrics-grid metrics-caches">
                        <thead>
                        <tr>
                            <th>Cache</th>
                            <th>Type</th>
                            <th>Entries</th>
                            <th>Age</th>
                            <th>Failed builds</th>
                        </tr>
                        </thead>
                        <tbody>
                        @for(var cache : page.caches())
                            <tr class="${(cache.failedBuilds() != null && cache.failedBuilds() > 0) || ("snapshot".equals(cache.type()) && cache.ageSeconds() == null) ? "metrics-cache-failing" : null}">
                                <td>${cache.cache()}</td>
                                <td>${cache.type()}</td>
                                <td>${Math.round(cache.entries())}</td>
                                <td>${cache.ageSeconds() == null ? "—" : String.valueOf(Math.round(cache.ageSeconds()))}</td>
                                <td>${cache.failedBuilds() == null ? "—" : String.valueOf(Math.round(cache.failedBuilds()))}</td>
                            </tr>
                        @endfor
                        </tbody>
                    </table>
                </div>
            @endif
        </section>
    </section>
`)
