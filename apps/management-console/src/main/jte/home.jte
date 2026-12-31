@import com.naturalist.catalog.RelationshipNode
@import com.naturalist.console.graph.GraphView
@param GraphView graphView = null
@param String graphJson = ""
@param boolean focusMissing = false
!{var _homeAttrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();}
!{var _homeAnonymous = _homeAttrs == null || !Boolean.TRUE.equals(_homeAttrs.getAttribute("naturalistAuthenticated", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST));}
@template.layout.page(title = "The Backyard Naturalist", content = @`
    <h1>The Backyard Naturalist</h1>
    <p><em>A virtual lab for naturalists of every age.</em></p>
    <p class="home-intro">Everything in one backyard is connected: the caterpillar to the vine it eats, the vine to the
        chemistry it makes, and the garden choices that keep them both alive. Start anywhere and follow
        the thread.</p>
    <p class="home-intro">Every entry tells the same truth at four depths, from a child's first wonder to an ecologist's
        precision, so a child, a grandparent and an ecologist can explore it together, and each keep growing.</p>

    @if(graphView != null)
        !{GraphView.Node _focusNode = graphView.node(graphView.focus());}
        <%-- Shown by relationship-graph.js: with no script the buttons would do nothing. --%>
        <div class="depth-switch" id="depth-switch" role="group" aria-label="Reading depth" hidden>
            <button type="button" data-depth="preschool" aria-pressed="false">Wonder</button>
            <button type="button" data-depth="elementary" aria-pressed="true">Relationships</button>
            <button type="button" data-depth="secondary" aria-pressed="false">How it works</button>
            <button type="button" data-depth="university" aria-pressed="false">Science</button>
        </div>
        @if(focusMissing && _focusNode != null)
            <p class="graph-note" role="status">That link names nothing the graph can start from, so it starts
                at the ${_focusNode.label().value()}.</p>
        @endif
        @if(graphView.zone() != null)
            <%-- Scoped to one of the viewer's zones; relationship-graph.js offers to clear it. --%>
            <p class="graph-zone" role="status">Your sightings in <strong>${graphView.zone().name()}</strong></p>
        @endif
        <div class="graph-stage">
            <div class="graph-main">
                <div id="graph" class="graph-canvas" role="img" data-zone="${graphView.zone() == null ? null : graphView.zone().id()}"
                     aria-label="A drawing of the links below: click a circle to move there, or a line to read why.">
                    <noscript><p class="graph-noscript">The drawing needs JavaScript. The same links are listed
                        below.</p></noscript>
                </div>
                <div class="graph-legend" aria-hidden="true">
                    <span class="graph-legend-insect">Insect</span>
                    <span class="graph-legend-plant">Plant</span>
                    <span class="graph-legend-compound">Compound</span>
                    <span class="graph-legend-product">Product</span>
                    <span class="graph-legend-program">Garden program</span>
                    <span class="graph-legend-unknown">Not catalogued yet</span>
                    <span class="graph-legend-rank">Genus or family</span>
                </div>
                <h2 class="graph-links-head">The same links, as a list</h2>
                <ul id="graph-links" class="graph-links">
                    @for(GraphView.Link link : graphView.links())
                        <li>@template.graph.linkEnd(graphView = graphView, id = link.from())
                            <span class="graph-rel">${link.label()}</span>
                            @template.graph.linkEnd(graphView = graphView, id = link.to())</li>
                    @endfor
                </ul>
            </div>
            <%-- The focus at the default depth; relationship-graph.js redraws it on every click. --%>
            <aside id="graph-panel" class="graph-panel" aria-live="polite">
                @if(_focusNode != null)
                    <div class="graph-kind">${RelationshipNode.kindLabel(_focusNode.kind())}</div>
                    <h2>${_focusNode.label().value()}</h2>
                    @if(_focusNode.scientificName() != null)
                        <div class="graph-latin">${_focusNode.scientificName().value()}</div>
                    @endif
                    @if(_focusNode.photo() != null)
                        <img class="graph-photo" src="/photos/${_focusNode.photo().value().toString()}/tile" alt="${_focusNode.label().value()}">
                    @endif
                    @if(!_focusNode.known())
                        <%-- not catalogued yet: an invitation to go and find what can be found --%>
                        <p class="graph-gap">Not catalogued yet.@if(_focusNode.sightingUrl() != null) Can you find it?@endif</p>
                    @elseif(_focusNode.description() != null)
                        <p>${_focusNode.description().elementary()}</p>
                    @else
                        <p class="graph-gap">Not written yet at any depth.</p>
                    @endif
                    @if(_focusNode.sightingUrl() != null)
                        <p><a href="${_focusNode.sightingUrl()}">Record a sighting →</a></p>
                    @endif
                    @if(_focusNode.url() != null)
                        <a href="${_focusNode.url()}">Open the full page →</a>
                    @endif
                @endif
            </aside>
        </div>
        <script type="application/json" id="graph-data">$unsafe{graphJson}</script>
        <script src="/js/vendor/cytoscape/cytoscape.min.js" defer></script>
        <%-- Draws a selected compound's 3D model; 3Dmol.js itself loads with the first one. --%>
        <script src="/js/molecule-viewer.js?v=5" defer></script>
        <script src="/js/relationship-graph.js?v=3" defer></script>
    @endif

    @if(_homeAnonymous)
        <p>Anyone can browse the catalog. Identifying a photo needs an account.</p>
        <div class="home-actions">
            <a href="/login" role="button">Log in</a>
            <a href="/register" role="button" class="secondary outline">Join</a>
        </div>
    @endif
    <section>
        <h2>About this project</h2>
        <p>The inspiration is Gerald Durrell's <em>The Amateur Naturalist</em>, a guide to exploring the
            natural world close to home. Each entry follows its spirit, telling the same truth at four
            depths.</p>
        <p>The subject is a hobby, and the engineering is the point: a long-form study in Domain-Driven
            Design, hexagonal architecture and structural enforcement, where the build enforces the
            architecture. It's a working personal project, not a product, built with Claude Code.
            <a href="https://github.com/pway99/naturalist">Read the source on GitHub</a>.</p>
    </section>
`)
