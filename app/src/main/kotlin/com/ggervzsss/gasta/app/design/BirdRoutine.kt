package com.ggervzsss.gasta.app.design

import kotlin.random.Random

/** Deal each idle action once before refilling. Carry recent history across refills.
 * Leave at least three quieter actions between trips along the header. */
internal class BirdRoutine(private val random: Random = Random.Default) {
    private val recent = ArrayDeque<BirdAction>()
    private val remaining = mutableListOf<BirdAction>()
    private val idle = BirdAction.entries - BirdAction.Greet

    init { remember(BirdAction.Flow) }

    fun remember(action: BirdAction) {
        recent.addLast(action)
        if (recent.size > 3) recent.removeFirst()
    }

    fun next(): BirdAction {
        fun eligible(action: BirdAction) = action !in recent &&
            (!action.travel || recent.none { it.travel })
        if (remaining.isEmpty()) remaining.addAll(idle)
        // If trips are all that remain, interleave a small gesture until one is eligible.
        val choices = remaining.filter(::eligible).ifEmpty { idle.filter(::eligible) }
        val action = choices.random(random)
        remaining.remove(action)
        remember(action)
        return action
    }

    private val walks = mutableListOf<WalkKind>()
    private var lastWalk: WalkKind? = null

    fun nextWalk(): BirdWalk {
        if (walks.isEmpty()) WalkKind.entries.forEach { kind -> repeat(kind.weight) { walks += kind } }
        // Reserve alternating slots if one kind would otherwise fill the end of the bag.
        val forced = walks.firstOrNull { kind -> walks.count { it == kind } * 2 > walks.size }
        val kind = forced ?: walks.filter { it != lastWalk }.random(random)
        walks.remove(kind)
        lastWalk = kind
        return BirdWalk(kind, random.nextInt(10, 15))
    }

    private var lastRequested: WalkKind? = null

    // A tap always brings rain on the way home. Shower and FindCoin share
    // the same outward gesture, so offer that choice just once.
    fun requestedWalk(): BirdWalk {
        val kind = WalkKind.entries.filter { it != WalkKind.Shower && it != lastRequested }.random(random)
        lastRequested = kind
        return BirdWalk(kind, random.nextInt(10, 15), shower = true)
    }

    fun tempo() = .88f + random.nextFloat() * .24f

    fun pauseAfter(action: BirdAction): Int = when {
        action.travel -> random.nextInt(3200, 5700)
        action == BirdAction.Blink -> random.nextInt(650, 2500)
        else -> random.nextInt(1300, 4400)
    }
}
