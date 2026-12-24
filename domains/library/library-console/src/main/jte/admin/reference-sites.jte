@import com.naturalist.library.ReferenceSite
@import java.util.List

@param List<ReferenceSite> sites
@param String notice = null

@template.layout.page(title = "Reference sites", content = @`
    <%-- The CSRF request attributes NaturalistHeaderInterceptor publishes on every request (see page.jte). --%>
    !{var _sitesAttrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();}
    !{var _sitesCsrfParam = _sitesAttrs == null ? null : (String) _sitesAttrs.getAttribute("naturalistCsrfParam", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);}
    !{var _sitesCsrfToken = _sitesAttrs == null ? null : (String) _sitesAttrs.getAttribute("naturalistCsrfToken", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);}
    @template.admin.nav(current = "reference-sites")
    <section class="admin-reference-sites">
        <h1>Reference sites</h1>
        <p>When a photo is identified, the model may suggest a reference page. The suggestion is cited only when it is
            an <code>https</code> page of a site listed here, or of one of its subdomains. Any other suggestion is left
            out. A change applies to new identifications; citations already written stay.</p>
        @if(notice != null)
            <p role="alert">${notice}</p>
        @endif

        @if(sites.isEmpty())
            <p><em>No sites are listed, so no suggested page is cited.</em></p>
        @else
            <table>
                <thead>
                    <tr>
                        <th>Site</th>
                        <th>Remove</th>
                    </tr>
                </thead>
                <tbody>
                    @for(ReferenceSite site : sites)
                        <tr>
                            <td>${site.host().value()}</td>
                            <td>
                                <form method="post" action="/admin/reference-sites/${site.id().value().toString()}/remove">
                                    @if(_sitesCsrfParam != null)
                                        <input type="hidden" name="${_sitesCsrfParam}" value="${_sitesCsrfToken}">
                                    @endif
                                    <button type="submit" aria-label="Remove ${site.host().value()}">Remove</button>
                                </form>
                            </td>
                        </tr>
                    @endfor
                </tbody>
            </table>
        @endif

        <form method="post" action="/admin/reference-sites">
            @if(_sitesCsrfParam != null)
                <input type="hidden" name="${_sitesCsrfParam}" value="${_sitesCsrfToken}">
            @endif
            <label>Site
                <input type="text" name="host" maxlength="253" placeholder="inaturalist.org" required
                       autocapitalize="none" spellcheck="false">
            </label>
            <button type="submit">Add site</button>
        </form>
    </section>
`)
