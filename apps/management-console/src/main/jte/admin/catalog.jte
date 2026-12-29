@import com.naturalist.console.admin.AdminCatalogController.DomainGroup
@import java.util.List

@param List<DomainGroup> groups
@param boolean refreshed = false
@param String backfill = null
@param org.springframework.security.web.csrf.CsrfToken _csrf = null

@template.layout.page(title = "Catalog", content = @`
    @template.admin.nav(current = "catalog")
    <section class="admin-catalog">
        <h1>Catalog</h1>
        <p>Domains, <code>CatalogContribution</code>s, and
            <code>EntityReferences</code> providers the assembled
            <code>Catalog</code> bean was built from. A heading present here
            is one the composition root registered; absence on a domain you
            expected is a wiring defect.</p>

        <h2>Tree of life</h2>
        <p>The clade tree is a snapshot. Press Refresh after an EOL hierarchy
            promote or rollback to rebuild it.</p>
        @if(refreshed)
            <p>Tree of life refresh requested.</p>
        @endif
        <form method="post" action="/admin/tree-of-life/refresh" class="admin-catalog-refresh">
            @if(_csrf != null)
                <input type="hidden" name="${_csrf.getParameterName()}" value="${_csrf.getToken()}">
            @endif
            <button type="submit">Refresh tree of life</button>
        </form>

        <h2>EOL pages</h2>
        <p>Gives every catalogued insect, plant, arachnid, bird and reptile rank without an EOL page the page the imported EOL
            hierarchy places it on. A rank EOL does not place keeps none.</p>
        @if(backfill != null)
            <p>${backfill}</p>
        @endif
        <form method="post" action="/admin/eol/pages/backfill" class="admin-catalog-refresh">
            @if(_csrf != null)
                <input type="hidden" name="${_csrf.getParameterName()}" value="${_csrf.getToken()}">
            @endif
            <button type="submit">Backfill EOL pages</button>
        </form>

        @if(groups.isEmpty())
            <p><em>No domains registered.</em></p>
        @else
            @for(var group : groups)
                <section class="admin-catalog-group">
                    <h2>${group.slug()}</h2>

                    <h3>Contributions</h3>
                    @if(group.contributions().isEmpty())
                        <p><em>No contributions registered.</em></p>
                    @else
                        <ul>
                            @for(var bean : group.contributions())
                                <li>
                                    <code>${bean.simpleName()}</code>
                                    <small>${bean.fullyQualifiedName()}</small>
                                </li>
                            @endfor
                        </ul>
                    @endif

                    <h3>Reference Providers</h3>
                    @if(group.providers().isEmpty())
                        <p><em>No reference providers registered.</em></p>
                    @else
                        <ul>
                            @for(var provider : group.providers())
                                <li>
                                    <code>${provider.simpleName()}</code>
                                    &rarr;
                                    <code>${provider.referenceTypeSimpleName()}</code>
                                    <small>${provider.fullyQualifiedName()}</small>
                                </li>
                            @endfor
                        </ul>
                    @endif
                </section>
            @endfor
        @endif
    </section>
`)
