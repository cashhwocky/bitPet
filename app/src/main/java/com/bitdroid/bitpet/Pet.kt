package com.bitdroid.bitpet

import android.content.Context
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

enum class Species(val label: String, val blurb: String) {
    CAT("Cat", "Independent, picky, hates baths."),
    VEE("Vee Cat", "bitDroid's mascot cat. Loves cookies."),
    FOX("Fox", "Hyper. Needs lots of play."),
    BUNNY("Bunny", "Eats a lot, poops a lot."),
    PUPPY("Puppy", "Needy. Gets lonely fast."),
    AXOLOTL("Axolotl", "Gets thirsty really fast."),
    GHOST("Ghost", "Low maintenance... mostly bored."),
    DRAGON("Dragon", "Always hungry. Tough to kill."),
    BLOB("Slime", "Gets dirty instantly."),
}

enum class Coat(val label: String) { ORANGE("Orange"), BLACK("Black"), GRAY("Gray"), WHITE("White"), CALICO("Calico") }

enum class Mood { HAPPY, LOVED, SLEEPING, SAD, SICK, GRUMPY, EATING, GONE }

/** Per-species tuning. Multipliers on base drain rates. */
data class Traits(
    val hunger: Float = 1f, val thirst: Float = 1f, val boredom: Float = 1f,
    val tire: Float = 1f, val mess: Float = 1f, val toughness: Float = 1f, val hatesBath: Boolean = false,
)

fun Species.traits(): Traits = when (this) {
    Species.CAT -> Traits(hatesBath = true)
    Species.VEE -> Traits(boredom = 1.1f, hatesBath = true)
    Species.FOX -> Traits(boredom = 1.6f, tire = 1.2f)
    Species.BUNNY -> Traits(hunger = 1.4f, mess = 1.6f)
    Species.PUPPY -> Traits(boredom = 1.4f, mess = 1.2f)
    Species.AXOLOTL -> Traits(thirst = 1.8f, boredom = 0.8f)
    Species.GHOST -> Traits(hunger = 0.5f, thirst = 0.4f, boredom = 1.8f, mess = 0.3f)
    Species.DRAGON -> Traits(hunger = 1.7f, toughness = 1.6f, mess = 1.1f)
    Species.BLOB -> Traits(mess = 2.0f, thirst = 1.2f)
}

class PetState {
    var adopted = false
    var hard = false      // realistic mode; easy by default
    var ranAway = false
    var species = Species.CAT
    var coat = Coat.ORANGE
    var name = "Mochi"
    var born = 0L
    var lastSim = 0L

    // 0..100
    var food = 80f
    var water = 80f
    var joy = 80f
    var energy = 80f
    var clean = 90f
    var health = 100f
    var affection = 0

    var stomach = 0f      // undigested food -> poop
    var digested = 0f
    var poops = 0
    var treats = 0f       // recent treats, decays
    var sick = false
    var asleep = false
    var lightsOff = false
    var lastCuddle = 0L
    var lastEvent = ""
    var lastEventAt = 0L
    var lastNotify = 0L
    var lastEatAt = 0L

    val ageDays: Int get() = if (born == 0L) 0 else ((System.currentTimeMillis() - born) / 86_400_000L).toInt()
}

object PetStore {
    private const val P = "pet"

    fun load(ctx: Context): PetState {
        val p = ctx.getSharedPreferences(P, Context.MODE_PRIVATE)
        return PetState().apply {
            adopted = p.getBoolean("adopted", false)
            hard = p.getBoolean("hard", false)
            ranAway = p.getBoolean("ranAway", false)
            species = runCatching { Species.valueOf(p.getString("species", "CAT")!!) }.getOrDefault(Species.CAT)
            coat = runCatching { Coat.valueOf(p.getString("coat", "ORANGE")!!) }.getOrDefault(Coat.ORANGE)
            name = p.getString("name", "Mochi") ?: "Mochi"
            born = p.getLong("born", 0L)
            lastSim = p.getLong("lastSim", 0L)
            food = p.getFloat("food", 80f); water = p.getFloat("water", 80f); joy = p.getFloat("fun", 80f)
            energy = p.getFloat("energy", 80f); clean = p.getFloat("clean", 90f); health = p.getFloat("health", 100f)
            affection = p.getInt("affection", 0)
            stomach = p.getFloat("stomach", 0f); digested = p.getFloat("digested", 0f); poops = p.getInt("poops", 0); treats = p.getFloat("treats", 0f)
            sick = p.getBoolean("sick", false); asleep = p.getBoolean("asleep", false); lightsOff = p.getBoolean("lightsOff", false)
            lastCuddle = p.getLong("lastCuddle", 0L)
            lastEvent = p.getString("lastEvent", "") ?: ""
            lastEventAt = p.getLong("lastEventAt", 0L)
            lastNotify = p.getLong("lastNotify", 0L)
            lastEatAt = p.getLong("lastEatAt", 0L)
        }
    }

