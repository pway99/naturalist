(function () {
    'use strict';

    var MIN_LENGTH = 2;
    var PAUSE_MS = 200;

    /**
     * Wires one search box ([data-organism-search]) to /rank-photos/organisms: choosing an organism fills the box's
     * hidden field with the value the form posts, and typing again clears it. Names are only ever written as text.
     */
    function wire(box) {
        var chosen = box.querySelector('input[type=hidden]');
        var search = box.querySelector('input[type=search]');
        var list = box.querySelector('ul');
        var timer = null;

        function show(choices) {
            list.textContent = '';
            choices.forEach(function (choice) {
                var button = document.createElement('button');
                button.type = 'button';
                button.className = 'move-photo-choice';
                button.textContent = choice.label;
                button.addEventListener('click', function () {
                    chosen.value = choice.value;
                    search.value = choice.name.replace(/-/g, ' ');
                    show([]);
                    search.focus();
                });
                var item = document.createElement('li');
                item.appendChild(button);
                list.appendChild(item);
            });
            list.hidden = choices.length === 0;
        }

        search.addEventListener('input', function () {
            chosen.value = '';
            clearTimeout(timer);
            var term = search.value.trim();
            if (term.length < MIN_LENGTH) {
                show([]);
                return;
            }
            timer = setTimeout(function () {
                fetch('/rank-photos/organisms?q=' + encodeURIComponent(term), {headers: {'Accept': 'application/json'}})
                    .then(function (response) { return response.ok ? response.json() : []; })
                    .catch(function () { return []; })
                    .then(function (choices) {
                        // an answer to an earlier term, or one that arrives after a choice, is not shown
                        if (search.value.trim() === term && chosen.value === '') {
                            show(choices);
                        }
                    });
            }, PAUSE_MS);
        });
    }

    /**
     * Sends a move once: a move to a new EOL page calls the model and takes a while, and a second post would overlap
     * it.
     */
    function sendOnce(form) {
        var submit = form.querySelector('button[type="submit"]');
        var label = submit.textContent;

        form.addEventListener('submit', function () {
            submit.disabled = true;
            submit.textContent = 'Moving…';
        });
        // the back button can show the page as it was left, its button disabled
        window.addEventListener('pageshow', function () {
            submit.disabled = false;
            submit.textContent = label;
        });
    }

    document.querySelectorAll('[data-organism-search]').forEach(wire);
    document.querySelectorAll('form.move-photo').forEach(sendOnce);
})();
