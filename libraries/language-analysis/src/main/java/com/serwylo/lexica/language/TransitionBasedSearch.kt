package com.serwylo.lexica.language

import com.serwylo.lexica.game.Board
import com.serwylo.lexica.game.CharProbGeneratorWithLongings
import com.serwylo.lexica.game.Longing
import com.serwylo.lexica.lang.Language
import com.serwylo.lexica.trie.util.LetterFrequency
import org.apache.commons.math3.stat.descriptive.SummaryStatistics
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileWriter
import java.io.IOException
import java.lang.Integer.max
import java.util.*
import kotlin.math.roundToInt
import kotlin.system.measureTimeMillis

class TransitionBasedSearch() : BoardGenParameterSearch() {
    private val genomePool = mutableListOf<GenomeWithLongings>()

    lateinit var letterFrequencies: LetterFrequency
    private lateinit var averageGenome: GenomeWithLongings
    lateinit var listOfSymbols: List<String>

    override fun numRuns(): Int {
        return 1;
    }

    override fun singleRun(trieDir: File, dictionaryDir: File, outputDir: File?, language: Language): GenomeBase {
        letterFrequencies = getLetterFrequencies(dictionaryDir, language, 6)
        listOfSymbols = letterFrequencies.letters.sorted()
//        averageGenome = calcAverageGenome(trieDir, language)
//        averageGenome =

        for (i in 0 until NUM_GENES*2) {
            genomePool.add(GenomeWithLongings.createRandom(trieDir, dictionaryDir, language))
        }

        val iterationTimeStats = SummaryStatistics()
        sortInPlaceByFitness(genomePool)

        var lastFitnessBestScore = -1.0

        for (i in 0 until NUM_ITERATIONS) {
            val populationScores: FloatArray = genomePool.map { it.getFitness().score.toFloat() }.toFloatArray()

            val newPool = mutableListOf<GenomeWithLongings>();

            // keep the best performers
            newPool.addAll(genomePool.takeLast(KEEP_BEST))

            while (newPool.size < NUM_GENES) {
                // 10% of the time throw in a new random genome to refresh the population.
                // TODO: do these 10% even matter really?
                if (Math.random() < 0.05) {
                    newPool.add(GenomeWithLongings.createRandom(trieDir, dictionaryDir, language))
                } else {
                    if (Math.random() < 0.60) {
                        // recombine
                        val mother = genomePool[selectIndexWeighted(populationScores)]
                        val father = genomePool[selectIndexWeighted(populationScores)]
                        newPool.add(mother.breedWith(dictionaryDir, father))
                    } else {
                        // mutate
                        val origin = genomePool[selectIndexWeighted(populationScores)]
                        newPool.add(origin.mutate(dictionaryDir))
                    }

                }
            }
            genomePool.clear()
            genomePool.addAll(newPool)


            iterationTimeStats.addValue(
                    measureTimeMillis { sortInPlaceByFitness(genomePool) }.toDouble()
            )

            val bestFitness = genomePool.last().getFitness()
            val bestFitnessScore = bestFitness.score
            if (bestFitnessScore != lastFitnessBestScore || (i+1) % 100 == 0) {
                lastFitnessBestScore = bestFitnessScore
                println("Iteration: ${i + 1} (${iterationTimeStats.mean.toInt()}ms)  (${bestFitness.getScore().toInt()}) (${bestFitness.getScoreOriginal().toInt()}) [$bestFitness]")
            }


        }

        println(genomePool.last().getFitness())


        return genomePool.last()
    }


    companion object {
        val NUM_ITERATIONS = 1000
        val NUM_GENES = 66
        val KEEP_BEST = NUM_GENES / 6;
    }

}



internal class GeneWithLongings(val letter: String, val occurrences: List<Int>, val longing: Longing) {
    var activeLonging: Boolean

    init {
        activeLonging = occurrences[0] < 100
    }