    fun save(ctx: Context, s: PetState) {
        ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().apply {
            putBoolean("adopted", s.adopted); putBoolean("hard", s.hard); putBoolean("ranAway", s.ranAway)
            putString("species", s.species.name); putString("coat", s.coat.name); putString("name", s.name)
            putLong("born", s.born); putLong("lastSim", s.lastSim)
            putFloat("food", s.food); putFloat("water", s.water); putFloat("fun", s.joy)
            putFloat("energy", s.energy); putFloat("clean", s.clean); putFloat("health", s.health)
            putInt("affection", s.affection)
            putFloat("stomach", s.stomach); putFloat("digested", s.digested); putInt("poops", s.poops); putFloat("treats", s.treats)
            putBoolean("sick", s.sick); putBoolean("asleep", s.asleep); putBoolean("lightsOff", s.lightsOff)
            putLong("lastCuddle", s.lastCuddle)
            putString("lastEvent", s.lastEvent); putLong("lastEventAt", s.lastEventAt)
            putLong("lastNotify", s.lastNotify); putLong("lastEatAt", s.lastEatAt)
        }.apply()
    }

    /** Load, catch up the simulation to now, save. */
    fun fresh(ctx: Context): PetState {
        val s = load(ctx)
        Sim.catchUp(s, System.currentTimeMillis())
        save(ctx, s)
        return s
    }

    fun adopt(ctx: Context, species: Species, coat: Coat, name: String) {
        val now = System.currentTimeMillis()
        val keepHard = load(ctx).hard
        val s = PetState().apply {
            hard = keepHard
            adopted = true; this.species = species; this.coat = coat
            this.name = name.trim().ifEmpty { "Mochi" }.take(16)
            born = now; lastSim = now
            lastEvent = "${this.name} came home! Take good care of them."; lastEventAt = now
        }
        save(ctx, s)
    }
}

