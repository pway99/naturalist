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
        'product': {color: '#a8475a', name: 'Product'},
        'garden-program': {color: '#5b6b7a', name: 'Garden program'}
    };
    var OTHER = {color: '#8b7d6b', name: 'Entry'};
    // The zone overlay: the viewer's own sightings in one zone, drawn in the teal of the zone network page.
    var SEEN = '#1f8a83';
    // Like sits with like around the ring, in this order.
    var RING_ORDER = ['plant', 'compound', 'product', 'garden-program', 'insect'];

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
    // Set only when the page was scoped to one of the viewer's zones; without it nothing below changes.
    var zoneId = container.dataset.zone || null;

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

    /** A new journal sighting that names what the naturalist set out to find; the hint is never a participant. */
    function sightingHref(label) {
        return '/journal/sightings/new?lookingFor=' + encodeURIComponent(label).replace(/%20/g, '+');
    }

    function focusHref(id, scoped) {
        var href = '/?focus=' + id.split('/').map(encodeURIComponent).join('/');
        return scoped && zoneId ? href + '&zone=' + encodeURIComponent(zoneId) : href;
    }

    // A line's width grows with the sightings of its pair: min(2 + 2 x (sightings - 1), 8) px.
    function seenWidth(count) {
        return Math.min(2 + 2 * (count - 1), 8);
    }

    function seenNote(count) {
        if (!(count > 0)) return '';
        return '<p class="graph-seen">Seen here ' + count + (count === 1 ? ' time' : ' times') + '.</p>';
    }

    // The chip names the zone; its link leaves the zone and keeps the focus.
    function renderChip() {
        var chip = document.querySelector('.graph-zone');
        if (!chip || !zoneId || !graph.zone) return;
        chip.innerHTML = 'Your sightings in <strong>' + esc(graph.zone.name) + '</strong> ' +
            '<a href="' + esc(focusHref(graph.focus, false)) + '" data-clear-zone aria-label="Show all sightings, not only this zone">×</a>';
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

    function photo(node) {
        if (!node.photo) return '';
        return '<img class="graph-photo" src="/photos/' + encodeURIComponent(node.photo) + '/tile" alt="' + esc(node.label) + '">';
    }

    // A photo taken back since the graph was read answers 404: the panel then reads as if there were none.
    function dropMissingPhoto() {
        var img = panel.querySelector('.graph-photo');
        if (img) img.addEventListener('error', function () { img.remove(); });
    }

    // A compound's 3D model, drawn by molecule-viewer.js; the panel reads without it when that script is absent.
    var model = typeof window.moleculePanel === 'function'
        ? window.moleculePanel('/js/vendor/3dmol/3Dmol-min.js') : null;

    function isCompound(node) {
        return node.kind === 'compound' && node.known;
    }

    function drawModel(node) {
        var slot = panel.querySelector('.graph-model');
        if (!slot) return;
        // the id is <domain>/<slug>, and a compound's model sits beside its page
        model.show(slot, '/' + node.id.split('/').map(encodeURIComponent).join('/') + '/structure.sdf', node.label);
    }

    function renderPanel() {
        var s = state.selected;
        if (model) model.clear();
        if (!s) {
            panel.innerHTML = '<p class="graph-hint">Click a circle to move there, or a line to read why.</p>';
            return;
        }
        if (s.type === 'node') {
            var n = s.item;
            var kind = kindOf(n);
            var html = '<div class="graph-kind" style="color:' + kind.color + '">' + esc(kind.name) + '</div>' +
                '<h2>' + esc(n.label) + '</h2>' +
                (n.scientificName ? '<div class="graph-latin">' + esc(n.scientificName) + '</div>' : '') +
                photo(n) +
                (model && isCompound(n)
                    ? '<div class="graph-model"><p class="structure-hint">Drag to turn it</p></div>' : '');
            if (!n.known) {
                // not catalogued yet: an invitation to go and find it, and to catalogue it from a photo
                html += '<p class="graph-gap">Not catalogued yet. Can you find it?</p>' +
                    '<a href="' + esc(sightingHref(n.label)) + '">Record a sighting →</a>';
            } else {
                html += text(n.description);
                if (!n.focusable && n.id !== graph.focus) {
                    html += '<p class="graph-gap">A whole genus or family: its links pass down to each species.</p>';
                }
            }
            html += seenNote(n.seenHere);
            if (n.url) html += '<a href="' + esc(n.url) + '">Open the full page →</a>';
            panel.innerHTML = html;
            dropMissingPhoto();
            drawModel(n);
        } else {
            var e = s.item;
            var a = nodeById(e.from), b = nodeById(e.to);
            panel.innerHTML = '<div class="graph-kind">Why they are linked</div>' +
                '<h2>' + esc(a ? a.label : e.from) + ' <span class="graph-rel">' + esc(e.label) + '</span> ' +
                esc(b ? b.label : e.to) + '</h2>' +
                (e.inherited ? '<p class="graph-gap">Inherited from ' + esc(e.inherited) + '.</p>' : '') +
                seenNote(e.seen) + text(e.why);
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
        if (n.focusable) {
            return '<a href="' + esc(focusHref(id, true)) + '" data-focus="' + esc(id) + '"' +
                (n.known ? '' : ' class="graph-end-unknown"') + '>' + esc(n.label) + '</a>';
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
            // the zone overlay: a pair you saw is teal and as wide as its sightings; a stranger fades, not hides
            {
                selector: 'edge[seen > 0]', style: {
                    'line-color': SEEN, 'target-arrow-color': SEEN,
                    'width': function (e) { return seenWidth(e.data('seen')); }
                }
            },
            {selector: 'node[seenHere = 0]', style: {'opacity': 0.35}},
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
                // absent (no overlay) leaves the selectors above unmatched
                cy.getElementById(n.id).data('seenHere', n.seenHere);
            });
            graph.links.forEach(function (e) {
                var id = edgeId(e);
                if (cy.getElementById(id).empty()) {
                    cy.add({group: 'edges', data: {id: id, source: e.from, target: e.to, label: e.label}});
                }
                cy.getElementById(id).data('seen', e.seen);
            });
        });
        place(true);
    }

    // The focus in the centre, its neighbours evenly on one ring, grouped by kind.
    function place(animate) {
        var focus = graph.focus;
        var w = cy.width(), h = cy.height(), ring = Math.min(w, h) * 0.36;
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
            animate: animate, animationDuration: 500, fit: false
        }).run();
    }

    function rank(kind) {
        var i = RING_ORDER.indexOf(kind);
        return i < 0 ? RING_ORDER.length : i;
    }

    function show(next) {
        graph = next;
        draw();
        renderList();
        renderChip();
        select('node', nodeById(graph.focus));
    }

    function load(id) {
        if (cache[id]) return Promise.resolve(cache[id]);
        return fetch('/graph?focus=' + encodeURIComponent(id) + (zoneId ? '&zone=' + encodeURIComponent(zoneId) : ''), {headers: {'Accept': 'application/json'}})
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
            if (remember) history.pushState({focus: id}, '', focusHref(id, true));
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
        if (n.focusable) moveTo(n.id, true);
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
