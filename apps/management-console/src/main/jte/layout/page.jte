@param String title = "The Backyard Naturalist"
@param gg.jte.Content content
@param String query = ""

<!DOCTYPE html>
<html lang="en" data-theme="light">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>${title} — Console</title>
    <link rel="stylesheet" href="/css/pico.min.css">
    <%-- Bump ?v= when naturalist.css ships visible changes so browsers
         don't keep serving the previous cached version. --%>
    <link rel="stylesheet" href="/css/naturalist.css?v=54">
    <%-- Shows, hides or collapses each context-bar row as the naturalist chose. Not deferred: it marks
         the hidden and collapsed rows before the body paints, so they never flash in. --%>
    <script src="/js/context-rows.js"></script>
    <script src="/js/htmx.min.js" defer></script>
    <%-- Rotates stacked images on .card-image[data-rotate] tiles across all
         catalog cards. No-op on pages without rotating cards. --%>
    <script src="/js/card-image-rotate.js" defer></script>
    <%-- Opens a gallery photo (a[data-photo-view]) in a dialog over the page.
         Without it the link opens the photo URL. --%>
    <script src="/js/photo-view.js" defer></script>
    <%-- Closes an open nav group on outside click / Escape. Pure enhancement —
         without it the <details> still opens and closes on its own summary. --%>
    <script src="/js/nav-menu.js" defer></script>
</head>
<body>
<%-- Persistent, hard-to-miss banner when UsageQuery reports an unacknowledged
     identification-usage alert. Read the same way as the other header attributes
     below — a plain request attribute via RequestContextHolder, set by
     NaturalistHeaderInterceptor for every request — so this stays free of the
     app-package / Spring-Security types the rest of page.jte must avoid. --%>
!{var _bannerAttrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();}
@if(_bannerAttrs != null && Boolean.TRUE.equals(_bannerAttrs.getAttribute("usageAlertsPending", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST)))
    <div class="usage-alert-banner" role="alert">
        <a href="/admin/usage">⚠ Identification usage alerts need attention</a>
    </div>
