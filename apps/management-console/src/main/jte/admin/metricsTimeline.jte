@import com.naturalist.console.admin.AdminMetricsController.MetricsPage

@param MetricsPage page

@if(!page.timelineAnswered())
    <p class="admin-metrics-unanswered">Prometheus did not answer.</p>
@elseif(page.timeline().legend().isEmpty())
    <p><em>Nothing in the last ${page.query().window().key()}.</em></p>
@else
    <svg class="admin-metrics-timeline" viewBox="0 0 ${page.timeline().width()} ${page.timeline().height() + 18}"
         role="img" aria-label="${page.query().source().key()} by ${page.query().by()} over time">
        @for(int i = 0; i < page.timeline().columns().size(); i++)
            @for(var segment : page.timeline().columns().get(i).segments())
                <rect class="series-${segment.series()}" x="${page.timeline().columns().get(i).x() + 2}" y="${segment.y()}"
                      width="${page.timeline().columnWidth() - 4}" height="${segment.height()}">
                    <title>${page.timeline().legend().get(segment.series())}, ${page.times().get(i)}: ${segment.count()}</title>
                </rect>
            @endfor
            @if(i % 4 == 0)
                <text x="${page.timeline().columns().get(i).x() + 2}" y="${page.timeline().height() + 14}">${page.times().get(i)}</text>
            @endif
        @endfor
        <line x1="0" y1="${page.timeline().height()}" x2="${page.timeline().width()}" y2="${page.timeline().height()}"></line>
    </svg>
    <ul class="admin-metrics-legend">
        @for(int i = 0; i < page.timeline().legend().size(); i++)
            <li><span class="admin-metrics-swatch series-${i}"></span>${page.timeline().legend().get(i)}</li>
        @endfor
    </ul>
@endif
