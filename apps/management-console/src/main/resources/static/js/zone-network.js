/*
 * A zone's plant–visitor network (/journal/zones/{zone}/network): plants in the left column, visitors in the right,
 * a line for each pair the naturalist has seen together there, wider for more sightings. The catalogue's lines are
 * grey (dotted when inherited from a genus or family) and its neighbours not seen here yet are dashed; one toggle
 * hides that layer (a pressed button: its label stays the same). Clicking a line loads the pair's why panel with
 * htmx; clicking a circle the home graph can centre on opens it there, scoped to this zone.
 *
 * The server lays the board out and lists the same pairs as text, so with no script (or no Cytoscape) the page
 * still reads. This script only draws.
 */
(function () {
    'use strict';

    var PLANT_X = 120;
    var VISITOR_X = 560;
    var TOP = 40;
    var ROW = 56;
    var SEEN = '#1f8a83';
    var CATALOGUE = '#9a968c';
    var SIDE_COLOUR = {'PLANT': '#4f8a3c', 'VISITOR': '#c9822b'};

    var dataEl = document.getElementById('zone-network-data');
    var container = document.getElementById('zone-network');
    if (!dataEl || !container || typeof window.cytoscape !== 'function') return;

    var network;
    try {
        network = JSON.parse(dataEl.textContent);
    } catch (e) {
        return;
    }

    // ---- layout: two columns, the server's order top to bottom ----------------------------------------

    var rows = {'PLANT': 0, 'VISITOR': 0};
    var positions = {};
    network.nodes.forEach(function (n) {
        var row = rows[n.side]++;
        positions[n.id] = {x: n.side === 'PLANT' ? PLANT_X : VISITOR_X, y: TOP + ROW * row};
    });
    var tallest = Math.max(rows.PLANT, rows.VISITOR, 1);
    container.style.height = Math.max(240, TOP * 2 + ROW * (tallest - 1) + 40) + 'px';

    // ---- drawing -----------------------------------------------------------------------------------

    var elements = [];
    network.nodes.forEach(function (n) {
        elements.push({
            group: 'nodes', position: positions[n.id],
            data: {id: n.id, label: n.label, side: n.side, known: n.known, seenHere: n.seenHere,
                focusable: n.focusable}
        });
    });
    network.lines.forEach(function (l, i) {
        elements.push({
            group: 'edges',
            data: {
                id: 'line-' + i, source: l.from, target: l.to, source_: l.source, width: l.width,
                href: l.href, arc: l.arc
            },
            classes: (l.source === 'SEEN' ? 'seen' : 'catalogue') + (l.source === 'INHERITED' ? ' inherited' : '') +
                (l.arc ? ' arc' : '')
        });
    });

    var cy = window.cytoscape({
        container: container,
        elements: elements,
        layout: {name: 'preset', fit: true, padding: 30},
        wheelSensitivity: 0.2,
        minZoom: 0.4,
        maxZoom: 2.5,
        style: [
            {
                selector: 'node', style: {
                    'background-color': function (n) { return SIDE_COLOUR[n.data('side')] || '#8b7d6b'; },
                    'label': 'data(label)', 'font-size': 12, 'color': '#3a2a18', 'width': 26, 'height': 26,
                    'border-width': 3, 'border-color': '#fff', 'text-valign': 'center'
                }
            },
            {selector: 'node[side = "PLANT"]', style: {'text-halign': 'left', 'text-margin-x': -8}},
            {selector: 'node[side = "VISITOR"]', style: {'text-halign': 'right', 'text-margin-x': 8}},
            // not seen here yet, or not catalogued: dashed and pale
            {
                selector: 'node[!seenHere], node[!known]', style: {
                    'background-color': '#fff', 'border-style': 'dashed', 'border-color': '#999',
                    'border-width': 2, 'color': '#777'
                }
            },
            {selector: 'edge', style: {'curve-style': 'straight', 'line-color': CATALOGUE, 'width': 'data(width)'}},
            {selector: 'edge.seen', style: {'line-color': SEEN, 'line-style': 'solid'}},
            {selector: 'edge.catalogue', style: {'line-color': CATALOGUE, 'line-style': 'solid', 'opacity': 0.8}},
            {selector: 'edge.inherited', style: {'line-style': 'dotted'}},
            // two plants, or two visitors: an arc bowing out beside the column
            {
                selector: 'edge.arc', style: {
                    'curve-style': 'unbundled-bezier', 'control-point-distances': 60,
                    'control-point-weights': 0.5
                }
            },
            {selector: '.hidden-layer', style: {'display': 'none'}},
            {selector: ':selected', style: {'overlay-color': '#3a2a18', 'overlay-opacity': 0.12, 'overlay-padding': 6}}
        ]
    });

    // A visitor arc bows to the right and a plant arc to the left, away from the lines between the columns.
    cy.edges('.arc').forEach(function (edge) {
        var visitor = edge.source().data('side') === 'VISITOR';
        var downward = edge.source().position('y') < edge.target().position('y');
        edge.style('control-point-distances', (visitor === downward ? -1 : 1) * 60);
    });

    // ---- the catalogue toggle ----------------------------------------------------------------------

    var controls = document.querySelector('.zone-network-controls');
    var toggle = document.getElementById('zone-network-catalogue');
    if (controls && toggle) {
        controls.hidden = false;
        toggle.addEventListener('click', function () {
            var showing = toggle.getAttribute('aria-pressed') === 'true';
            cy.batch(function () {
                cy.edges('.catalogue').toggleClass('hidden-layer', showing);
                cy.nodes('[!seenHere]').toggleClass('hidden-layer', showing);
            });
            toggle.setAttribute('aria-pressed', String(!showing));
        });
    }

    // ---- clicks ------------------------------------------------------------------------------------

    cy.on('tap', 'edge', function (ev) {
        var href = ev.target.data('href');
        if (!href) return;
        if (window.htmx) {
            window.htmx.ajax('GET', href, {target: '#zone-network-panel', swap: 'innerHTML'});
        } else {
            window.location.href = href;
        }
    });
    // only an entry the home graph can centre on links there; the others are listed with their summaries below
    cy.on('tap', 'node[?focusable]', function (ev) {
        window.location.href = '/?focus=' + ev.target.id().split('/').map(encodeURIComponent).join('/') +
            '&zone=' + encodeURIComponent(network.zone);
    });
})();
