@import com.naturalist.console.graph.GraphView
@param GraphView graphView
@param String id
<%-- One end of a link in the home page's link list: the focus in bold, a focusable entry, catalogued or not, as a
     link that re-centres the graph (with or without JavaScript), anything else as plain text. relationship-graph.js
     renders the same markup when the graph moves. --%>
!{GraphView.Node node = graphView.node(id);}
@if(node == null)
    <span>${id}</span>
@elseif(id.equals(graphView.focus()))
    <b>${node.label().value()}</b>
@elseif(node.focusable())
    <a href="/?focus=${id}" data-focus="${id}" class="${node.known() ? null : "graph-end-unknown"}">${node.label().value()}</a>
@else
    <span class="${node.known() ? "graph-end-rank" : "graph-end-unknown"}">${node.label().value()}</span>
@endif
