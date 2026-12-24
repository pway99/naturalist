@param String current

<nav class="admin-nav" aria-label="Admin views">
    @if(current.equals("resilience"))
        <a href="/admin/resilience" aria-current="page">Resilience</a>
    @else
        <a href="/admin/resilience">Resilience</a>
    @endif
    @if(current.equals("domain-services"))
        <a href="/admin/domain-services" aria-current="page">Domain Services</a>
    @else
        <a href="/admin/domain-services">Domain Services</a>
    @endif
    @if(current.equals("catalog"))
        <a href="/admin/catalog" aria-current="page">Catalog</a>
    @else
        <a href="/admin/catalog">Catalog</a>
    @endif
    @if(current.equals("usage"))
        <a href="/admin/usage" aria-current="page">Usage</a>
    @else
        <a href="/admin/usage">Usage</a>
    @endif
    @if(current.equals("accounts"))
        <a href="/admin/accounts" aria-current="page">Accounts</a>
    @else
        <a href="/admin/accounts">Accounts</a>
    @endif
    @if(current.equals("photo-reviews"))
        <a href="/admin/photo-reviews" aria-current="page">Photo reviews</a>
    @else
        <a href="/admin/photo-reviews">Photo reviews</a>
    @endif
    @if(current.equals("reference-sites"))
        <a href="/admin/reference-sites" aria-current="page">Reference sites</a>
    @else
        <a href="/admin/reference-sites">Reference sites</a>
    @endif
    @if(current.equals("eol-hierarchy"))
        <a href="/admin/eol-hierarchy" aria-current="page">EOL Hierarchy</a>
    @else
        <a href="/admin/eol-hierarchy">EOL Hierarchy</a>
    @endif
</nav>
