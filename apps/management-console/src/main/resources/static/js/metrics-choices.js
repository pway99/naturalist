/* Submits the metrics page's "Group by" form as soon as a tag is picked and hides its
   Apply button. Enhancement only: without this script the select still works, the reader
   just presses Apply. */
(function () {
    var select = document.getElementById('metrics-by');
    if (!select || !select.form) return;
    var form = select.form;
    var apply = form.querySelector('.metrics-groupby-apply');
    if (apply) apply.hidden = true;
    select.addEventListener('change', function () {
        form.submit();
    });
}());
