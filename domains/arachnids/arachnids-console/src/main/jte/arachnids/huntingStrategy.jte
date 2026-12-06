@import com.naturalist.arachnids.HuntingStrategy
@import com.naturalist.arachnids.HuntingStrategyLabel

@param HuntingStrategy strategy = null

<%-- Where an insect page shows its functional guild, an arachnid page shows how it hunts. --%>
@if(strategy != null)
    <p class="hunting-strategy"><strong>Hunting strategy:</strong> ${HuntingStrategyLabel.sentence(strategy)}</p>
@endif