    override fun toString(): String {
        val sb = StringBuilder()
        sb.append(letter)
        for (count in occurrences) {
            sb.append(' ').append(count)
        }
        if (activeLonging && longing.subjects.isNotEmpty()) {
            sb.append(" ${CharProbGeneratorWithLongings.LONGING_CHAR} ").append(longing.getPower())
            for (l in longing.subjects) {
                sb.append(" ").append(l)
            }
        }

        return sb.toString()
    }

    companion object {
        fun createRandom(letter: String, frequencies: LetterFrequency): GeneWithLongings {
//            val initialMax = if (GeneticAlgorithm.PENALISE_INFREQUENT_LETTERS) (frequencies.getTotalCountForLetter(letter).toDouble() / frequencies.maxCount * 99).toInt() else 99
            val initialMax = 199
            var currentCount = Math.max(7, (Math.random() * Math.max(initialMax, 10)).toInt() + 1) // 1 to [max|99] inclusive.
            val occurrences: MutableList<Int> = ArrayList()
            for (i in 1..frequencies.getCountsForLetter(letter).size) {
                occurrences.add(currentCount)
                val max = Math.max(0, currentCount - 10 - 3*i)
                currentCount = Math.max(1, (Math.random() * max).toInt())
            }

            val longingPower = 100
            val listOfLetters : List<String> = frequencies.letters.toList()
            val longingFactor = listOfLetters.map { frequencies.getNormedTransitionValue(letter, it) }.toFloatArray()
//            val longing = Longing(longingPower, setOf(listOfLetters[selectIndexWeighted(longingFactor)], listOfLetters[selectIndexWeighted(longingFactor)]))
//            val longing = Longing(longingPower, setOf())
//            val longing = Longing(longingPower, setOf("a", "e", "i", "o", "u"))

            val longingSet = mutableSetOf<String>()
            var longingSetSum = 0.0
            while (longingSetSum < 0.33*longingFactor.sum() ) {
                val newLongingIndex = selectIndexWeighted(longingFactor)
                val newLonging = listOfLetters[newLongingIndex]
                if (newLonging in longingSet) continue

                longingSet.add(newLonging)
                longingSetSum += longingFactor[newLongingIndex]

                if(longingSet.size >=2 && Random().nextDouble() < 0.3) break
            }

            val longing = Longing(longingPower, longingSet)

            return GeneWithLongings(letter, occurrences, longing)
        }
    }
}

internal class GenomeWithLongings(trieDir: File?, language: Language?, val genes: List<GeneWithLongings>) : GenomeBase(trieDir!!, language!!) {
    private var cachedStringRepresentation: String? = null
    override fun toString(): String {
        if (cachedStringRepresentation == null) {
            val sb = StringBuilder(500)
            var first = true
            for (gene in genes) {
                if (first) {
                    first = false
                } else {
                    sb.append('\n')
                }
                sb.append(gene.toString())
            }
            cachedStringRepresentation = sb.toString()
        }
        return cachedStringRepresentation!!
    }

    private fun toCharProbGenerator(): CharProbGeneratorWithLongings {
        return CharProbGeneratorWithLongings(ByteArrayInputStream(toString().toByteArray()), language)
    }

    private val cachedFitness: BoardGenParameterSearch.Fitness? = null

    @Throws(IOException::class)
    fun breedWith(dictionaryDir: File?, mate: GenomeWithLongings): GenomeWithLongings {
        val child: MutableList<GeneWithLongings> = ArrayList(genes.size)
        for (i in genes.indices) {
            val random = Math.random()
            if (random < 0.02) {
                child.add(GeneWithLongings.createRandom(genes[i].letter, BoardGenParameterSearch.getLetterFrequencies(dictionaryDir, language)))
            } else if (random < 0.5) {
                child.add(genes[i])
            } else {
                child.add(mate.genes[i])
            }
        }
        return GenomeWithLongings(trieDir, language, child)
    }

