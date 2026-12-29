@import com.naturalist.chemistry.compound.Compound
@import com.naturalist.chemistry.catalog.BackReferencesViewModel
@import com.naturalist.measurements.TemperatureFahrenheit

@param Compound compound
@param boolean hasDepiction = false
@param String depictionNote = null
@param boolean hasStructure = false
@param BackReferencesViewModel backReferences = new BackReferencesViewModel(java.util.List.of())
@param java.util.Set<String> linkableElements = java.util.Set.of()

@template.layout.page(title = compound.name().value(), content = @`
    <a href="/chemistry" class="naturalist-backlink">&larr; Back to catalog</a>

    <h1>${compound.commonName()}</h1>
    <p>${compound.name().value()} &middot; <em>${compound.formula()}</em></p>
    @template.components.graphLink(domain = "chemistry", slug = compound.name().value())

    @if(hasDepiction)
        <%-- With a 3D model, molecule-viewer.js reveals the 2D / 3D tabs, loads 3Dmol.js and opens on the 3D
             model. Without JavaScript or WebGL the tabs stay hidden and the 2D drawing shows alone. --%>
        <figure class="compound-depiction" data-viewer-src="${hasStructure ? "/js/vendor/3dmol/3Dmol-min.js" : null}">
            @if(hasStructure)
                <div class="structure-tabs" role="tablist" aria-label="Structure view" hidden>
                    <button type="button" role="tab" id="structure-tab-2d" aria-controls="structure-panel-2d"
                            aria-selected="true">2D</button>
                    <button type="button" role="tab" id="structure-tab-3d" aria-controls="structure-panel-3d"
                            aria-selected="false" tabindex="-1">3D</button>
                </div>
            @endif
            <div id="structure-panel-2d" class="structure-panel" role="${hasStructure ? "tabpanel" : null}"
                 aria-labelledby="${hasStructure ? "structure-tab-2d" : null}">
                <img src="/chemistry/${compound.name().value()}/depiction.svg"
                     alt="2D structural depiction of ${compound.commonName()}"/>
            </div>
            @if(hasStructure)
                <div id="structure-panel-3d" class="structure-panel" role="tabpanel"
                     aria-labelledby="structure-tab-3d" hidden>
                    <div class="compound-structure-viewer"
                         data-structure-url="/chemistry/${compound.name().value()}/structure.sdf"
                         role="img"
                         aria-label="3D model of ${compound.commonName()}"></div>
                    <p class="structure-hint">Drag to rotate, scroll to zoom</p>
                </div>
            @endif
        </figure>
        @if(hasStructure)
            <script src="/js/molecule-viewer.js?v=5" defer></script>
        @endif
        @if(depictionNote != null)
            <section>
                <h2>Depiction note</h2>
                <p>${depictionNote}</p>
            </section>
        @endif
    @endif

    <section>
        <h2>Identity</h2>
        <ul>
            <li><strong>Slug:</strong> <code>${compound.name().value()}</code></li>
            <li><strong>Common name:</strong> ${compound.commonName()}</li>
            <li><strong>Formula:</strong> <code>${compound.formula()}</code></li>
            @if(compound.molecularWeight() != null)
                <li><strong>Molecular weight:</strong> ${compound.molecularWeight().value().toPlainString()} g/mol</li>
            @endif
            @if(compound.omriListed())
                <li><strong>OMRI listed</strong></li>
            @endif
            @if(compound.cdfaRegistered())
                <li><strong>CDFA registered</strong></li>
            @endif
        </ul>
    </section>

    <section>
        <h2>Compound info</h2>
        <ul>
            <li><strong>Chemical nature:</strong> ${compound.classification().chemicalNature().name()}</li>
            <li><strong>Physical form:</strong> ${compound.classification().physicalForm().name()}</li>
            <li><strong>pH character:</strong> ${compound.phCharacter().name()}</li>
        </ul>
        <details>
            <summary><strong>Functional roles</strong> (${compound.classification().functionalRoles().size()})</summary>
            <ul>
                @for(var role : compound.classification().functionalRoles())
                    <li>${role.getClass().getSimpleName()}</li>
                @endfor
            </ul>
        </details>
        <details>
            <summary><strong>Constituent elements</strong> (${compound.classification().constituentElements().size()})
            </summary>
            <ul>
                @for(var element : compound.classification().constituentElements())
                    @if(linkableElements.contains(element.elementName().value()))
                        <li>${element.symbol()} &mdash;
                            <a href="/chemistry/elements/${element.elementName().value()}">${element.displayName()}</a></li>
                    @else
                        <li>${element.symbol()} &mdash; ${element.displayName()}</li>
                    @endif
                @endfor
            </ul>
        </details>
    </section>

    <section>
        <h2>Structural classification</h2>
        <ul>
            <li><strong>Structural type:</strong> ${compound.structuralType().getClass().getSimpleName()}</li>
            <li><strong>Category:</strong> <span class="badge category-badge">${compound.category().name()}</span></li>
        </ul>
        <p class="description-preview">
            @if(compound.isAlkaloid())
                <span class="badge">Alkaloid family</span>
            @endif
            @if(compound.isTerpenoid())
                <span class="badge">Terpenoid family</span>
            @endif
            @if(compound.isPhenolic())
                <span class="badge">Phenolic family</span>
            @endif
            @if(compound.isGlycoside())
                <span class="badge">Glycoside family</span>
            @endif
            @if(compound.isGlucosinolate())
                <span class="badge">Glucosinolate</span>
            @endif
        </p>
        <p class="description-preview">
            Structural type is the carbon-skeleton taxonomy of the molecule;
            category is the bucket aligned with the plants-side
            <code>PhytochemicalCategory</code>. The two axes are intentionally
            distinct &mdash; see <code>chemistry/CLAUDE.md</code>.
        </p>
    </section>

    <section>
        <h2>Solubility</h2>
        <ul>
            <li><strong>Category:</strong> ${compound.solubility().category().name()}</li>
            <li><strong>g/L at 20&deg;C:</strong> ${compound.solubility().gramsPerLiterAt20C().value().toPlainString()}
            </li>
            <li><strong>EC contribution factor:</strong> ${compound.solubility().ecContributionFactor().toPlainString()}
            </li>
            @if(compound.solubility().notes() != null)
                <li><strong>Notes:</strong> ${compound.solubility().notes()}</li>
            @endif
        </ul>
    </section>

    <section>
        <h2>Bioavailability</h2>
        <ul>
            <li><strong>Primary pathway:</strong> ${compound.bioavailability().primaryPathway().name()}</li>
            <li><strong>Relative absorption
                    rate:</strong> ${compound.bioavailability().relativeAbsorptionRate().toPlainString()}</li>
            <li><strong>Cuticular:</strong> ${String.valueOf(compound.bioavailability().cuticular())}</li>
            <li><strong>Stomatal:</strong> ${String.valueOf(compound.bioavailability().stomatal())}</li>
            <li><strong>Chelate-enhanced:</strong> ${String.valueOf(compound.bioavailability().isChelateEnhanced())}
            </li>
            @if(compound.bioavailability().mechanism() != null)
                <li><strong>Mechanism:</strong> ${compound.bioavailability().mechanism()}</li>
            @endif
        </ul>
    </section>

    @if(compound.volatilization() != null)
        <section>
            <h2>Volatilization</h2>
            <ul>
                <li><strong>Min effective temp:</strong>
                    ${TemperatureFahrenheit.from(compound.volatilization().minEffectiveTempC()).withUnit()}
                </li>
                <li><strong>Optimal temp:</strong>
                    ${TemperatureFahrenheit.from(compound.volatilization().optimalTempC()).withUnit()}
                </li>
                <li><strong>Max safe temp:</strong>
                    ${TemperatureFahrenheit.from(compound.volatilization().maxSafeTempC()).withUnit()}
                </li>
                <li><strong>Vapor pressure at
                        20&deg;C:</strong> ${compound.volatilization().vaporPressureAt20C().toPlainString()}</li>
                <li><strong>Efficacy notes:</strong> ${compound.volatilization().efficacyNotes()}</li>
                <li><strong>Safety notes:</strong> ${compound.volatilization().safetyNotes()}</li>
            </ul>
        </section>
    @endif

    @if(compound.safety() != null)
        <section>
            <h2>Safety</h2>
            <ul>
                <li><strong>Hazard level:</strong> ${compound.safety().hazardLevel().name()}</li>
                <li><strong>Max safe concentration
                        (ppm):</strong> ${compound.safety().maxSafeConcentrationPpm().toPlainString()}</li>
                @if(compound.safety().minApplicationTempC() != null)
                    <li><strong>Min application temp:</strong>
                        ${TemperatureFahrenheit.from(compound.safety().minApplicationTempC()).withUnit()}
                    </li>
                @endif
                @if(compound.safety().maxApplicationTempC() != null)
                    <li><strong>Max application temp:</strong>
                        ${TemperatureFahrenheit.from(compound.safety().maxApplicationTempC()).withUnit()}
                    </li>
                @endif
                <li><strong>Requires PPE:</strong> ${String.valueOf(compound.safety().requiresProtectiveEquipment())}
                </li>
                <li><strong>Hazardous to bees when
                        wet:</strong> ${String.valueOf(compound.safety().hazardousToBeesWhenWet())}</li>
                <li><strong>Requires evening
                        application:</strong> ${String.valueOf(compound.safety().requiresEveningApplication())}</li>
                <li><strong>Application constraints:</strong> ${compound.safety().applicationConstraints()}</li>
            </ul>
        </section>
    @endif

    @if(!compound.properties().isEmpty())
        <section>
            <h2>Properties</h2>
            <ul>
                @for(var entry : compound.properties().entrySet())
                    <li><strong>${entry.getKey()}:</strong> ${entry.getValue()}</li>
                @endfor
            </ul>
        </section>
    @endif

    @template.chemistry.backReferences(backReferences = backReferences)
`)
