@import com.naturalist.console.graph.GraphView
@param GraphView graphView
@param String id
<%-- One end of a link in the home page's link list: the focus in bold, a focusable entry as a link that
     re-centres the graph (with or without JavaScript), anything else as plain text. relationship-graph.js
     renders the same markup when the graph moves. --%>
!{GraphView.Node node = graphView.node(id);}
@if(node == null)
    <span>${id}</span>
@elseif(id.equals(graphView.focus()))
    <b>${node.label()}</b>
@elseif(node.known() && node.focusable())
    <a href="/?focus=${id}" data-focus="${id}">${node.label()}</a>
@else
    <span class="${node.known() ? "graph-end-rank" : "graph-end-unknown"}">${node.label()}</span>
@endif
