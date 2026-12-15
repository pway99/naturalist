@import com.naturalist.insects.InsectViews
@import com.naturalist.insects.BreadcrumbSegment
@import com.naturalist.insects.CladeTrail
@import com.naturalist.library.GlossaryLinker
@import java.util.List

@param InsectViews.RankPage page
@param List<String> unshownParts = List.of()
@param String descriptionPreschool = ""
@param String descriptionElementary = ""
@param String descriptionSecondary = ""
@param String descriptionUniversity = ""
@param List<BreadcrumbSegment> breadcrumb = List.of()
@param CladeTrail cladeTrail = null
@param java.util.List<com.naturalist.insects.AncestorIntro> ancestorIntros = List.of()
@param boolean lens = false
@param GlossaryLinker glossaryLinker = GlossaryLinker.none()
@param boolean imageError = false
@param boolean notesError = false
@param boolean areaError = false
@param boolean busyError = false
@param boolean observationError = false
@param boolean notesNotSavedError = false
@param String routed = null
@param Boolean routedNotCheckedAgainstEol = null

!{var insect = page.insect();}
!{var species = insect.species().info();}
!{var role = insect.role();}
!{var citations = insect.citations();}
!{var features = insect.features();}
!{var stages = insect.lifeStages().stream().toList();}
!{var images = lens ? page.viewer().ownImages().stream().toList() : insect.observations().stream().toList();}
!{var observations = page.viewer().ownObservationByImage();}
!{var collected = page.viewer().collected();}
!{var commonName = insect.speciesDisplayName();}
!{var binomial = insect.binomial();}
<%-- The CSRF token is read the same way layout/page.jte and the other rank
     templates read it -- plain request attributes published by
     NaturalistHeaderInterceptor (management-console only) -- rather than a
     CsrfToken-typed @param, so this template stays compilable against
     classpaths lacking Spring Security (see page.jte:27-33). --%>
!{var _attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();}
!{var _csrfParam = _attrs != null ? (String) _attrs.getAttribute("naturalistCsrfParam", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST) : null;}
!{var _csrfToken = _attrs != null ? (String) _attrs.getAttribute("naturalistCsrfToken", org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST) : null;}

