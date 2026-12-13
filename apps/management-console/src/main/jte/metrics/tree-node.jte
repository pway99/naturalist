@import com.naturalist.console.metrics.SeriesTree

@param SeriesTree.Node node
@param boolean open

@if(node.children().isEmpty() && node.series().size() == 1)
<li class="metrics-tree-series metrics-tree-leaf">
    <span class="metrics-tree-label">@for(String part : node.label().split("(?<=[./])"))${part}<wbr>@endfor</span>
    <span class="metrics-tree-tags">@for(var tag : node.series().get(0).tags())<span>${tag.name()}: ${tag.value()}</span> @endfor</span>
    <span class="metrics-tree-count">${node.series().get(0).count()}</span>
</li>
@else
<li>
    <details open="${open}">
        <summary><span class="metrics-tree-label">@for(String part : node.label().split("(?<=[./])"))${part}<wbr>@endfor</span>
            <span class="metrics-tree-count">${node.total()}</span></summary>
        @if(!node.series().isEmpty() || !node.children().isEmpty())
            <ul>
                @for(var s : node.series())
                    <li class="metrics-tree-series">
                        <span class="metrics-tree-tags">@for(var tag : s.tags())<span>${tag.name()}: ${tag.value()}</span> @endfor</span>
                        <span class="metrics-tree-count">${s.count()}</span>
                    </li>
                @endfor
                @for(var child : node.children())
                    @template.metrics.tree-node(node = child, open = false)
                @endfor
            </ul>
        @endif
    </details>
</li>
@endif
