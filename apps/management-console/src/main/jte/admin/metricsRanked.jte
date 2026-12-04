@import com.naturalist.console.admin.AdminMetricsController.MetricsPage
@import com.naturalist.console.metrics.RankedBars

@param MetricsPage page

@if(!page.rankingAnswered())
    <p class="admin-metrics-unanswered">Prometheus did not answer.</p>
@elseif(page.bars().isEmpty())
    <p><em>Nothing in the last ${page.query().window().key()}.</em></p>
@else
    <svg class="admin-metrics-ranked" viewBox="0 0 ${page.ranked().width()} ${page.ranked().height()}"
         role="img" aria-label="${page.query().source().key()} by ${page.query().by()}">
        @for(var linked : page.bars())
            <a href="${linked.href()}">
                <title>${linked.bar().label()}: ${linked.bar().count()}</title>
                <text x="${RankedBars.LABEL_GUTTER - 8}" y="${linked.bar().y() + 15}" text-anchor="end">${linked.bar().label()}</text>
                <rect x="${RankedBars.LABEL_GUTTER}" y="${linked.bar().y() + 3}"
                      width="${Math.max(linked.bar().length(), 1)}" height="${RankedBars.ROW - 6}"></rect>
                <text class="admin-metrics-count" x="${RankedBars.LABEL_GUTTER + linked.bar().length() + 6}"
                      y="${linked.bar().y() + 15}">${linked.bar().count()}</text>
            </a>
        @endfor
    </svg>
@endif
