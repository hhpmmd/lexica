package com.serwylo.lexica.language

import com.serwylo.lexica.game.Board
import com.serwylo.lexica.game.FourByFourBoard
import com.serwylo.lexica.lang.Language
import com.serwylo.lexica.trie.util.LetterFrequency
import java.io.File
import java.lang.Float.max
import java.util.Random

class TransitionBasedSearch() : BoardGenParameterSearch() {
    val NUM_ITERATIONS = 1000
    val NUM_GENES = 20
    val genomePool = mutableListOf<VectorGenome>()

    lateinit var letterFrequencies: LetterFrequency
    lateinit var averageGenome: VectorGenome
    lateinit var listOfSymbols: List<String>

    override fun numRuns(): Int {
        return 1;
    }

    override fun singleRun(trieDir: File, dictionaryDir: File, outputDir: File?, language: Language): GenomeBase {
        letterFrequencies = getLetterFrequencies(dictionaryDir, language, 6)
        listOfSymbols = letterFrequencies.letters.sorted()
        averageGenome = calcAverageGenome(trieDir, language)

        for (i in 0 until NUM_GENES) {
            val g = averageGenome.copy()
            g.mutateBaseVector()
            genomePool.add(g)
        }

        sortInPlaceByFitness(genomePool)

        for (i in 0 until NUM_ITERATIONS) {
            val lastWinner = genomePool.last().copy()
            genomePool.clear()

            for (i in 0 until NUM_GENES) {
                val g = lastWinner.copy()
                g.mutateBaseVector()
                genomePool.add(g)
            }

            sortInPlaceByFitness(genomePool)

            println("" + i + ": " + genomePool.last().getFitness())

        }

        println(genomePool.first().getFitness())
        println(genomePool.last().getFitness())

//        averageGenome.generate4x4Board()

        return genomePool.last()
    }

    fun calcAverageGenome(trieDir: File, language: Language) : VectorGenome {
        val totalNumber = listOfSymbols.sumBy { letterFrequencies.getTotalCountForLetter(it) }
        val baseVector: FloatArray = listOfSymbols.mapIndexed{idx, _ ->  letterFrequencies.getTotalCountForLetter(listOfSymbols[idx]).div(totalNumber.toFloat()) }.toFloatArray()

        val neighbourhoodVectors : Map<String, FloatArray> = listOfSymbols.associateWith {
            strA ->
            listOfSymbols.map { strB -> letterFrequencies.getNormedTransitionValue(strA, strB) }
                    .let { it.map { v ->  v / it.sum() }.toFloatArray()

        } }

        return VectorGenome(listOfSymbols, baseVector, neighbourhoodVectors, trieDir, language)
    }

}

class VectorGenome(val listOfSymbols: List<String>, var baseVector: FloatArray, val neighbourhoodVectors: Map<String, FloatArray>,
                    trieDir: File, language: Language) : GenomeBase(trieDir, language){

    fun copy(): VectorGenome {
        return VectorGenome(listOfSymbols, baseVector, neighbourhoodVectors, trieDir, language)
    }

    fun mutateBaseVector() {
        baseVector = baseVector.map { v -> max(0.0f, v + 0.1f * Random().nextGaussian().toFloat()) }.toFloatArray()
    }

    override fun writeToFile(language: Language, outputDir: File) {
//        TODO("Not yet implemented")
    }

    override fun generate4x4Board(): Board {
        val fields = Array<Field>(16) { Field() }

        for (i in fields.indices) {
            val x = i % 4
            val y = i.div(4)

            for (dx in listOf(-1, 0, +1)) {
                val xn = x + dx
                if (xn < 0 || xn > 3) continue

                for (dy in listOf(-1, 0, +1)) {
                    val yn = y + dy
                    if (yn < 0 || yn > 3 || (dy == 0 && dx == 0)) continue

//                    println(i.toString() + ": " + (4*yn + xn) + " (" + xn + ", " + yn + ")")
                    fields[i].neighbours.add(fields[4*yn + xn])

                }

            }
        }

        for (i in fields.indices.shuffled()) {
            fields[i].drawValue(listOfSymbols, baseVector)
        }

        return FourByFourBoard(fields.map { it.getValue() }.toTypedArray())
    }

}

class Field() {
    private var value: String? = null
        set(value) {
            if (field != null) {
                throw Exception("This Field already has a value")
            } else {
                field = value
            }
        }
    var neighbours: MutableList<Field> = mutableListOf()

    fun drawValue(listOfSymbols: List<String>, baseVector: FloatArray) {
        if (value != null) {
            throw Exception("This Field already has a value")
        }

        value = listOfSymbols[selectIndexWeighted(baseVector)]

        for (neighbour in neighbours) {
            neighbour.receiveNeighbourActivity(value!!)
        }
    }

    fun getValue(): String {
        return value ?: throw Exception("This Field has no value")
    }

    fun receiveNeighbourActivity(newNeighbour: String) {
//        println("Received Neighbour Activity: $newNeighbour")

    }

}

fun selectIndexWeighted(vector: FloatArray): Int {
    val selection: Double = Math.random() * vector.sum()

    var tally = 0.0
    for (idx in vector.indices) {
        tally += vector[idx]
        if (tally > selection) {
            return idx
        }
    }
    return vector.indices.last
}