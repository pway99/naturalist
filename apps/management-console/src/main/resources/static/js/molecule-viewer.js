/* 2D / 3D tabs on a compound's structure figure (figure[data-viewer-src]). The 2D drawing is the
   server's SVG. The 3D model is an MDL molfile with 3D coordinates built server-side by CDK, drawn with
   3Dmol.js (vendor/3dmol, BSD-3-Clause, WebGL). The page opens on the 3D model, which is the more
   interesting view, turning it slowly until the reader touches it; the 2D drawing is a tab away. The
   page as served shows the 2D drawing, so without JavaScript or WebGL the tabs stay hidden and the 2D
   drawing shows alone; if the 3D model then fails to load, the figure falls back to 2D and drops its 3D
   tab. On the catalog, a card's drawing turns into its 3D model while it is hovered or tapped. The
   relationship graph's side panel draws the selected compound's model through window.moleculePanel. */
(function () {
    // read now: document.currentScript is set only while this script runs
    var thisScript = document.currentScript;

    function reducedMotion() {
        return !!(window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches);
    }
    function webGlAvailable() {
        try {
            var canvas = document.createElement('canvas');
            return !!(canvas.getContext('webgl') || canvas.getContext('experimental-webgl'));
        } catch (e) {
            return false;
        }
    }

    function loadScript(src) {
        return new Promise(function (resolve, reject) {
            if (typeof $3Dmol !== 'undefined') return resolve();
            var script = document.createElement('script');
            script.src = src;
            script.onload = function () { resolve(); };
            script.onerror = function () { reject(new Error('could not load ' + src)); };
            document.head.appendChild(script);
        });
    }

    /* Turns the model slowly about its vertical axis until the reader first drags, scrolls or touches it,
       then leaves it where they put it. A reader who has asked for reduced motion gets a still model. */
    function spinUntilTouched(viewer, element) {
        if (reducedMotion()) return;
        viewer.spin('y', 0.5);
        function stop() {
            viewer.spin(false);
            ['pointerdown', 'wheel', 'touchstart', 'keydown'].forEach(function (type) {
                element.removeEventListener(type, stop);
            });
        }
        ['pointerdown', 'wheel', 'touchstart', 'keydown'].forEach(function (type) {
            element.addEventListener(type, stop, { passive: true });
        });
    }

    /* The molfile at url. A redirect is a refusal too: a sign-in page is not a molecule. */
    function fetchMolfile(url) {
        return fetch(url).then(function (response) {
            if (!response.ok || response.redirected) throw new Error('structure answered ' + response.status);
            return response.text();
        });
    }

    /* Puts one molecule in the viewer, in place of any other. */
    function drawIn(viewer, molfile) {
        viewer.resize();
        viewer.removeAllModels();
        viewer.addModel(molfile, 'sdf');
        viewer.setStyle({}, { stick: { radius: 0.14 }, sphere: { scale: 0.25 } });
        viewer.zoomTo();
        viewer.render();
    }

    function drawModel(element) {
        return fetchMolfile(element.getAttribute('data-structure-url'))
            .then(function (molfile) {
                element.textContent = '';
                element.classList.remove('is-loading');
                var viewer = $3Dmol.createViewer(element, { backgroundColor: 'white' });
                if (!viewer) throw new Error('3Dmol could not create a viewer');
                drawIn(viewer, molfile);
                spinUntilTouched(viewer, element);
            });
    }

    function setUp(figure) {
        var tablist = figure.querySelector('[role="tablist"]');
        if (!tablist || !webGlAvailable()) return;
        var tabs = Array.prototype.slice.call(tablist.querySelectorAll('[role="tab"]'));
        var tab3d = figure.querySelector('#structure-tab-3d');
        var viewerElement = figure.querySelector('[data-structure-url]');
        var modelDrawn = null;

        function select(tab) {
            tabs.forEach(function (t) {
                var selected = t === tab;
                t.setAttribute('aria-selected', selected ? 'true' : 'false');
                t.tabIndex = selected ? 0 : -1;
                document.getElementById(t.getAttribute('aria-controls')).hidden = !selected;
            });
            // the viewer sizes itself to its element, so it is created once the 3D panel is visible
            if (tab === tab3d && !modelDrawn) {
                modelDrawn = loadScript(figure.getAttribute('data-viewer-src'))
                    .then(function () { return drawModel(viewerElement); })
                    .catch(function (error) {
                        console.warn('3D structure not shown:', error);
                        select(tabs[0]);
                        tablist.hidden = true;
                    });
            }
        }

        tabs.forEach(function (tab, index) {
            tab.addEventListener('click', function () { select(tab); });
            tab.addEventListener('keydown', function (event) {
                var step = event.key === 'ArrowRight' ? 1 : event.key === 'ArrowLeft' ? -1 : 0;
                if (!step) return;
                event.preventDefault();
                var next = tabs[(index + step + tabs.length) % tabs.length];
                next.focus();
                select(next);
            });
        });
        tablist.hidden = false;
        viewerElement.classList.add('is-loading');
        viewerElement.textContent = 'Loading the 3D model…';
        select(tab3d);
    }


    /* The catalog's cards (a[data-structure-url] around a drawing): hovering one, or tapping it on a phone,
       lays its 3D model over the drawing; leaving it puts the drawing back. One viewer serves every card,
       moved from card to card, since a browser allows only a few WebGL viewers on a page. The first tap on a
       phone shows the model and a second follows the link. A card whose model cannot be drawn keeps its
       drawing. */
    function setUpCards(cards, librarySrc) {
        if (!cards.length || !webGlAvailable()) return;
        var holder = document.createElement('div');
        holder.className = 'compound-hover-viewer';
        holder.setAttribute('aria-hidden', 'true');
        var viewer = null;
        var molfiles = {};
        var current = null;

        function hide(card) {
            if (current !== card) return;
            current = null;
            holder.classList.remove('is-shown');
            if (viewer) viewer.spin(false);
        }

        function show(card) {
            if (current === card || card.hasAttribute('data-no-structure')) return;
            current = card;
            card.appendChild(holder);
            var url = card.getAttribute('data-structure-url');
            var molfile = molfiles[url] || fetchMolfile(url);
            molfiles[url] = molfile;
            Promise.all([loadScript(librarySrc), molfile])
                .then(function (loaded) {
                    if (current !== card) return;
                    holder.classList.add('is-shown');
                    if (!viewer) {
                        viewer = $3Dmol.createViewer(holder, { backgroundColor: 'white' });
                        if (!viewer) throw new Error('3Dmol could not create a viewer');
                    }
                    drawIn(viewer, loaded[1]);
                    if (!reducedMotion()) viewer.spin('y', 0.5);
                })
                .catch(function (error) {
                    console.warn('3D structure not shown:', error);
                    delete molfiles[url];
                    card.setAttribute('data-no-structure', '');
                    hide(card);
                });
        }

        cards.forEach(function (card) {
            card.addEventListener('pointerenter', function (event) {
                if (event.pointerType === 'mouse') show(card);
            });
            card.addEventListener('pointerleave', function (event) {
                if (event.pointerType === 'mouse') hide(card);
            });
            card.addEventListener('click', function (event) {
                // a tap shows the model first and a tap on the model follows the link; Enter always follows it
                if (event.detail === 0) return;
                if (current !== card && !card.hasAttribute('data-no-structure')) {
                    event.preventDefault();
                    if (current) hide(current);
                    show(card);
                }
            });
        });
    }

    /* The model of a panel that is redrawn over and over. Each show makes a viewer of its own: 3Dmol destroys a
       viewer, and frees its WebGL context, once its element has left the page, so one cannot be kept and moved
       back in. The slot is hidden when the model cannot be drawn. */
    function panelModel(librarySrc) {
        var viewer = null;
        var current = null;

        function clear() {
            current = null;
            if (viewer) viewer.spin(false);
            viewer = null;
        }

        function show(slot, url, label) {
            clear();
            if (!webGlAvailable()) {
                slot.hidden = true;
                return;
            }
            current = slot;
            var element = document.createElement('div');
            element.className = 'compound-structure-viewer is-loading';
            element.setAttribute('role', 'img');
            element.setAttribute('aria-label', '3D model of ' + label);
            element.textContent = 'Loading the 3D model…';
            // the wheel scrolls the page past the panel; 3Dmol would zoom with it
            element.addEventListener('wheel', function (event) { event.stopPropagation(); }, true);
            slot.insertBefore(element, slot.firstChild);
            Promise.all([loadScript(librarySrc), fetchMolfile(url)])
                .then(function (loaded) {
                    // the reader has moved on: the slot that asked is gone
                    if (current !== slot) return;
                    element.textContent = '';
                    element.classList.remove('is-loading');
                    viewer = $3Dmol.createViewer(element, { backgroundColor: 'white' });
                    if (!viewer) throw new Error('3Dmol could not create a viewer');
                    drawIn(viewer, loaded[1]);
                    spinUntilTouched(viewer, element);
                })
                .catch(function (error) {
                    console.warn('3D structure not shown:', error);
                    slot.hidden = true;
                });
        }

        return { show: show, clear: clear };
    }
    window.moleculePanel = panelModel;

    document.addEventListener('DOMContentLoaded', function () {
        document.querySelectorAll('figure[data-viewer-src]').forEach(setUp);
        var librarySrc = thisScript && thisScript.getAttribute('data-viewer-src');
        if (librarySrc) {
            setUpCards(Array.prototype.slice.call(document.querySelectorAll('a[data-structure-url]')), librarySrc);
        }
    });
})();
