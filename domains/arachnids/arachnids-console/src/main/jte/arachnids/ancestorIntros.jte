@import com.naturalist.arachnids.AncestorIntro
@import java.util.List

@param List<AncestorIntro> intros = java.util.List.of()

<%-- Collapsible intros of the subject's ancestors, Class Arachnida first. Same markup and storage keys as the
     insects console, so a panel the naturalist opened there stays open here. --%>
@if(!intros.isEmpty())
    <div class="ancestor-intros">
        @for(var intro : intros)
            <details class="ancestor-intro" data-storage-key="${intro.storageKey()}">
                <summary><h2>${intro.label()}</h2></summary>
                @template.components.description(
                    preschool = intro.preschool(),
                    elementary = intro.elementary(),
                    secondary = intro.secondary(),
                    university = intro.university())
            </details>
        @endfor
    </div>
    <script>
        (function () {
            document.querySelectorAll('.ancestor-intro').forEach(function (el) {
                var key = el.getAttribute('data-storage-key');
                if (!key) return;
                if (localStorage.getItem(key) === 'true') el.open = true;
                el.addEventListener('toggle', function () {
                    localStorage.setItem(key, el.open);
                });
            });
        }());
    </script>
@endif
