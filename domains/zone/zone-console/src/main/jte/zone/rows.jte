@import com.naturalist.zone.console.ZoneViews
@import java.util.List

@param List<ZoneViews.Row> rows
@param boolean showOwner = false

<table>
    <thead>
        <tr>
            <th>Name</th>
            <th>Type</th>
            <th>Who sees it</th>
            @if(showOwner)<th>Owner</th>@endif
        </tr>
    </thead>
    <tbody>
        @for(ZoneViews.Row row : rows)
            <tr>
                <td><a href="/zones/${row.id()}">${row.name()}</a></td>
                <td>${row.typeLabel()}</td>
                <td>${row.sharingLabel()}</td>
                @if(showOwner)<td>${row.owner()}</td>@endif
            </tr>
        @endfor
    </tbody>
</table>
