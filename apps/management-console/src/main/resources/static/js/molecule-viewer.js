/* 2D / 3D tabs on a compound's structure figure (figure[data-viewer-src]). The 2D drawing is the
   server's SVG. The 3D model is an MDL molfile with 3D coordinates built server-side by CDK, drawn with
   3Dmol.js (vendor/3dmol, BSD-3-Clause, WebGL). The page opens on the 3D model, which is the more
   interesting view, turning it slowly until the reader touches it; the 2D drawing is a tab away. The
   page as served shows the 2D drawing, so without JavaScript or WebGL the tabs stay hidden and the 2D
   drawing shows alone; if the 3D model then fails to load, the figure falls back to 2D and drops its 3D
   tab. */
(function () {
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
        if (window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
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

    function drawModel(element) {
        return fetch(element.getAttribute('data-structure-url'))
            .then(function (response) {
                if (!response.ok) throw new Error('structure answered ' + response.status);
                return response.text();
            })
            .then(function (molfile) {
                element.textContent = '';
                element.classList.remove('is-loading');
                var viewer = $3Dmol.createViewer(element, { backgroundColor: 'white' });
                if (!viewer) throw new Error('3Dmol could not create a viewer');
                viewer.addModel(molfile, 'sdf');
                viewer.setStyle({}, { stick: { radius: 0.14 }, sphere: { scale: 0.25 } });
                viewer.zoomTo();
                viewer.render();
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

    document.addEventListener('DOMContentLoaded', function () {
        document.querySelectorAll('figure[data-viewer-src]').forEach(setUp);
    });
})();
