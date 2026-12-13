/*
 * The home page's relationship graph: the entry in focus in the centre, everything one link away on a
 * ring around it, grouped by kind. Clicking a circle re-centres on it (fetching GET /graph) and records
 * the move in the address bar, so Back returns; clicking a line shows why the two are linked. The
 * reading depth (Wonder .. Science) is remembered in localStorage.
 *
 * The page renders the first graph's data, its link list and its side panel on the server, so with no
 * script (or no Cytoscape) the link list and the panel still read. This script redraws both on every move.
 */
(function () {
    'use strict';

    var DEPTHS = ['preschool', 'elementary', 'secondary', 'university'];
    var DEPTH_KEY = 'naturalist.depth';
    var KIND = {
        'insect': {color: '#c9822b', name: 'Insect'},
        'plant': {color: '#4f8a3c', name: 'Plant'},
        'compound': {color: '#7b5ea7', name: 'Compound'},
        'garden-program': {color: '#5b6b7a', name: 'Garden program'}
    };
    var OTHER = {color: '#8b7d6b', name: 'Entry'};
    // Like sits with like around the ring, in this order.
    var RING_ORDER = ['plant', 'compound', 'garden-program', 'insect'];
    var LABEL_HALF_WIDTH = 60;  // half of the node label's text-max-width (110), plus a little air
    var LABEL_HEIGHT = 44;      // a node, its margin and two wrapped lines of label
    var FIT_PADDING = 12;

    var dataEl = document.getElementById('graph-data');
    var container = document.getElementById('graph');
    if (!dataEl || !container || typeof window.cytoscape !== 'function') return;

    var graph;
    try {
        graph = JSON.parse(dataEl.textContent);
    } catch (e) {
        return;
    }

    var cache = {};
    cache[graph.focus] = graph;
    var state = {depth: storedDepth(), selected: null};

    var switchEl = document.getElementById('depth-switch');
    var panel = document.getElementById('graph-panel');
    var list = document.getElementById('graph-links');

    function kindOf(node) {
        return KIND[node.kind] || OTHER;
    }

    function esc(text) {
        return String(text == null ? '' : text)
            .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
    }

    function focusHref(id) {
        return '/?focus=' + id.split('/').map(encodeURIComponent).join('/');
    }

    function nodeById(id) {
        for (var i = 0; i < graph.nodes.length; i++) {
            if (graph.nodes[i].id === id) return graph.nodes[i];
        }
        return null;
    }

    function storedDepth() {
        try {
            var stored = window.localStorage.getItem(DEPTH_KEY);
            if (DEPTHS.indexOf(stored) >= 0) return stored;
        } catch (e) { /* storage refused: the default depth still reads */ }
        return 'elementary';
    }

    // ---- depth switch ------------------------------------------------------------------------------

    function markDepth() {
        var buttons = switchEl.querySelectorAll('button[data-depth]');
        for (var i = 0; i < buttons.length; i++) {
            buttons[i].setAttribute('aria-pressed', String(buttons[i].dataset.depth === state.depth));
        }
    }

    if (switchEl) {
        switchEl.hidden = false;
        markDepth();
        switchEl.addEventListener('click', function (ev) {
            var button = ev.target.closest('button[data-depth]');
            if (!button) return;
            state.depth = button.dataset.depth;
            try {
                window.localStorage.setItem(DEPTH_KEY, state.depth);
            } catch (e) { /* storage refused: the choice lasts until the page reloads */ }
            markDepth();
            renderPanel();
        });
    }

    // ---- side panel --------------------------------------------------------------------------------

    function text(description) {
        if (!description) return '<p class="graph-gap">Not written yet at any depth.</p>';
        var words = description[state.depth];
        if (!words) return '<p class="graph-gap">Not written yet at this depth.</p>';
        return '<p>' + esc(words) + '</p>';
    }

    function renderPanel() {
        var s = state.selected;
        if (!s) {
            panel.innerHTML = '<p class="graph-hint">Click a circle to move there, or a line to read why.</p>';
            return;
        }
        if (s.type === 'node') {
            var n = s.item;
            var kind = kindOf(n);
            var html = '<div class="graph-kind" style="color:' + kind.color + '">' + esc(kind.name) + '</div>' +
                '<h2>' + esc(n.label) + '</h2>' +
                (n.scientificName ? '<div class="graph-latin">' + esc(n.scientificName) + '</div>' : '');
            if (!n.known) {
                html += '<p class="graph-gap">Named in the catalog, but not catalogued yet.</p>';
            } else {
                html += text(n.description);
                if (!n.focusable && n.id !== graph.focus) {
                    html += '<p class="graph-gap">A whole genus or family: its links pass down to each species.</p>';
                }
            }
            if (n.url) html += '<a href="' + esc(n.url) + '">Open the full page →</a>';
            panel.innerHTML = html;
        } else {
            var e = s.item;
            var a = nodeById(e.from), b = nodeById(e.to);
            panel.innerHTML = '<div class="graph-kind">Why they are linked</div>' +
                '<h2>' + esc(a ? a.label : e.from) + ' <span class="graph-rel">' + esc(e.label) + '</span> ' +
                esc(b ? b.label : e.to) + '</h2>' +
                (e.inherited ? '<p class="graph-gap">Inherited from ' + esc(e.inherited) + '.</p>' : '') +
                text(e.why);
        }
    }

    function select(type, item) {
        state.selected = {type: type, item: item};
        renderPanel();
    }

    // ---- link list (the text twin of the drawing) --------------------------------------------------

    function end(id) {
        var n = nodeById(id);
        if (!n) return '<span>' + esc(id) + '</span>';
        if (id === graph.focus) return '<b>' + esc(n.label) + '</b>';
        if (n.known && n.focusable) {
            return '<a href="' + esc(focusHref(id)) + '" data-focus="' + esc(id) + '">' + esc(n.label) + '</a>';
        }
        return '<span class="' + (n.known ? 'graph-end-rank' : 'graph-end-unknown') + '">' + esc(n.label) + '</span>';
    }

    function renderList() {
        list.innerHTML = graph.links.map(function (e) {
            return '<li>' + end(e.from) + ' <span class="graph-rel">' + esc(e.label) + '</span> ' + end(e.to) + '</li>';
        }).join('');
    }

    list.addEventListener('click', function (ev) {
        var link = ev.target.closest('a[data-focus]');
        if (!link || ev.metaKey || ev.ctrlKey || ev.shiftKey || ev.button !== 0) return;
        ev.preventDefault();
        moveTo(link.dataset.focus, true);
    });

    // ---- drawing -----------------------------------------------------------------------------------

    var cy = window.cytoscape({
        container: container,
        wheelSensitivity: 0.2,
        minZoom: 0.4,
        maxZoom: 2.5,
        style: [
            {
                selector: 'node', style: {
                    'background-color': function (n) { return kindOf(n.data()).color; },
                    'label': 'data(label)', 'text-wrap': 'wrap', 'text-max-width': 110,
                    'font-size': 12, 'text-valign': 'bottom', 'text-margin-y': 6, 'color': '#3a2a18',
                    'width': 34, 'height': 34, 'border-width': 3, 'border-color': '#fff'
                }
            },
            // a genus or family: known, but the graph never centres on it
            {selector: 'node[?known][!focusable]', style: {'shape': 'round-rectangle', 'width': 40, 'height': 28}},
            {selector: 'node[?focus]', style: {'width': 64, 'height': 64, 'font-size': 15, 'font-weight': 'bold'}},
            {
                selector: 'node[!known]', style: {
                    'background-color': '#fff', 'border-style': 'dashed', 'border-color': '#999',
                    'border-width': 2, 'color': '#777'
                }
            },
            {
                selector: 'edge', style: {
                    'curve-style': 'bezier', 'width': 2, 'line-color': '#b9b4a5', 'target-arrow-color': '#b9b4a5',
                    'target-arrow-shape': 'triangle', 'label': 'data(label)', 'font-size': 10, 'color': '#6b6b6b',
                    'text-background-color': '#fff', 'text-background-opacity': 1, 'text-background-padding': 2,
                    'text-rotation': 'autorotate'
                }
            },
            {selector: ':selected', style: {'overlay-color': '#3a2a18', 'overlay-opacity': 0.12, 'overlay-padding': 6}}
        ]
    });

    function edgeId(e) {
        return e.from + '|' + e.label + '|' + e.to;
    }

    function draw() {
        var focus = graph.focus;
        var keep = {};
        graph.nodes.forEach(function (n) { keep[n.id] = true; });
        graph.links.forEach(function (e) { keep[edgeId(e)] = true; });
        cy.batch(function () {
            cy.elements().filter(function (el) { return !keep[el.id()]; }).remove();
            graph.nodes.forEach(function (n) {
                if (cy.getElementById(n.id).empty()) {
                    cy.add({
                        group: 'nodes', position: {x: 0, y: 0},
                        data: {
                            id: n.id, label: n.label, kind: n.kind, known: n.known, focusable: n.focusable
                        }
                    });
                }
                cy.getElementById(n.id).data('focus', n.id === focus);
            });
            graph.links.forEach(function (e) {
                var id = edgeId(e);
                if (cy.getElementById(id).empty()) {
                    cy.add({group: 'edges', data: {id: id, source: e.from, target: e.to, label: e.label}});
                }
            });
        });
        place(true);
    }

    // The focus in the centre, its neighbours evenly on one ring, grouped by kind.
    function place(animate) {
        var focus = graph.focus;
        var w = cy.width(), h = cy.height();
        // Leave room for a label beside each ring node (half its widest wrap) and one under it,
        // so a narrow canvas pulls the ring in instead of pushing labels out of the frame.
        var ring = Math.max(40, Math.min(w / 2 - LABEL_HALF_WIDTH, h / 2 - LABEL_HEIGHT, Math.min(w, h) * 0.36));
        var others = graph.nodes.filter(function (n) { return n.id !== focus; }).sort(function (a, b) {
            return rank(a.kind) - rank(b.kind) || Number(b.known) - Number(a.known) || a.label.localeCompare(b.label);
        });
        var at = {};
        at[focus] = {x: w / 2, y: h / 2};
        others.forEach(function (n, i) {
            var angle = -Math.PI / 2 + (2 * Math.PI * i) / others.length;
            at[n.id] = {x: w / 2 + ring * Math.cos(angle), y: h / 2 + ring * Math.sin(angle)};
        });
        cy.zoom(1);
        cy.pan({x: 0, y: 0});
        cy.layout({
            name: 'preset', positions: function (n) { return at[n.id()]; },
            animate: animate, animationDuration: 500, fit: false,
            stop: keepInside
        }).run();
    }

    // Whatever still overflows (a very small canvas, an unusually long name) is zoomed out to fit;
    // a graph that already fits is never zoomed in.
    // Decided afresh each time the layout settles, so a zoom-out made while the canvas was still
    // finding its size is undone once the graph fits.
    function keepInside() {
        var w = cy.width(), h = cy.height();
        if (w === 0 || h === 0) {
            return;
        }
        var box = cy.elements().boundingBox({includeLabels: true});
        if (box.x1 >= 0 && box.y1 >= 0 && box.x2 <= w && box.y2 <= h) {
            cy.zoom(1);
            cy.pan({x: 0, y: 0});
        } else {
            cy.fit(cy.elements(), FIT_PADDING);
        }
    }

    function rank(kind) {
        var i = RING_ORDER.indexOf(kind);
        return i < 0 ? RING_ORDER.length : i;
    }

    function show(next) {
        graph = next;
        draw();
        renderList();
        select('node', nodeById(graph.focus));
    }

    function load(id) {
        if (cache[id]) return Promise.resolve(cache[id]);
        return fetch('/graph?focus=' + encodeURIComponent(id), {headers: {'Accept': 'application/json'}})
            .then(function (response) {
                if (!response.ok) throw new Error('graph ' + response.status);
                return response.json();
            })
            .then(function (body) {
                cache[id] = body;
                return body;
            });
    }

    function moveTo(id, remember) {
        if (id === graph.focus) {
            select('node', nodeById(id));
            return;
        }
        load(id).then(function (next) {
            show(next);
            // the server's "that link names nothing" note spoke of the page's first graph, not this one
            var note = document.querySelector('.graph-note');
            if (note) note.remove();
            if (remember) history.pushState({focus: id}, '', focusHref(id));
        }, function () {
            // not focusable after all (or the network failed): stay put and just show it
            var n = nodeById(id);
            if (n) select('node', n);
        });
    }

    // A rotated phone or a resized window: lay the ring out again for the new size.
    var resizing = null;
    cy.on('resize', function () {
        clearTimeout(resizing);
        resizing = setTimeout(function () { place(false); }, 150);
    });

    cy.on('tap', 'node', function (ev) {
        var n = nodeById(ev.target.id());
        if (!n) return;
        if (n.known && n.focusable) moveTo(n.id, true);
        else select('node', n);
    });
    cy.on('tap', 'edge', function (ev) {
        var id = ev.target.id();
        for (var i = 0; i < graph.links.length; i++) {
            if (edgeId(graph.links[i]) === id) {
                select('edge', graph.links[i]);
                return;
            }
        }
    });

    var start = graph.focus;
    history.replaceState({focus: start}, '', location.href);
    window.addEventListener('popstate', function (ev) {
        var id = ev.state && ev.state.focus ? ev.state.focus : start;
        moveTo(id, false);
    });

    show(graph);
})();
