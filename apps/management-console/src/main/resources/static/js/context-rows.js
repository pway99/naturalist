/* Lets the naturalist focus a catalog page's context bar on the rows they are studying: the
   evolutionary lineage, the field-guide clades and the Linnaean ranks. Each row is a
   <nav data-context-row="..."> inside .context-bar, and each can be
   - hidden altogether, with the Show switches this script adds at the top of the bar, or
   - collapsed to its label, by clicking the label (the row stays as a closed reminder).
   Both choices are kept in localStorage and apply on every console page.

   Loaded without `defer` in <head>, so the hidden and collapsed rows are marked on <html> before
   the body paints and never flash open. The switches and label buttons are built once the page
   has parsed. Enhancement only: without this script every row shows, open. */
(function () {
    var HIDDEN = {key: 'naturalist.hiddenContextRows', attribute: 'data-hidden-context-rows'};
    var COLLAPSED = {key: 'naturalist.collapsedContextRows', attribute: 'data-collapsed-context-rows'};
    var root = document.documentElement;

    function read(set) {
        try {
            var stored = JSON.parse(window.localStorage.getItem(set.key) || '[]');
            return Array.isArray(stored) ? stored.filter(function (row) {
                return typeof row === 'string';
            }) : [];
        } catch (ignored) {
            // no storage (private mode, blocked) or a value we did not write: every row shows, open
            return [];
        }
    }

    function apply(set, rows) {
        root.setAttribute(set.attribute, rows.join(' '));
    }

    /** Adds or removes {@code row} from {@code set}; answers whether it is now in the set. */
    function toggle(set, row) {
        var rows = read(set);
        var at = rows.indexOf(row);
        if (at < 0) {
            rows.push(row);
        } else {
            rows.splice(at, 1);
        }
        try {
            window.localStorage.setItem(set.key, JSON.stringify(rows));
        } catch (ignored) {
            // no storage: the choice lasts for this page only
        }
        apply(set, rows);
        return at < 0;
    }

    apply(HIDDEN, read(HIDDEN));
    apply(COLLAPSED, read(COLLAPSED));

    function labelOf(row) {
        return row.querySelector(':scope > .clade-trail-label');
    }

    function buildSwitches(bar, rows) {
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
            var label = labelOf(row);
            var button = document.createElement('button');
            button.type = 'button';
            button.className = 'context-row-switch';
            button.setAttribute('data-context-row-switch', key);
            button.textContent = label ? label.textContent.trim() : key;
            button.setAttribute('aria-pressed', String(read(HIDDEN).indexOf(key) < 0));
            button.addEventListener('click', function () {
                var hidden = toggle(HIDDEN, key);
                document.querySelectorAll('[data-context-row-switch="' + key + '"]').forEach(function (b) {
                    b.setAttribute('aria-pressed', String(!hidden));
                });
            });
            group.appendChild(button);
        });
        bar.insertBefore(group, bar.firstChild);
    }

    /** Turns the row's label into a button that collapses the row to it and opens it again. */
    function makeCollapsible(row) {
        var key = row.getAttribute('data-context-row');
        var label = labelOf(row);
        if (!label) return;
        var button = document.createElement('button');
        button.type = 'button';
        button.className = 'context-row-collapse';
        button.setAttribute('data-context-row-collapse', key);
        button.setAttribute('aria-expanded', String(read(COLLAPSED).indexOf(key) < 0));
        button.textContent = label.textContent.trim();
        button.addEventListener('click', function () {
            var collapsed = toggle(COLLAPSED, key);
            document.querySelectorAll('[data-context-row-collapse="' + key + '"]').forEach(function (b) {
                b.setAttribute('aria-expanded', String(!collapsed));
            });
        });
        label.textContent = '';
        label.appendChild(button);
    }

    document.addEventListener('DOMContentLoaded', function () {
        document.querySelectorAll('.context-bar').forEach(function (bar) {
            var rows = bar.querySelectorAll(':scope > [data-context-row]');
            rows.forEach(makeCollapsible);
            if (rows.length >= 2) buildSwitches(bar, rows);
        });
    });
}());
