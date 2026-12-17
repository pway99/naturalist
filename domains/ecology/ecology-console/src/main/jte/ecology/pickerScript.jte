<script>
(function () {
    function el(tag, text) { var e = document.createElement(tag); if (text) { e.textContent = text; } return e; }

    function wire(box) {
        if (box.dataset.wired) { return; }
        box.dataset.wired = "1";
        var hidden = box.querySelector(".journal-organism-value");
        var search = box.querySelector(".journal-organism-search");
        var list = box.querySelector(".journal-choices");
        var timer = null;
        search.addEventListener("input", function () {
            hidden.value = "";
            clearTimeout(timer);
            var q = search.value.trim();
            if (q.length < 2) { list.hidden = true; list.textContent = ""; return; }
            timer = setTimeout(function () {
                fetch("/journal/participants?q=" + encodeURIComponent(q), { headers: { "Accept": "application/json" } })
                    .then(function (r) { return r.ok ? r.json() : []; })
                    .then(function (choices) {
                        list.textContent = "";
                        choices.forEach(function (c) {
                            var li = el("li");
                            var b = el("button", c.label);
                            b.type = "button";
                            b.className = "journal-choice";
                            b.addEventListener("click", function () {
                                hidden.value = c.value;
                                search.value = c.name.replace(/-/g, " ");
                                list.hidden = true;
                                list.textContent = "";
                                refreshSelects();
                            });
                            li.appendChild(b);
                            list.appendChild(li);
                        });
                        list.hidden = choices.length === 0;
                    });
            }, 200);
        });
    }

    function participants() {
        var out = [];
        document.querySelectorAll("[data-row=participant]").forEach(function (row) {
            var v = row.querySelector(".journal-organism-value");
            var s = row.querySelector(".journal-organism-search");
            if (v && v.value) { out.push({ value: v.value, label: s.value }); }
        });
        return out;
    }

    function refreshSelects() {
        var chosen = participants();
        document.querySelectorAll("[data-row=interaction] select").forEach(function (sel) {
            if (sel.name !== "interactionSubject" && sel.name !== "interactionObject") { return; }
            var keep = sel.value;
            sel.textContent = "";
            var first = el("option", sel.name === "interactionSubject" ? "Who…" : "To whom…");
            first.value = "";
            sel.appendChild(first);
            chosen.forEach(function (c) {
                var o = el("option", c.label);
                o.value = c.value;
                if (c.value === keep) { o.selected = true; }
                sel.appendChild(o);
            });
        });
    }

    function addFrom(templateId, containerId) {
        var t = document.getElementById(templateId);
        var c = document.getElementById(containerId);
        if (!t || !c) { return; }
        c.appendChild(t.content.cloneNode(true));
        c.querySelectorAll(".journal-organism").forEach(wire);
        refreshSelects();
    }

    // a participant row searches the catalogue or identifies from a photo; one row at a time may identify, and a
    // row's identify fields post only while it does
    function setMode(row, mode) {
        if (!row) { return; }
        var identify = mode === "identify";
        if (identify) {
            document.querySelectorAll("[data-row=participant]").forEach(function (other) {
                var m = other.querySelector(".journal-mode");
                if (other !== row && m && m.value === "identify") { setMode(other, "search"); }
            });
        }
        var input = row.querySelector(".journal-mode");
        if (input) { input.value = identify ? "identify" : "search"; }
        row.querySelectorAll("[data-mode]").forEach(function (b) {
            b.setAttribute("aria-pressed", b.dataset.mode === mode ? "true" : "false");
        });
        var search = row.querySelector(".journal-search");
        if (search) { search.hidden = identify; }
        var fields = row.querySelector(".journal-identify");
        if (fields) {
            fields.hidden = !identify;
            fields.querySelectorAll("input").forEach(function (i) { i.disabled = !identify; });
        }
        if (identify) {
            var v = row.querySelector(".journal-organism-value");
            var s = row.querySelector(".journal-organism-search");
            if (v) { v.value = ""; }
            if (s) { s.value = ""; }
        }
        otherPhotos();
        refreshSelects();
    }

    // a save with an identifying row takes only the photo to identify, so the other photos are off (and say why)
    // while any row identifies
    function otherPhotos() {
        var input = document.querySelector(".journal-other-photos");
        if (!input) { return; }
        var identifying = Array.prototype.some.call(document.querySelectorAll("[data-row=participant] .journal-mode"),
            function (m) { return m.value === "identify"; });
        input.disabled = identifying;
        var note = document.querySelector(".journal-other-photos-note");
        if (note) { note.hidden = !identifying; }
    }

    document.addEventListener("click", function (e) {
        var mode = e.target.closest("[data-mode]");
        if (mode) { setMode(mode.closest("[data-row=participant]"), mode.dataset.mode); return; }
        var add = e.target.closest("[data-add]");
        if (add) { addFrom(add.dataset.add, add.dataset.into); return; }
        var rm = e.target.closest("[data-remove-row]");
        if (rm) { rm.closest("[data-row]").remove(); otherPhotos(); refreshSelects(); }
    });
    document.querySelectorAll(".journal-organism").forEach(wire);
    refreshSelects();
})();
</script>
