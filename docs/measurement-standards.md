# Measurement Standards

| Concept          | Unit               | Notes                    |
|------------------|--------------------|--------------------------|
| Soil nutrients   | lbs per 1000 sqft  | FGL reporting standard   |
| EC               | dS/m               | Soil salinity            |
| pH               | dimensionless 0-14 | Log scale                |
| Soil moisture    | % volumetric       | Sensor-derived           |
| Area             | square feet        | Primary unit             |
| Temperature      | Celsius            | See below                |
| Molecular weight | g/mol              | Chemistry module         |
| Solubility       | g/L at 20°C        | Chemistry module         |

A temperature is always recorded in Celsius, as `TemperatureCelsius` (`kernels/measurements`). A port that reads or shows
Fahrenheit converts there (Pat, 2026-12-29). Chemistry does not follow this yet: it records `TemperatureFahrenheit`.
