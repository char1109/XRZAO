package com.chaer.rumeng.domain

data class SystemInfo(val role: String = "", val npc: String = "", val task: String = "")
data class Choice(val label: String, val target: String, val affinityDelta: Int = 0)
data class SceneObject(val id:String,val name:String,val model:String,val position:CardPosition,val anchor:String,
    val sizeMeters:Float,val yawDegrees:Float,val interaction:String,val target:String?)
data class Node(val id: String, val title: String, val video: String, val system: SystemInfo = SystemInfo(), val choices: List<Choice> = emptyList(), val objects:List<SceneObject> = emptyList())
data class Story(val id: String, val title: String, val entry: String, val nodes: List<Node>, val testMode: Boolean = false, val projection: String = "180-eq", val eyes: String = "mono")
enum class Phase { CONFIRM, PLAYING, CHOOSING, ENDING, ERROR, CLOSED }

/** Pure state machine. Native media and Spatial UI adapters call these transitions. */
class StorySession(val story: Story) {
    var phase = Phase.CONFIRM; private set
    var current: Node? = null; private set
    private val values = mutableMapOf<String, Int>()
    val affinity: Map<String, Int> get() = values.toMap()
    init {
        require(story.nodes.map { it.id }.distinct().size == story.nodes.size)
        require(story.nodes.any { it.id == story.entry })
        require(story.nodes.all { n -> n.choices.all { c -> story.nodes.any { it.id == c.target } && c.affinityDelta in -30..30 } })
    }
    fun confirm() { check(phase == Phase.CONFIRM); enter(story.entry) }
    fun videoEnded() {
        check(phase == Phase.PLAYING)
        val node = checkNotNull(current)
        if (story.testMode && story.nodes.size == 2 && node.id == story.nodes[0].id) enter(story.nodes[1].id)
        else phase = if (node.choices.isEmpty()) Phase.ENDING else Phase.CHOOSING
    }
    fun choose(index: Int) {
        check(phase == Phase.CHOOSING)
        val node = checkNotNull(current)
        val choice = node.choices[index]
        if (node.system.npc.isNotBlank()) values[node.system.npc] = ((values[node.system.npc] ?: 50) + choice.affinityDelta).coerceIn(0, 100)
        enter(choice.target)
    }
    fun fail() { if (phase != Phase.CLOSED) phase = Phase.ERROR }
    fun restart() { check(phase == Phase.ENDING || phase == Phase.CHOOSING); values.clear(); enter(story.entry) }
    fun displayedVideo(): String? = when(phase) {
        Phase.PLAYING, Phase.CHOOSING, Phase.ENDING -> current?.video
        else -> null
    }
    fun close() { phase = Phase.CLOSED }
    private fun enter(id: String) { current = story.nodes.first { it.id == id }; phase = Phase.PLAYING }
}