@template.layout.page(title = binomial, content = @`
    @template.insects.nav(breadcrumb = breadcrumb, cladeTrail = cladeTrail)
    @template.insects.ancestorIntros(intros = ancestorIntros)

    @if(!stages.isEmpty())
        <details class="ancestor-intro" data-storage-key="life-stages">
            <summary><h2>Life Stages</h2></summary>
            <section class="plate">
                @for(var stage : stages)
                    <details class="ancestor-intro stage-detail" data-storage-key="life-stage-${stage.kind().name().toLowerCase()}">
                        <summary><h2>${stage.kind().name().charAt(0) + stage.kind().name().substring(1).toLowerCase()}</h2></summary>
                        <p class="lead">${stage.description().secondary()}</p>
                        @template.insects.stageFacts(stage = stage)
                    </details>
                @endfor
            </section>
        </details>
    @endif

    <h1>${commonName}</h1>
    @template.insects.routed(note = routed, notCheckedAgainstEol = routedNotCheckedAgainstEol)
    @if(!binomial.isBlank())
        @template.components.eolFacts(name = binomial, rank = "species")
    @endif
    @template.components.graphLink(domain = "insects", slug = species.name().value())

    @if(collected)
        <p class="collected-badge">✓ In your collection</p>
    @endif

    @if(!page.viewer().isAnswered())
        <p class="viewer-unanswered">Your collection could not be checked just now.</p>
    @endif
    @if(!unshownParts.isEmpty())
        <p class="parts-unshown">Some parts of this page could not be shown just now: ${String.join(", ", unshownParts)}.</p>
    @endif

    @if(role != null && (!role.guilds().isEmpty() || role.beneficial()))
        <div class="guilds">
            @for(var guild : role.guilds())
                <a href="/insects/guild/${guild.name()}"
                   class="badge guild-${guild.name().toLowerCase()}">${guild.name()}</a>
            @endfor
            @if(role.beneficial())
                <span class="badge beneficial">beneficial</span>
            @endif
        </div>
    @endif

    @template.components.description(
        preschool = descriptionPreschool,
        elementary = descriptionElementary,
        secondary = descriptionSecondary,
        university = descriptionUniversity)

    @if(species.sightingNotes() != null)
        <section>
            <h2>Sighting Notes</h2>
            <p>${species.sightingNotes()}</p>
        </section>
    @endif

    @template.insects.observationGallery(
        images = images,
        observations = observations,
        alt = species.name().value(),
        notesAction = "/insects/" + species.name().value() + "/notes",
        returnPath = "/insects/" + species.name().value(),
        csrfParam = _csrfParam,
        csrfToken = _csrfToken,
        observationError = observationError,
        notesNotSavedError = notesNotSavedError)

    @if(lens && images.isEmpty())
        <p class="collection-empty">No photos of yours here yet — add one below to start your collection.</p>
    @endif

    @if(_csrfParam != null)
        <form method="post" action="/insects/${species.name().value()}/observe" class="observe-form">
            <input type="hidden" name="${_csrfParam}" value="${_csrfToken}">
            <input type="text" name="notes" placeholder="Notes (optional)">
            <button type="submit">Add to my collection</button>
        </form>
    @endif

    <section class="add-image">
        <h2>Add Photo</h2>
        @if(imageError)
            <p class="error">That file is not a JPEG, PNG or WebP photo under 20 MB.</p>
        @endif
        @if(areaError)
            <p class="error">The area could not be read; the photo was not added.</p>
        @endif
        @if(busyError)
            <p class="error">Too many photos are being saved right now; please try again in a few seconds.</p>
        @endif
        @if(notesError)
            <p class="error">Notes can be at most ${com.naturalist.observation.OrganismObservation.MAX_NOTES_LENGTH} characters; nothing was saved.</p>
        @endif
        <form id="identify-form" action="/insects/${species.name().value()}/images" method="post"
              enctype="multipart/form-data">
            @if(_csrfParam != null)
                <input type="hidden" name="${_csrfParam}" value="${_csrfToken}">
            @endif
            <div class="form-group">
                <input type="file" name="image" accept="image/*" capture="environment" required>
            </div>
            <input type="hidden" name="areaLat" value="">
            <input type="hidden" name="areaLon" value="">
            <p id="area-line" class="area-line" aria-live="polite" hidden>Area: <span id="area-text"></span> <button type="button" id="area-clear">Clear</button></p>
            <div class="form-group">
                <input type="text" name="location" placeholder="Location (e.g. Sacramento Valley, CA)">
            </div>
            <div class="form-group">
                <textarea name="notes" rows="2" placeholder="Field notes (optional)"></textarea>
            </div>
            <button type="submit">Add photo</button>
        </form>
        <script src="/js/image-upload.js"></script>
    </section>

    @if(species.chemicalDefense() != null)
        <section>
            <h2>Chemical Defence</h2>
            <p><strong>Mechanism:</strong> ${species.chemicalDefense().mechanism()}</p>
            @if(species.chemicalDefense().sourceCompounds() != null)
                <p><strong>Source compounds:</strong> ${species.chemicalDefense().sourceCompounds()}</p>
            @endif
            @if(species.chemicalDefense().aposematicSignal() != null)
                <p><strong>Aposematic signal:</strong> ${species.chemicalDefense().aposematicSignal()}</p>
            @endif
            @if(!species.chemicalDefense().protectedStages().isEmpty())
                <p><strong>Protected stages:</strong>
                    @for(var stage : species.chemicalDefense().protectedStages())
                        <span class="badge stage">${stage.name()}</span>
                    @endfor
                </p>
            @endif
        </section>
    @endif

    @if(species.voltinism() != null)
        <section>
            <h2>Voltinism</h2>
            <p><strong>Pattern:</strong> ${species.voltinism().pattern().name()}</p>
            @if(species.voltinism().notes() != null)
                <p>${species.voltinism().notes()}</p>
            @endif
        </section>
    @endif

    @if(species.habitatRequirements() != null)
        <section>
            <h2>Habitat Requirements</h2>
            @if(species.habitatRequirements().nectarSources() != null)
                <p><strong>Nectar sources:</strong> ${species.habitatRequirements().nectarSources()}</p>
            @endif
            @if(species.habitatRequirements().shelter() != null)
                <p><strong>Shelter:</strong> ${species.habitatRequirements().shelter()}</p>
            @endif
            @if(species.habitatRequirements().preyAvailability() != null)
                <p><strong>Prey availability:</strong> ${species.habitatRequirements().preyAvailability()}</p>
            @endif
            @if(species.habitatRequirements().lighting() != null)
                <p><strong>Lighting response:</strong> ${species.habitatRequirements().lighting()}</p>
            @endif
            @if(species.habitatRequirements().elevationRange() != null)
                <p><strong>Elevation:</strong> ${species.habitatRequirements().elevationRange()}</p>
            @endif
        </section>
    @endif

    @if(species.beneficialProfile() != null)
        <section>
            <h2>Beneficial Profile</h2>
            <p>${species.beneficialProfile().significance()}</p>
            @if(species.beneficialProfile().pestManagementValue() != null)
                <p><strong>Pest management:</strong> ${species.beneficialProfile().pestManagementValue()}</p>
            @endif
        </section>
    @endif

    @if(species.ecologicalSignificance() != null)
        <section>
            <h2>Ecological Significance</h2>
            @if(species.ecologicalSignificance().foodWebPosition() != null)
                <p><strong>Food web:</strong> ${species.ecologicalSignificance().foodWebPosition()}</p>
            @endif
            @if(species.ecologicalSignificance().indicatorValue() != null)
                <p><strong>Indicator value:</strong> ${species.ecologicalSignificance().indicatorValue()}</p>
            @endif
        </section>
    @endif

    @template.insects.citations(citations = citations)
    @template.insects.features(features = features, glossaryLinker = glossaryLinker)

`)
