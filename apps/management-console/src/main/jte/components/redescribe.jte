@param boolean canRedescribe = false
@param String redescribeAction = ""
@param String redescribeNotice = ""

<%-- The admin's Redescribe button and the notice it leaves, shared by the insect, plant and arachnid rank pages.
     Every domain console compiles the shared templates, so this one uses spring-web types only: the CSRF token is
     read the way layout/page.jte reads it, from the request attributes the app's NaturalistHeaderInterceptor
     publishes, so it stays compilable against classpaths lacking Spring Security. --%>
!{var _attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();}
!{var _csrfParam = _attrs != null ? (String) _attrs.getAttribute("naturalistCsrfParam", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST) : null;}
!{var _csrfToken = _attrs != null ? (String) _attrs.getAttribute("naturalistCsrfToken", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST) : null;}

@if(!redescribeNotice.isEmpty())
    <p class="redescribe-notice" role="status">${redescribeNotice}</p>
@endif
@if(canRedescribe)
    <form method="post" action="${redescribeAction}" class="redescribe">
        @if(_csrfParam != null && _csrfToken != null)
            <input type="hidden" name="${_csrfParam}" value="${_csrfToken}">
        @endif
        <button type="submit">Redescribe</button>
    </form>
@endif
