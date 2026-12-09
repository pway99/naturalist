@import com.naturalist.authority.eol.hierarchy.EolReleaseStatus
@import com.naturalist.authority.eol.hierarchy.EolReleaseStatus.Verdict

@param EolReleaseStatus status

@template.layout.page(title = "EOL Hierarchy", content = @`
    @template.admin.nav(current = "eol-hierarchy")
    <section class="admin-eol-hierarchy">
        <h1>EOL Hierarchy</h1>
        <p>The release watch compares the Dynamic Hierarchy release loaded here with the newest upload on Zenodo.
            This page only reports; loading a release is done with the importer.</p>

        @if(status == null)
            <h2>Verdict</h2>
            <p>Unknown: the release status is unavailable.</p>
        @else
            <h2>Live release</h2>
            @if(status.live() == null)
                <p>No release is loaded.</p>
            @else
                <p>Version <strong>${status.live().version()}</strong>, from Zenodo record
                    <a href="https://zenodo.org/records/${status.live().zenodoRecord()}">${status.live().zenodoRecord()}</a>,
                    imported ${status.live().importedAt().toString()}, holding ${status.live().taxonCount()} taxa and
                    ${status.live().synonymCount()} synonyms, as of the last check.</p>
            @endif

            <h2>Newest published</h2>
            @if(status.published() == null)
                <p>Nothing known yet: the watch has not completed a check.</p>
            @else
                <p>
                    @if(status.published().version() != null)
                        Version <strong>${status.published().version()}</strong>,
                    @endif
                    <a href="https://zenodo.org/records/${status.published().zenodoRecord()}">${status.published().title()}</a>,
                    published ${status.published().published().toString()}, file ${status.published().archiveName()}
                    (${status.published().archiveSize()} bytes).</p>
            @endif

            <h2>Verdict</h2>
            @if(status.verdict() == Verdict.CURRENT)
                <p>Current: the live release is the newest upload.</p>
            @elseif(status.verdict() == Verdict.NEWER_VERSION)
                <p><strong>A newer version is published.</strong></p>
            @elseif(status.verdict() == Verdict.NEW_UPLOAD)
                <p><strong>Another upload of the same or a lower version is published.</strong> Look at it before loading.</p>
            @elseif(status.verdict() == Verdict.NOT_IMPORTED)
                <p>No release is loaded; the newest upload is shown above.</p>
            @else
                <p>Unknown: the watch has no answer to compare.</p>
            @endif

            @if(status.verdict() == Verdict.NEWER_VERSION || status.verdict() == Verdict.NOT_IMPORTED)
                @if(status.published() != null && status.published().version() != null)
                    <h2>To load it</h2>
                    <p>Run, from the importer, in this order:</p>
                    <pre><code>eol-importer load --archive ${status.published().archiveName()} --version ${status.published().version()} --zenodo-record ${status.published().zenodoRecord()} --md5 ${status.published().archiveMd5()}
eol-importer promote</code></pre>
                @elseif(status.published() != null)
                    <p>The version could not be read from the published title, so no load command is shown.</p>
                @endif
            @endif

            <h2>Checks</h2>
            <p>Last check at ${status.checkedAt().toString()}.
                @if(status.lastSuccessAt() == null)
                    No check has succeeded yet.
                @else
                    The watch last checked successfully at ${status.lastSuccessAt().toString()}.
                @endif
            </p>
        @endif
    </section>
`)