    fun mutate(dictionaryDir: File?): GenomeWithLongings {
        val child: MutableList<GeneWithLongings> = ArrayList(genes.size)
        val avgPowerPerOccurrence = genes.map { it.occurrences.sum().toDouble().div(it.occurrences.size) }.sum().div(genes.size)
        for (gene in genes) {
            val rVal = Random().nextDouble()
            if (rVal < 0.1) {
                // completely new Gene
                child.add(
                        GeneWithLongings.createRandom(gene.letter, BoardGenParameterSearch.getLetterFrequencies(dictionaryDir, language))
                )
            } else if (rVal < 0.4) {
                // redraw downstream occurrences
                val newOcc: MutableList<Int> = gene.occurrences.toMutableList()
                for (i in 1 until gene.occurrences.size) {
                    newOcc[i] = max(1, (Random().nextDouble()*(gene.occurrences[i-1]-i*10)).roundToInt())
                }
                child.add(GeneWithLongings(gene.letter, newOcc, gene.longing))

            } else if (rVal < 0.8) {
                // new longing
                val newGene = GeneWithLongings.createRandom(gene.letter, BoardGenParameterSearch.getLetterFrequencies(dictionaryDir, language))
                child.add(GeneWithLongings(gene.letter, gene.occurrences, newGene.longing))

            } else {
                val genePower = gene.occurrences.sum().toDouble().div(gene.occurrences.size)
                val powerDiff = avgPowerPerOccurrence - genePower
                val offset = (powerDiff * 0.15 + Random().nextGaussian() * 1.5).roundToInt()
                val newGene = GeneWithLongings(gene.letter, gene.occurrences.map { max(it + offset, 1) },
                        Longing(
                                max(0, gene.longing.getPower() + (Random().nextGaussian() * 20).toInt()),
                                gene.longing.subjects))

//            var longing = gene.longing
//            val rdm = Random().nextDouble()
//            if (rdm > 0.66) {
//                val new_longing = listOfLetters[selectIndexWeighted(longingFactor)]
//                longing = Longing(longing.getPower(), longing.subjects.plus())
//            }
                child.add(newGene)
            }
        }
        return GenomeWithLongings(trieDir, language, child)

    }

    @Throws(IOException::class)
    override fun writeToFile(language: Language, outputDir: File) {
        val fileName = language.name + " " + "Min: " + getFitness().stats.numWordStats.min.toInt() + " " + "Mean: " + getFitness().stats.numWordStats.mean.toInt() + " " + "Max: " + getFitness().stats.numWordStats.max.toInt() + " " + "SD: " + getFitness().stats.numWordStats.standardDeviation.toInt() + " " + "Score: " + getFitness().score.toInt()
        val output = File(outputDir, fileName)
        val writer = FileWriter(output)
        writer.write("""# 
# ${language.name} language letter distributions for Lexica
# 
# Automatically generated by a genetic algorithm run with ${TransitionBasedSearch.NUM_ITERATIONS} iterations
#  - Each iteration, ${BoardGenParameterSearch.FITNESS_CALC_BOARDS_TO_GENERATE} 4 x 4 Lexica boards were generated.
#  - The fitness function looks at how many words can be played on each of these boards.
#  - Fitness is defined as "(Mean * Mean) - (Standard Deviation * Standard Deviation).
#
# The goal is boards that on average have a high number of words available (boards with zero or only a small number of words are not good),
# but the standard deviation is low (some languages tend to result in boards with hundreds of words, which is also not particularly great).
#
# Fitness for this probability:
#   ${getFitness()}
# 

$this
""")
        writer.close()
    }

    override fun generate4x4Board(): Board {
        return toCharProbGenerator().generateFourByFourBoard(null)
    }

    companion object {
        @Throws(IOException::class)
        fun createRandom(trieDir: File?, dictionaryDir: File?, language: Language?): GenomeWithLongings {
            val letters = BoardGenParameterSearch.getLetterFrequencies(dictionaryDir, language)
            val geneWithLongings: MutableList<GeneWithLongings> = ArrayList(letters.letters.size)
            for (letter in letters.letters) {
                geneWithLongings.add(GeneWithLongings.createRandom(letter, letters))
            }
            return GenomeWithLongings(trieDir, language, geneWithLongings)
        }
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