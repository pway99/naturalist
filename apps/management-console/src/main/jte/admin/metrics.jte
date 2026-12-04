@import com.naturalist.console.admin.AdminMetricsController.MetricsPage

@param MetricsPage page

@template.layout.page(title = "Metrics", content = @`
    @template.admin.nav(current = "metrics")
    <section class="admin-metrics">
        <h1>Metrics</h1>
        <p>Where errors are occurring, from the running Prometheus. Pick what to count and a tag
            to group by; click a bar to filter on its value.</p>

        <nav class="admin-metrics-choices" aria-label="Source">
            @for(var link : page.sources())
                <a href="${link.href()}" aria-current="${link.current() ? "page" : null}">${link.label()}</a>
            @endfor
            <span class="admin-metrics-gap"></span>
            @for(var link : page.windows())
                <a href="${link.href()}" aria-current="${link.current() ? "page" : null}">${link.label()}</a>
            @endfor
        </nav>

        <nav class="admin-metrics-choices" aria-label="Group by">
            <span>Group by</span>
            @for(var link : page.groupBys())
                <a href="${link.href()}" aria-current="${link.current() ? "page" : null}">${link.label()}</a>
            @endfor
        </nav>

        @if(!page.chips().isEmpty())
            <ul class="admin-metrics-chips" aria-label="Filters">
                @for(var chip : page.chips())
                    <li><span>${chip.tag()}: ${chip.value()}</span>
                        <a href="${chip.removeHref()}" aria-label="Remove ${chip.tag()} filter">&times;</a></li>
                @endfor
            </ul>
        @endif
        @if(page.carry().isPresent())
            <p class="admin-metrics-carry"><a href="${page.carry().get().href()}">${page.carry().get().label()}</a></p>
        @endif

        @for(var message : page.messages())
            <p class="admin-metrics-message">${message}</p>
        @endfor

        <section class="admin-metrics-section">
            <h2>${page.query().source().key()} by ${page.query().by()}, last ${page.query().window().key()}</h2>
            @template.admin.metricsRanked(page = page)
        </section>

        <section class="admin-metrics-section">
            <h2>Over time</h2>
            @template.admin.metricsTimeline(page = page)
        </section>

        <section class="admin-metrics-section">
            <h2>Series</h2>
            @if(!page.seriesAnswered())
                <p class="admin-metrics-unanswered">Prometheus did not answer.</p>
            @elseif(page.rows().isEmpty())
                <p><em>Nothing in the last ${page.query().window().key()}.</em></p>
            @else
                <div class="admin-metrics-table">
                    <table>
                        <thead>
                        <tr>
                            @for(var tag : page.query().source().tags())
                                <th>${tag}</th>
                            @endfor
                            <th>count</th>
                        </tr>
                        </thead>
                        <tbody>
                        @for(var row : page.rows())
                            <tr>
                                @for(var cell : row)
                                    <td><code>${cell}</code></td>
                                @endfor
                            </tr>
                        @endfor
                        </tbody>
                    </table>
                </div>
            @endif
        </section>

        <section class="admin-metrics-section">
            <h2>Health now</h2>
            @if(!page.health().isAnswered())
                <p class="admin-metrics-unanswered">Prometheus did not answer.</p>
            @else
                <ul class="admin-metrics-gauges">
                    @for(var gauge : page.health().rows())
                        <li>
                            <span class="admin-metrics-gauge-label">${gauge.label()}</span>
                            <svg viewBox="0 0 100 10" preserveAspectRatio="none" role="img"
                                 aria-label="${gauge.label()}: ${gauge.display()}">
                                <rect class="admin-metrics-gauge-track" x="0" y="0" width="100" height="10"></rect>
                                <rect class="admin-metrics-gauge-fill" x="0" y="0" width="${gauge.percent()}" height="10"></rect>
                            </svg>
                            <span>${gauge.display()}</span>
                        </li>
                    @endfor
                </ul>
            @endif
        </section>
    </section>
`)