object Sim {
    fun isNight(t: Long): Boolean {
        val h = Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.HOUR_OF_DAY)
        return h >= 22 || h < 7
    }

    private fun hourOf(t: Long) = Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.HOUR_OF_DAY)

    /** Steps the world forward minute by minute (capped to 14 days). */
    fun catchUp(s: PetState, now: Long) {
        if (!s.adopted || s.ranAway) { s.lastSim = now; return }
        if (s.lastSim == 0L) s.lastSim = now
        var t = s.lastSim
        val start = max(t, now - 14L * 86_400_000L)
        t = start
        val stepMs = 60_000L
        while (t + stepMs <= now) {
            step(s, t, 1f / 60f)
            t += stepMs
            if (s.ranAway) break
        }
        s.lastSim = if (s.ranAway) now else t
    }

    private fun clamp(v: Float) = min(100f, max(0f, v))

    /** dt in hours. Rates are "points per hour". */
    private fun step(s: PetState, t: Long, realDt: Float) {
        val tr = s.species.traits()
        // easy mode: everything drains ~2.5x slower
        val dt = if (s.hard) realDt else realDt * 0.4f
        val night = isNight(t)
        val r = Random(t xor s.born)

        if (s.asleep) {
            s.food -= 5f * tr.hunger * dt
            s.water -= 7f * tr.thirst * dt
            s.joy -= 2f * tr.boredom * dt
            s.energy += (if (s.lightsOff) 16f else 7f) * realDt
            // wakes up on its own
            val h = hourOf(t)
            if (s.energy >= 100f && (!night || h in 7..9)) { s.asleep = false; event(s, t, "${s.name} woke up.") }
            if (s.food <= 0f || s.water <= 0f) { s.asleep = false; event(s, t, "${s.name} woke up starving.") }
        } else {
            s.food -= 12f * tr.hunger * dt
            s.water -= 16f * tr.thirst * dt
            s.joy -= 9f * tr.boredom * dt
            s.energy -= 6f * tr.tire * dt
            if (night) {
                s.energy -= 6f * dt                     // up past bedtime
                if (!s.lightsOff) s.joy -= 3f * dt     // cranky
            }
            if (s.energy <= 3f) { s.asleep = true; event(s, t, "${s.name} collapsed from exhaustion.") }
        }

        // digestion -> poop
        if (s.stomach > 0f) {
            val d = min(s.stomach, 9f * dt)
            s.stomach -= d
            s.digested += d
        }
        if (s.digested >= 30f / tr.mess) {
            s.digested = 0f
            if (s.poops < 5) { s.poops++; event(s, t, "${s.name} pooped. Clean it up!") }
        }
        s.clean -= (3f + 6f * s.poops) * tr.mess * dt
        s.treats = max(0f, s.treats - 0.5f * dt)

        // getting sick (rolled per minute; numbers are per-hour chances)
        if (!s.sick) {
            var risk = 0f
            if (s.clean < 25f) risk += 0.06f
            if (s.poops >= 3) risk += 0.06f
            if (s.food <= 0f || s.water <= 0f) risk += 0.05f
            if (s.energy < 10f) risk += 0.03f
            if (s.treats > 3f && s.hard) risk += 0.08f
            if (!s.hard) risk *= 0.3f
            if (risk > 0f && r.nextFloat() < risk * dt / tr.toughness) {
                s.sick = true; event(s, t, "${s.name} got sick. They need medicine.")
            }
        } else {
            s.joy -= 3f * dt
            s.energy -= 2f * dt
        }

        s.food = clamp(s.food); s.water = clamp(s.water); s.joy = clamp(s.joy)
        s.energy = clamp(s.energy); s.clean = clamp(s.clean)

        // health
        var dmg = 0f
        if (s.food <= 0f) dmg += 7f
        if (s.water <= 0f) dmg += 9f
        if (s.sick) dmg += 3f
        if (s.clean <= 0f) dmg += 2f
        if (s.energy <= 0f) dmg += 2f
        if (s.joy <= 0f) dmg += 1.5f
        if (!s.hard) dmg *= 0.5f
        if (dmg > 0f) s.health -= dmg / tr.toughness * dt
        else if (!s.sick && s.food > 40f && s.water > 40f && s.clean > 40f) s.health += 2f * dt
        s.health = clamp(s.health)

        // easy mode: they never leave, just get really sad
        if (!s.hard && s.health < 10f) s.health = 10f
        // neglected long enough: they leave
        if (s.hard && s.health <= 0f) {
            s.ranAway = true
            s.asleep = false
            event(s, t, "${s.name} ran away. They weren't taken care of.")
        }
    }

    private fun event(s: PetState, t: Long, msg: String) { s.lastEvent = msg; s.lastEventAt = t }

    // ---------- Actions (return the line to show) ----------

    fun feed(s: PetState): String {
        if (s.asleep) return "${s.name} is asleep. Let them rest."
        val now = System.currentTimeMillis()
        if (s.food >= 92f) {
            if (!s.hard) return "${s.name} is full. They'll eat later."
            s.stomach += 35f; s.clean -= 10f; s.joy -= 5f
            if (Random.nextFloat() < 0.4f) { s.sick = true; return "Too much! ${s.name} threw up and feels sick." }
            return "${s.name} is stuffed and threw up a little. Don't overfeed."
        }
        s.food = min(100f, s.food + 30f); s.stomach += 25f; s.lastEatAt = now
        return "${s.name} gobbled up the food."
    }

    fun treat(s: PetState): String {
        if (s.asleep) return "${s.name} is asleep."
        if (s.sick) return "${s.name} doesn't want treats while sick."
        s.treats += 1f; s.food = min(100f, s.food + 6f); s.joy = min(100f, s.joy + 15f); s.stomach += 10f
        s.affection += 1
        return if (s.treats > 3f && s.hard) "${s.name} loved it, but too many treats will make them sick." else "${s.name} loved the treat!"
    }

    fun water(s: PetState): String {
        if (s.asleep) return "${s.name} is asleep."
        if (s.water >= 95f) return "${s.name} isn't thirsty."
        s.water = min(100f, s.water + 40f)
        return "${s.name} drank some water."
    }

    fun play(s: PetState): String {
        if (s.asleep) return "${s.name} is asleep. Don't wake them."
        if (s.sick) return "${s.name} is too sick to play."
        if (s.energy < 15f) return "${s.name} is too tired to play. Put them to bed."
        if (s.food < 10f || s.water < 10f) return "${s.name} is too hungry to play."
        s.joy = min(100f, s.joy + 25f); s.energy -= 15f; s.food -= 5f; s.water -= 8f; s.clean -= 6f
        s.affection += 1
        clampAll(s)
        return "You played with ${s.name}!"
    }

    fun cuddle(s: PetState): String {
        val now = System.currentTimeMillis()
        if (s.asleep) { s.asleep = false; s.joy = max(0f, s.joy - 10f); return "You woke ${s.name} up. They're grumpy." }
        val sinceMin = (now - s.lastCuddle) / 60_000f
        s.lastCuddle = now
        if (sinceMin < 1f) return "${s.name} wants some space."
        s.joy = min(100f, s.joy + 6f); s.affection += 1
        return if (s.affection % 25 == 0) "${s.name} really loves you. (${s.affection}♥)" else "${s.name} purrs happily."
    }

    fun cleanPoop(s: PetState): String {
        if (s.poops == 0) return "Nothing to clean."
        val n = s.poops; s.poops = 0; s.clean = min(100f, s.clean + 5f * n)
        return "Cleaned up $n mess${if (n > 1) "es" else ""}."
    }

    fun bath(s: PetState): String {
        if (s.asleep) return "${s.name} is asleep."
        val hates = s.species.traits().hatesBath
        s.clean = 100f
        if (hates) { s.joy = max(0f, s.joy - 20f); return "${s.name} is clean but furious about the bath." }
        s.joy = max(0f, s.joy - 5f)
        return "${s.name} is squeaky clean."
    }

    fun lights(s: PetState): String {
        val now = System.currentTimeMillis()
        if (!s.lightsOff) {
            if (s.energy > 75f && !isNight(now)) return "${s.name} isn't tired yet."
            s.lightsOff = true; s.asleep = true
            return "Lights off. ${s.name} is going to sleep."
        }
        s.lightsOff = false
        if (s.asleep && s.energy < 70f) { s.asleep = false; s.joy = max(0f, s.joy - 10f); return "Lights on. ${s.name} woke up cranky." }
        s.asleep = false
        return "Lights on. Good morning, ${s.name}!"
    }

    fun medicine(s: PetState): String {
        if (!s.sick && !s.hard) return "${s.name} isn't sick."
        if (!s.sick) { s.health = max(0f, s.health - 10f); return "${s.name} wasn't sick. Medicine made them feel worse." }
        return if (!s.hard || Random.nextFloat() < 0.75f) {
            s.sick = false; s.health = min(100f, s.health + 10f); "${s.name} feels better!"
        } else {
            s.joy = max(0f, s.joy - 5f); "${s.name} spat the medicine out. Try again."
        }
    }

    private fun clampAll(s: PetState) {
        s.food = clamp(s.food); s.water = clamp(s.water); s.joy = clamp(s.joy)
        s.energy = clamp(s.energy); s.clean = clamp(s.clean); s.health = clamp(s.health)
    }

    // ---------- What they feel / what they need ----------

    fun mood(s: PetState, now: Long = System.currentTimeMillis()): Mood = when {
        s.ranAway -> Mood.GONE
        s.asleep -> Mood.SLEEPING
        s.sick -> Mood.SICK
        now - s.lastEatAt < 60_000L -> Mood.EATING
        s.food < 25f || s.water < 25f || s.joy < 25f || s.clean < 20f || s.health < 40f -> Mood.SAD
        isNight(now) && !s.lightsOff -> Mood.GRUMPY
        now - s.lastCuddle < 90_000L || (s.joy > 80f && s.affection > 10) -> Mood.LOVED
        else -> Mood.HAPPY
    }

    /** Ordered list of (need, urgent). */
    fun needs(s: PetState, now: Long = System.currentTimeMillis()): List<Pair<String, Boolean>> {
        if (s.ranAway) return listOf("Adopt again in bitPet" to true)
        val out = mutableListOf<Pair<String, Boolean>>()
        if (s.sick) out += "Give medicine" to true
        if (s.water < 20f) out += "Give water NOW" to true else if (s.water < 45f) out += "Give water" to false
        if (s.food < 20f) out += "Feed NOW" to true else if (s.food < 45f) out += "Feed" to false
        if (s.poops >= 3) out += "Clean up poop" to true else if (s.poops > 0) out += "Clean up poop" to false
        if (s.clean < 25f) out += "Give a bath" to true else if (s.clean < 45f) out += "Give a bath" to false
        if (!s.asleep) {
            if (s.energy < 20f) out += "Put to bed" to true
            else if (isNight(now) && !s.lightsOff) out += "Turn off the lights" to false
            if (s.joy < 25f) out += "Play" to true else if (s.joy < 45f) out += "Play" to false
        }
        return out.sortedByDescending { it.second }
    }

    fun feeling(s: PetState, now: Long = System.currentTimeMillis()): String {
        val n = s.name
        return when {
            s.ranAway -> "$n ran away 💔"
            s.asleep -> if (s.sick) "$n is sleeping it off 🤒" else "$n is sleeping 💤"
            s.sick -> "$n feels sick 🤒"
            s.health < 30f -> "$n is in really bad shape"
            s.water < 20f -> "$n is so thirsty"
            s.food < 20f -> "$n is starving"
            s.poops >= 3 -> "$n's space is gross"
            s.clean < 25f -> "$n is stinky"
            s.energy < 20f -> "$n is exhausted"
            s.joy < 25f -> "$n is lonely and bored"
            isNight(now) && !s.lightsOff -> "$n can't sleep, the lights are on"
            s.food < 45f -> "$n is getting hungry"
            s.water < 45f -> "$n is getting thirsty"
            s.joy > 85f && s.affection > 10 -> "$n loves you ♥"
            else -> "$n is happy"
        }
    }
}
