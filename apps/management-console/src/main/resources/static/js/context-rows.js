/* Lets the naturalist show or hide each row of a catalog page's context bar on its own:
   the evolutionary lineage, the field-guide clades and the Linnaean ranks. Each row is a
   <nav data-context-row="..."> inside .context-bar; the choice is kept in localStorage and
   applies on every console page.

   Loaded without `defer` in <head>, so the hidden rows are marked on <html> before the body
   paints and never flash in. The switches are built once the page has parsed, from the rows
   present and their own labels. Enhancement only: without this script every row shows. */
(function () {
    var KEY = 'naturalist.hiddenContextRows';
    var root = document.documentElement;

    function readHidden() {
        try {
            var stored = JSON.parse(window.localStorage.getItem(KEY) || '[]');
            return Array.isArray(stored) ? stored.filter(function (row) {
                return typeof row === 'string';
            }) : [];
        } catch (ignored) {
            // no storage (private mode, blocked) or a value we did not write: every row shows
            return [];
        }
    }

    function writeHidden(hidden) {
        try {
            window.localStorage.setItem(KEY, JSON.stringify(hidden));
        } catch (ignored) {
            // no storage: the choice lasts for this page only
        }
    }

    function apply(hidden) {
        root.setAttribute('data-hidden-context-rows', hidden.join(' '));
    }

    apply(readHidden());

    function buildSwitches(bar) {
        var rows = bar.querySelectorAll(':scope > [data-context-row]');
        if (rows.length < 2) return;
        var group = document.createElement('div');
        group.className = 'context-row-switches';
        group.setAttribute('role', 'group');
        group.setAttribute('aria-label', 'Rows to show');
        var title = document.createElement('span');
        title.className = 'context-row-switches-title';
        title.textContent = 'Show';
        group.appendChild(title);
        rows.forEach(function (row) {
            var key = row.getAttribute('data-context-row');
            var label = row.querySelector('.clade-trail-label');
            var button = document.createElement('button');
            button.type = 'button';
            button.className = 'context-row-switch';
            button.setAttribute('data-context-row-switch', key);
            button.textContent = label ? label.textContent.trim() : key;
            button.setAttribute('aria-pressed', String(readHidden().indexOf(key) < 0));
            button.addEventListener('click', function () {
                var hidden = readHidden();
                var at = hidden.indexOf(key);
                if (at < 0) {
                    hidden.push(key);
                } else {
                    hidden.splice(at, 1);
                }
                writeHidden(hidden);
                apply(hidden);
                document.querySelectorAll('[data-context-row-switch="' + key + '"]').forEach(function (b) {
                    b.setAttribute('aria-pressed', String(at >= 0));
                });
            });
            group.appendChild(button);
        });
        bar.insertBefore(group, bar.firstChild);
    }

    document.addEventListener('DOMContentLoaded', function () {
        document.querySelectorAll('.context-bar').forEach(buildSwitches);
    });
}());
