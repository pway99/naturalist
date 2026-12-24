@import com.naturalist.console.metrics.MetricsController.MetricsPage

@param MetricsPage page

@if(!page.timelineAnswered())
    <p class="metrics-unanswered">Prometheus did not answer.</p>
@elseif(page.timeline().legend().isEmpty())
    <p><em>Nothing in the last ${page.criteria().window().key()}.</em></p>
@else
    <svg class="metrics-timeline" viewBox="0 0 ${page.timeline().width()} ${page.timeline().height() + 32}"
         role="img" aria-label="${page.criteria().source().key()} by ${page.criteria().by()} over time">
        @for(int i = 0; i < page.timeline().columns().size(); i++)
            @for(var segment : page.timeline().columns().get(i).segments())
                <rect class="series-${segment.series()}" x="${page.timeline().columns().get(i).x() + 2}" y="${segment.y()}"
                      width="${page.timeline().columnWidth() - 4}" height="${segment.height()}">
                    <title>${page.timeline().legend().get(segment.series())}, ${page.times().get(i)}: ${segment.count()}</title>
                </rect>
            @endfor
            @if(i % 4 == 0)
                <text x="${page.timeline().columns().get(i).x() + 2}" y="${page.timeline().height() + 26}">${page.times().get(i)}</text>
            @endif
        @endfor
        <line x1="0" y1="${page.timeline().height()}" x2="${page.timeline().width()}" y2="${page.timeline().height()}"></line>
    </svg>
    <div class="metrics-table">
        <table class="metrics-grid metrics-summary">
            <thead>
            <tr>
                <th scope="col">${page.criteria().by()}</th>
                <th scope="col">Total</th>
                <th scope="col">Peak</th>
                <th scope="col">Peak at</th>
                <th scope="col">Latest</th>
            </tr>
            </thead>
            <tbody>
            @for(var row : page.timeline().summaries())
                <tr>
                    <td><span class="metrics-swatch series-${row.series()}"></span> ${row.value()}</td>
                    <td>${row.total()}</td>
                    <td>${row.peak()}</td>
                    <td>${page.times().get(row.peakBucket())}</td>
                    <td>${row.latest()}</td>
                </tr>
            @endfor
            </tbody>
        </table>
    </div>
@endif
