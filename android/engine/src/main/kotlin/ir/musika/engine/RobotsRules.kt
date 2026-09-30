package ir.musika.engine

/** Conservative robots subset. Complex rules cause the source to require manual review. */
class RobotsRules private constructor(private val rules: List<Pair<String,Boolean>>, val needsReview: Boolean) {
    fun allows(pathAndQuery: String): Boolean {
        if (needsReview) return false
        return rules.filter { it.first.isNotEmpty() && pathAndQuery.startsWith(it.first) }
            .sortedWith(compareByDescending<Pair<String,Boolean>> { it.first.length }.thenByDescending { it.second })
            .firstOrNull()?.second ?: true
    }
    companion object {
        fun parse(text: String): RobotsRules {
            val groups = mutableListOf<Pair<MutableList<String>,MutableList<Pair<String,Boolean>>>>()
            var agents = mutableListOf<String>(); var rules = mutableListOf<Pair<String,Boolean>>()
            for (line in text.lineSequence()) {
                val parts = line.substringBefore('#').split(':', limit=2)
                if (parts.size != 2) continue
                val key=parts[0].trim().lowercase(); val value=parts[1].trim()
                if (key == "user-agent") {
                    if (rules.isNotEmpty()) { groups.add(agents to rules); agents= mutableListOf(); rules= mutableListOf() }
                    agents.add(value.lowercase())
                } else if (key in setOf("allow", "disallow")) rules.add(value to (key=="allow"))
            }
            groups.add(agents to rules)
            val specific=groups.filter { it.first.any { name -> name == "musika" } }
            val selected=(if(specific.isNotEmpty()) specific else groups.filter { "*" in it.first }).flatMap { it.second }
            return RobotsRules(selected, selected.any { '*' in it.first || '$' in it.first })
        }
    }
}
