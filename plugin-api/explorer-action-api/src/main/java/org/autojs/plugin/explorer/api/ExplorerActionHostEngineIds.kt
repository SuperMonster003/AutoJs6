package org.autojs.plugin.explorer.api

/**
 * v28. Action ids the host dispatches to its own script engine when an action is declared with
 * [ExplorerActionValues.PRESENTATION_HOST_ENGINE]; the id names the host command. Each command is accepted only
 * from the package that provides its engine.
 */
object ExplorerActionHostEngineIds {
    /** Runs the selected script file, or project directory, with the AutoJs4 engine of AutoJs4 Runtime. */
    const val AUTOJS4_RUN = "autojs4-run"

    /** Runs the selected script file, or project directory, with AutoJs6 and AutoJs4 and compares the results. */
    const val AUTOJS4_COMPARE = "autojs4-compare"
}
