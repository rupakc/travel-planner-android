package io.github.rupakc.travelplanner.core.ui.map

import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.tileprovider.tilesource.TileSourcePolicy
import org.osmdroid.util.MapTileIndex

/**
 * osmdroid tile source for the backend-chosen provider ([MapTileTemplate]): fills the Leaflet template's placeholders in any
 * order (`{z}/{x}/{y}`, `{z}/{y}/{x}`, `{-y}`, `{s}`, `{r}`), https only (the template was validated), 256 px tiles up to the
 * provider's max zoom. Polite by policy: at most [MAX_CONCURRENT] downloads, no bulk or preventive downloads, and a meaningful
 * User-Agent (the app's package name, set on osmdroid's `Configuration` by [ItineraryMap]).
 */
internal class ConfigTileSource(
    private val tiles: MapTileTemplate,
) : OnlineTileSourceBase(
        tiles.sourceName,
        MIN_ZOOM,
        tiles.maxZoom,
        TILE_SIZE_PX,
        IMAGE_ENDING,
        arrayOf(tiles.template),
        tiles.attributionText,
        TileSourcePolicy(
            MAX_CONCURRENT,
            TileSourcePolicy.FLAG_NO_BULK or TileSourcePolicy.FLAG_NO_PREVENTIVE or TileSourcePolicy.FLAG_USER_AGENT_MEANINGFUL,
        ),
    ) {
    override fun getTileURLString(pMapTileIndex: Long): String =
        tiles.url(MapTileIndex.getZoom(pMapTileIndex), MapTileIndex.getX(pMapTileIndex), MapTileIndex.getY(pMapTileIndex))

    companion object {
        private const val MIN_ZOOM = 0
        private const val TILE_SIZE_PX = 256
        private const val IMAGE_ENDING = ".png"
        private const val MAX_CONCURRENT = 2

        /** The provider's tile source, or OpenStreetMap (today's tiles) when the backend sent no usable `map` block. */
        fun of(tiles: MapTileTemplate?): ITileSource = if (tiles == null) TileSourceFactory.MAPNIK else ConfigTileSource(tiles)
    }
}
