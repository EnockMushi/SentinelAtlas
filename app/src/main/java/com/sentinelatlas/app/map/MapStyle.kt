package com.sentinelatlas.app.map

/**
 * The base style is intentionally hand-written instead of pointing at a hosted
 * vector style. Sentinel Atlas should keep working if a third-party style
 * endpoint disappears, and the satellite mosaic makes the globe read like an
 * observation instrument rather than a street map.
 */
object MapStyle {
    const val GLYPHS = "https://fonts.openmaptiles.org/{fontstack}/{range}.pbf"

    const val IMAGERY_ATTRIBUTION =
        "Imagery © Esri, Maxar, Earthstar Geographics · Labels © Esri"

    const val TERRAIN_ATTRIBUTION =
        "Elevation © Mapzen / AWS Terrain Tiles"

    val JSON: String = """
    {
      "version": 8,
      "name": "Sentinel Atlas",
      "glyphs": "$GLYPHS",
      "projection": { "type": "globe" },
      "sources": {
        "imagery": {
          "type": "raster",
          "tiles": [
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
          ],
          "tileSize": 256,
          "minzoom": 0,
          "maxzoom": 19,
          "attribution": "$IMAGERY_ATTRIBUTION"
        },
        "labels": {
          "type": "raster",
          "tiles": [
            "https://services.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}"
          ],
          "tileSize": 256,
          "minzoom": 0,
          "maxzoom": 19
        },
        "terrain": {
          "type": "raster-dem",
          "tiles": [
            "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png"
          ],
          "encoding": "terrarium",
          "tileSize": 256,
          "minzoom": 0,
          "maxzoom": 14,
          "attribution": "$TERRAIN_ATTRIBUTION"
        }
      },
      "terrain": {
        "source": "terrain",
        "exaggeration": 1.25
      },
      "layers": [
        {
          "id": "background",
          "type": "background",
          "paint": { "background-color": "#05070E" }
        },
        {
          "id": "imagery",
          "type": "raster",
          "source": "imagery",
          "paint": {
            "raster-opacity": 1.0,
            "raster-fade-duration": 250,
            "raster-contrast": 0.05,
            "raster-saturation": -0.12
          }
        },
        {
          "id": "hillshade",
          "type": "hillshade",
          "source": "terrain",
          "paint": {
            "hillshade-exaggeration": 0.22,
            "hillshade-shadow-color": "#04121C",
            "hillshade-highlight-color": "#5A8FA8",
            "hillshade-accent-color": "#0B1220"
          }
        },
        {
          "id": "labels",
          "type": "raster",
          "source": "labels",
          "paint": { "raster-opacity": 0.9 }
        }
      ]
    }
    """.trimIndent()
}
