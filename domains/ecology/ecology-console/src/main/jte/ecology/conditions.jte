@import com.naturalist.ecology.console.LogViews

@param LogViews.ConditionsBox box

<section class="log-conditions" aria-label="Conditions">
    <h2>Conditions</h2>
    @if(box.recorded())
        <dl class="log-facts">
            @if(box.soilProfile() != null)
                <dt>Soil</dt>
                <dd>${box.soilProfile()}</dd>
            @endif
            @if(box.soilTemperature() != null)
                <dt>${box.soilTemperatureLabel()}</dt>
                <dd>${box.soilTemperature()} <small>(${box.soilTemperatureNote()})</small></dd>
            @endif
        </dl>
    @else
        <p>No conditions recorded</p>
    @endif
</section>
