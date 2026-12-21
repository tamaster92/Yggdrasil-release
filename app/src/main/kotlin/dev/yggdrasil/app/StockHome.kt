package dev.yggdrasil.app

/**
 * Finds the stock launcher's second-screen home task left under ours, from `am stack list`.
 *
 * Android starts that stock home on the bottom screen when nothing else is there (at boot, or after Yggdrasil was stopped),
 * and it stays in the same home stack beneath Yggdrasil. When Yggdrasil is then closed it is the next task up, so the stock
 * launcher shows until Home is pressed. With that task gone, closing Yggdrasil makes Android start the Home app, which is us.
 */
object StockHome {
    /** A home stack holding a stock task. [ownTask] says whether one of ours is in the same stack, which removing it also closes. */
    data class Plan(val root: Int, val displayId: Int, val ownTask: Boolean)

    private val rootLine = Regex("""^RootTask id=(\d+) .*displayId=(\d+)""")
    private val taskLine = Regex("""^\s+taskId=\d+: ([\w.]+)/([\w.$]+)""")

    fun plans(stackList: String, ownPackage: String): List<Plan> {
        val plans = mutableListOf<Plan>()
        var root = -1
        var display = -1
        var tasks = mutableListOf<Pair<String, String>>()

        fun finish() {
            plan(root, display, tasks, ownPackage)?.let(plans::add)
        }
        stackList.lineSequence().forEach { line ->
            val start = rootLine.find(line)
            if (start != null) {
                finish()
                root = start.groupValues[1].toInt()
                display = start.groupValues[2].toInt()
                tasks = mutableListOf()
            } else {
                taskLine.find(line)?.let { tasks += it.groupValues[1] to it.groupValues[2] }
            }
        }
        finish()
        return plans
    }

    /** Only a stack of nothing but stock second-screen homes and our own tasks is touched, and never the main screen's. */
    private fun plan(root: Int, display: Int, tasks: List<Pair<String, String>>, ownPackage: String): Plan? {
        if (root < 0 || display <= 0) return null
        val others = tasks.filter { it.first != ownPackage }
        val stock = others.filter { it.second.contains("SecondaryDisplay") }
        val onlyStockAndUs = stock.isNotEmpty() && stock.size == others.size
        return if (onlyStockAndUs) Plan(root, display, tasks.any { it.first == ownPackage }) else null
    }
}
