package com.thomasgleiforst.androidgame.hillrider

import com.thomasgleiforst.androidgame.common.KeyValueStore

/** Hill Rider's wallet, upgrades and unlocked parts, persisted in [store]. */
class Garage(private val store: KeyValueStore) {

    val coins get() = store.getInt(COINS, 0)

    fun level(upgrade: Upgrade) = store.getInt("upgrade_${upgrade.name}", 0)
    fun owns(body: Body) = body.price == 0 || store.getInt("body_${body.name}", 0) == 1
    fun owns(tire: Tire) = tire.price == 0 || store.getInt("tire_${tire.name}", 0) == 1

    val body get() = Body.entries.getOrElse(store.getInt(BODY, 0)) { Body.BUGGY }.takeIf { owns(it) } ?: Body.BUGGY
    val tire get() = Tire.entries.getOrElse(store.getInt(TIRE, 0)) { Tire.STANDARD }.takeIf { owns(it) } ?: Tire.STANDARD

    fun spec() = CarSpec.build(body, tire, Upgrade.entries.associateWith { level(it) })

    fun addCoins(amount: Int) {
        if (amount > 0) store.putInt(COINS, coins + amount)
    }

    /** Next level's price, or null when maxed out. */
    fun upgradePrice(upgrade: Upgrade): Int? =
        level(upgrade).takeIf { it < Upgrade.MAX_LEVEL }?.let { upgrade.price(it) }

    fun buyUpgrade(upgrade: Upgrade): Boolean {
        val price = upgradePrice(upgrade) ?: return false
        if (!spend(price)) return false
        store.putInt("upgrade_${upgrade.name}", level(upgrade) + 1)
        return true
    }

    /** Selects [body], buying it first if needed. Returns false if it can't be afforded. */
    fun choose(body: Body): Boolean {
        if (!owns(body)) {
            if (!spend(body.price)) return false
            store.putInt("body_${body.name}", 1)
        }
        store.putInt(BODY, body.ordinal)
        return true
    }

    fun choose(tire: Tire): Boolean {
        if (!owns(tire)) {
            if (!spend(tire.price)) return false
            store.putInt("tire_${tire.name}", 1)
        }
        store.putInt(TIRE, tire.ordinal)
        return true
    }

    private fun spend(price: Int): Boolean {
        if (coins < price) return false
        store.putInt(COINS, coins - price)
        return true
    }

    private companion object {
        const val COINS = "coins"
        const val BODY = "body"
        const val TIRE = "tire"
    }
}