@endif
<header class="site-header">
    <div class="container site-header-bar">
        <a class="site-brand" href="/">The Backyard Naturalist</a>
        <div class="site-search">
            @template.components.searchBox(query = query)
        </div>
        <%-- The shared header reads plain request attributes published by
             NaturalistHeaderInterceptor (management-console only). page.jte is
             compiled by every domain-console template test against classpaths
             lacking Spring-Security, the console.auth package, AND the jakarta
             servlet-api. So it must reference only the RequestAttributes
             interface (spring-web), never ServletRequestAttributes.getRequest()
             — that would drag in jakarta.servlet.http.HttpServletRequest. --%>
        !{var _attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();}
        @if(_attrs != null && Boolean.TRUE.equals(_attrs.getAttribute("naturalistAuthenticated", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST)))
            !{var _name = (String) _attrs.getAttribute("naturalistDisplayName", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);}
            !{var _slug = (String) _attrs.getAttribute("naturalist.currentNaturalistName", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);}
            !{var _csrfParam = (String) _attrs.getAttribute("naturalistCsrfParam", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);}
            !{var _csrfValue = (String) _attrs.getAttribute("naturalistCsrfToken", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);}
            !{var _insectSection = Boolean.TRUE.equals(_attrs.getAttribute("insectSection", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST));}
            !{var _lensOn = Boolean.TRUE.equals(_attrs.getAttribute("collectionLens", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST));}
            !{var _returnTo = (String) _attrs.getAttribute("requestUri", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);}
            <div class="site-actions">
                @if(_insectSection && _slug != null)
                    <form method="post" action="/insects/collection-lens" class="lens-form">
                        @if(_csrfParam != null)
                            <input type="hidden" name="${_csrfParam}" value="${_csrfValue}">
                        @endif
                        <input type="hidden" name="return" value="${_returnTo}">
                        <button type="submit" name="on" value="${_lensOn ? "false" : "true"}"
                                class="lens-chip ${_lensOn ? "active" : ""}"
                                aria-pressed="${_lensOn ? "true" : "false"}">
                            ${_lensOn ? "✓ My collection" : "My collection"}
                        </button>
                    </form>
                @endif
                <div class="site-user">
                    @if(_name != null)
                        <span class="site-user-badge">${_name.substring(0, 1)}</span>
                        <span class="site-user-name">${_name}</span>
                    @endif
                    <form method="post" action="/logout" class="site-logout">
                        @if(_csrfParam != null)
                            <input type="hidden" name="${_csrfParam}" value="${_csrfValue}">
                        @endif
                        <button type="submit">Log out</button>
                    </form>
                </div>
            </div>
        @else
            <div class="site-actions">
                <span class="site-login-links">
                    <a class="site-login" href="/login">Log in</a> <span aria-hidden="true">/</span> <a class="site-login" href="/register">Join</a>
                </span>
            </div>
        @endif
    </div>
    <div class="container site-nav-row">
        <%-- The <details> is what naturalist.css drives: its summary is the
             mobile hamburger, hidden at desktop width where the link list sits
             inline. The <nav> stays on the outside so the landmark survives.

             Domain tabs run in scale order rather than alphabetically — the
             garden, the soil under it, what grows, what lives on it, the
             chemistry underneath — then the library reference shelf. --%>
        <nav aria-label="Primary navigation">
            <details class="primary-nav">
                <summary class="primary-nav-toggle">
                    <span class="primary-nav-toggle-icon"></span>
                    Menu
                </summary>
                <ul class="primary-nav-links">
                    <li><a href="/">Home</a></li>
                    <li><a href="/identify">Identify</a></li>
                    <li><a href="/garden">Garden</a></li>
                    <li><a href="/soil">Soil</a></li>
                    <li><a href="/plants">Plants</a></li>
                    <li><a href="/insects">Insects</a></li>
                    <li><a href="/arachnids">Arachnids</a></li>
                    <li><a href="/birds">Birds</a></li>
                    <li><a href="/reptiles">Reptiles</a></li>
                    <li><a href="/chemistry">Chemistry</a></li>
                    <li><a href="/chemistry/products">Products</a></li>
                    <li>
                        <%-- Everything the library domain serves, grouped so the
                             bar carries eight items instead of eleven. --%>
                        <details class="nav-menu">
                            <summary>Library <span class="nav-menu-caret">▾</span></summary>
                            <ul class="nav-menu-panel">
                                <li><a href="/clades">Tree of Life</a></li>
                                <li><a href="/eol">Encyclopedia of Life</a></li>
                                <li><a href="/concepts">Concepts</a></li>
                                <li><a href="/glossary">Glossary</a></li>
                                <li><a href="/citations">Citations</a></li>
                            </ul>
                        </details>
                    </li>
                    @if(_attrs != null && Boolean.TRUE.equals(_attrs.getAttribute("naturalistAuthenticated", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST)))
                        <li><a href="/journal">My journal</a></li>
                        <li><a href="/zones">Zones</a></li>
                        <li>
                            <details class="nav-menu">
                                <summary>System <span class="nav-menu-caret">▾</span></summary>
                                <ul class="nav-menu-panel">
                                    <li><a href="/metrics">Metrics</a></li>
                                </ul>
                            </details>
                        </li>
                    @endif
                    @if(_attrs != null && Boolean.TRUE.equals(_attrs.getAttribute("naturalistAdmin", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST)))
                        <li>
                            <%-- The /admin/** views (ROLE_ADMIN only). Shown only to an admin;
                                 the security chain still refuses everyone else. --%>
                            <details class="nav-menu">
                                <summary>Admin <span class="nav-menu-caret">▾</span></summary>
                                <ul class="nav-menu-panel">
                                    <li><a href="/admin/accounts">Accounts</a></li>
                                    <li><a href="/admin/photo-reviews">Photo reviews</a></li>
                                    <li><a href="/admin/usage">Usage</a></li>
                                    <li><a href="/admin/catalog">Catalog</a></li>
                                    <li><a href="/admin/domain-services">Domain Services</a></li>
                                    <li><a href="/admin/resilience">Resilience</a></li>
                                </ul>
                            </details>
                        </li>
                    @endif
                </ul>
            </details>
        </nav>
    </div>
</header>
<main class="container">
    ${content}
</main>
<footer class="container">
    <small>Management Console</small>
</footer>
</body>
</html>
