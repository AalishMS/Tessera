package com.aalish.tessera.widgets

import com.aalish.tessera.core.model.WidgetSpec
import com.aalish.tessera.widgets.home.homeWidgets
import com.aalish.tessera.widgets.time.timeWidgets
import com.aalish.tessera.widgets.world.worldWidgets

/** Every widget the app offers, in gallery order. */
object Registry {
    val all: List<WidgetSpec> by lazy { homeWidgets.take(1) + timeWidgets + worldWidgets + homeWidgets.drop(1) }
    private val byId by lazy { all.associateBy { it.id } }
    fun get(id: String): WidgetSpec = byId[id] ?: all.first()
    fun find(id: String): WidgetSpec? = byId[id]
}
