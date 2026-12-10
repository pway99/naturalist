@import com.naturalist.ddd.NamedValues
@import com.naturalist.library.TreeOfLifeQuery.CladeTreeNode
@import com.naturalist.library.clade.CladeUrls
@param CladeTreeNode node
@param boolean linked = true

<li>
    @if(linked)
        <a href="${CladeUrls.of(NamedValues.value(node.name()))}">${node.displayName()}</a>
    @else
        <span class="clade-tree-root">${node.displayName()}</span>
    @endif
    @if(!node.children().isEmpty())
        <ul>
            @for(var child : node.children())
                @template.clades.node(node = child)
            @endfor
        </ul>
    @endif
</li>
