package io.github.mehulkumars.wearablefreedom

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.mehulkumars.wearablefreedom.auto.currentWorld
import io.github.mehulkumars.wearablefreedom.rules.CallRule
import io.github.mehulkumars.wearablefreedom.rules.under
import kotlinx.coroutines.launch

/** A tile next to Wi-Fi and Bluetooth that says who gets calls. A tap gives them to the next device. */
class CallsTile : TileService() {
    private val app get() = application as App

    override fun onStartListening() = show()

    override fun onClick() {
        val connected = app.paired.connected()
        app.setup.update { setup ->
            val waiting = setup.line.order.filter { it in connected && setup.line.ruleFor(it) == CallRule.IN_LINE }
            if (waiting.size < 2) return@update setup
            // The one in front goes behind the others that are here, so that tapping goes round.
            val rest = setup.line.order - waiting.first()
            val place = rest.indexOf(waiting.last()) + 1
            setup.copy(line = setup.line.copy(order = rest.take(place) + waiting.first() + rest.drop(place)))
        }
        app.scope.launch { app.keeper.apply() }
        show()
    }

    private fun show() {
        val tile = qsTile ?: return
        val world = currentWorld(app)
        val setup = app.setup.now
        val taker = setup.line.under(setup.rules, world).taker(world.connected)
        tile.label = getString(R.string.tile_label)
        tile.subtitle = taker?.let(app.runner.text()::name) ?: getString(R.string.tile_phone)
        tile.state = if (taker == null) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        tile.updateTile()
    }
}
