@import com.naturalist.ddd.NamedValues
@import com.naturalist.library.TreeOfLifeQuery.CladeTreeNode
@import com.naturalist.library.clade.CladeUrls
@param CladeTreeNode node

<li>
    <a href="${CladeUrls.of(NamedValues.value(node.name()))}">${node.displayName()}</a>
    @if(!node.children().isEmpty())
        <ul>
            @for(var child : node.children())
                @template.clades.node(node = child)
            @endfor
        </ul>
    @endif
</li>
