package org.autojs.plugin.explorer.api

/**
 * v28. Action ids the host dispatches to a command of its own when an action is declared with
 * [ExplorerActionValues.PRESENTATION_HOST_ENGINE]; the id names the host command. Each command is accepted only
 * from the package the host ties it to (the package that provides its engine). A host that does not know an id
 * leaves out that action alone; the other actions of the catalog stay.
 */
object ExplorerActionHostEngineIds {
    /** Runs the selected script file, or project directory, with the AutoJs4 engine of AutoJs4 Runtime. */
    const val AUTOJS4_RUN = "autojs4-run"

    /** Runs the selected script file, or project directory, with AutoJs6 and AutoJs4 and compares the results. */
    const val AUTOJS4_COMPARE = "autojs4-compare"

    /**
     * Makes a searchable copy of the selected PDF: the host recognizes the pages without text with an OCR plugin and
     * has the plugin write the results as an invisible text layer (`pdf.makeSearchable`). Accepted only from the
     * official 3-Paper PDF plugin, for one PDF file (3-Paper PDF roadmap D67, P6.11).
     */
    const val PDF_MAKE_SEARCHABLE = "pdf-make-searchable"
}
