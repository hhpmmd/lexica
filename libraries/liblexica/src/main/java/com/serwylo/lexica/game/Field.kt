package com.serwylo.lexica.game

class Field() {
    private var value: String? = null
        set(value) {
            if (field != null) {
                throw Exception("This Field already has a value")
            } else {
                field = value
            }
        }
    var longing: Longing? = null

    var neighbours: MutableList<Field> = mutableListOf()

    fun setValue(newValue: String, newLonging: Longing?) {
        value = newValue
        longing = newLonging

        for (neighbour in neighbours) {
            neighbour.receiveNeighbourActivity(value!!)

            // check if the existing neighbours already fulfill the longing
            if (longing != null && neighbour.value != null && neighbour.value!! in longing!!.subjects) {
                longing = null;
            }
        }
    }

    fun longingsFromNeighbours() : AccumulatedLongings {
        return AccumulatedLongings(neighbours.map { it.longing }.union(setOf(longing)).filterNotNull())
    }

    fun getValue(): String {
        return value ?: throw Exception("This Field has no value")
    }

    fun receiveNeighbourActivity(newNeighbour: String) {
        // if a neighbour fullfills the longing, remove it completely!
        if (longing != null && newNeighbour in longing!!.subjects) {
            longing = null;
        }
    }

    companion object {
        fun generateConnectedField(width: Int, height: Int): Array<Field> {
            val fields = Array<Field>(width*height) { Field() }

            for (i in fields.indices) {
                val x = i % width
                val y = i.div(height)

                for (dx in listOf(-1, 0, +1)) {
                    val xn = x + dx
                    if (xn < 0 || xn > width-1) continue

                    for (dy in listOf(-1, 0, +1)) {
                        val yn = y + dy
                        if (yn < 0 || yn > height-1 || (dy == 0 && dx == 0)) continue

                        fields[i].neighbours.add(fields[width*yn + xn])

                    }

                }
            }
            return fields
        }
    }

}

class Longing(private val totalPower: Int, val subjects: Set<String>, val priority: Double = 0.33) {
    override fun toString(): String {
        return "$subjects <$totalPower>"
    }

    fun getPower(): Int {
        return if (subjects.isNotEmpty()) {
            totalPower
        } else {
            0
        }
    }
}

class AccumulatedLongings(val longings: List<Longing>) {
    fun getMaxPriority(): Double = longings.maxOfOrNull { it.priority } ?: 0.0

    fun topPriorityLongings(): List<Longing> = longings.filter { it.priority == getMaxPriority() }

    fun sumOfPower() = topPriorityLongings().sumOf { it.getPower() }
    fun powerOfLetter(letter: String) = topPriorityLongings()
            .filter { it.subjects.contains(letter) }
            .sumOf { it.getPower().toDouble().div(it.subjects.size) }

    fun powerOfLetters(): Map<String, Double> = topPriorityLongings().map { it.subjects }.flatten()
            .associateWith { powerOfLetter(it) }
}
